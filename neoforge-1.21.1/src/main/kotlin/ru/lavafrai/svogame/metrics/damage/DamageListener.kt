package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource as MinecraftDamageSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.GameRules
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.server.ServerStartingEvent
import net.neoforged.neoforge.event.tick.PlayerTickEvent
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.ModList
import ru.lavafrai.svogame.metrics.game.MatchTeams
import ru.lavafrai.svogame.metrics.api.FragType
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent
import ru.lavafrai.svogame.metrics.damage.compatibility.DamageContextRegistry
import ru.lavafrai.svogame.metrics.damage.compatibility.TaczCompatibility
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareCompatibility
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareWeaponHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareUniversalHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.VehicleDamageHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.metricsType
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.util.NamedUuid
import ru.lavafrai.svogame.metrics.util.Translator
import ru.lavafrai.svogame.metrics.util.toNamedUuid
import team.creative.playerrevive.api.event.PlayerRevivedEvent
import java.util.UUID
import kotlin.math.min

/**
 * Обработчик событий урона и смерти игроков
 */
class DamageListener {
    private val logger = LogUtils.getLogger()
    private val tracker = DamageTracker()
    private val deathReports = DeathReports()
    private val compatibilityLayers = listOf(SuperbWarfareCompatibility(), SuperbWarfareUniversalHandler())
    private val healthBeforeHit = mutableMapOf<UUID, Float>()
    private val crew = CrewAttribution()
    private data class FatalHit(
        val source: MinecraftDamageSource, val attacker: NamedUuid?, val damage: DamageSource, val tick: Long
    )
    private val fatalHits = mutableMapOf<UUID, FatalHit>()

    init {
        if (ModList.get().isLoaded("tacz")) TaczCompatibility().register()
        if (ModList.get().isLoaded("playerrevive")) NeoForge.EVENT_BUS.register(ReviveRecovery(::clear))
        SuperbWarfareWeaponHandler().register()
        VehicleDamageHandler().register()
    }

    fun reset() {
        // Match transitions can happen while a death is being published. Keep the life guard.
        tracker.clear()
        crew.clear()
        fatalHits.clear()
        VehicleDamage.clear()
        healthBeforeHit.clear()
        DamageContextRegistry.clear()
    }

    @SubscribeEvent
    fun onVehicleDestroyed(event: SvoVehicleDestroyedEvent) = crew.remember(event)

    @SubscribeEvent
    fun onPlayerTick(event: PlayerTickEvent.Post) {
        val player = event.entity as? ServerPlayer ?: return
        recoverIfAlive(player)
        crew.tick(player)
    }

    // NeoForge Pre fires before absorption. Post already sees the reduced health.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun beforeDamage(event: LivingDamageEvent.Pre) {
        val victim = event.entity as? ServerPlayer ?: return
        // A mod can restore the same player entity without firing PlayerRespawnEvent.
        recoverIfAlive(victim)
        healthBeforeHit[victim.uuid] = victim.health
        if (victim.health >= victim.maxHealth) tracker.recovered(victim.toNamedUuid())
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onPlayerDamage(event: LivingDamageEvent.Post) {
        val victim = event.entity as? ServerPlayer ?: return
        val before = healthBeforeHit.remove(victim.uuid) ?: return
        val amount = min(event.newDamage, before - victim.health)
        if (!amount.isFinite() || amount <= 0) return

        var specialWeaponContext = DamageContextRegistry.getContext(victim)

        val sourceType = event.source.metricsType()
        if (specialWeaponContext?.acceptedDamageTypes?.none { sourceType.contains(it) } == true) {
            specialWeaponContext = null
        }

        if (specialWeaponContext != null && specialWeaponContext.isSingleUse) {
            DamageContextRegistry.removeContext(victim)
        }

        if (specialWeaponContext == null) {
            for (layer in compatibilityLayers) {
                val context = layer.resolve(event)
                if (context != null) {
                    specialWeaponContext = context
                    break
                }
            }
        }

        val credited = crew.attacker(victim, event.source)
        val attacker = credited?.let { victim.server.playerList.getPlayer(it.uuid) }
        val damageSource = if (specialWeaponContext != null) {
            DamageSource(type = specialWeaponContext.sourceType, weaponId = specialWeaponContext.weaponId)
        } else {
            DamageSource(type = sourceType, weaponId = CombatAttribution.droneId(event.source))
        }

        val isHeadshot = specialWeaponContext?.isHeadshot == true || sourceType.contains("headshot")

        NeoForge.EVENT_BUS.post(SvoDamageEvent(
            victim = victim,
            attacker = attacker,
            amount = amount,
            sourceType = damageSource.type,
            weaponId = damageSource.weaponId,
            isHeadshot = isHeadshot,
            timestampMs = System.currentTimeMillis()
        ))

        val tick = victim.level().gameTime
        tracker.track(victim.toNamedUuid(), credited, amount, tick)
        if (victim.health <= 0) {
            // PlayerRevive cancels death and dismounts the victim. It later reuses this exact
            // DamageSource when bleeding out, even after the drone or wreck has disappeared.
            fatalHits[victim.uuid] = FatalHit(event.source, credited, damageSource, tick)
        }

        attacker?.let {
            logPvpDamage(it, victim, amount)
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        // A second death hook for the same life must not publish another frag or reward.
        if (!deathReports.report(victim.uuid, event.isCanceled)) return
        val fatal = fatalHits.remove(victim.uuid)?.takeIf { it.source === event.source }
        val finalKiller = if (fatal != null) fatal.attacker else crew.attacker(victim, event.source)
        val victimId = victim.toNamedUuid()
        val indirect = if (finalKiller == null && !event.source.`is`(DamageTypes.GENERIC_KILL)) {
            tracker.indirect(victimId, victim.maxHealth, fatal?.tick ?: victim.level().gameTime)
        } else null
        val damageData = tracker.remove(victimId) ?: PlayerDamageData()
        crew.clear(victim.uuid)
        DamageContextRegistry.removeContext(victim)

        val fragType = resolveFragType(victim, finalKiller, indirect, damageData.sortedDamagers)
        val killer = (finalKiller ?: indirect)?.let { victim.server.playerList.getPlayer(it.uuid) }

        val fragEvent = SvoFragEvent(
            victim = victim,
            killer = killer,
            totalDamage = damageData.totalDamage,
            damageSourceType = event.source,
            sourceType = fatal?.damage?.type ?: event.source.metricsType(),
            weaponId = fatal?.damage?.weaponId ?: CombatAttribution.droneId(event.source),
            damageData = damageData,
            sortedDamagers = damageData.sortedDamagers,
            topDamager = damageData.topDamager,
            fragType = fragType,
            isTeamKill = killer != null && MatchTeams.sameTeam(victim, killer),
            timestampMs = System.currentTimeMillis()
        )
        NeoForge.EVENT_BUS.post(fragEvent)
        logger.info("Published SvoFragEvent: $fragEvent")
    }

    private fun resolveFragType(
        victim: ServerPlayer,
        killer: NamedUuid?,
        indirect: NamedUuid?,
        sortedDamagers: List<Map.Entry<NamedUuid, Float>>
    ): FragType {
        fun assists(vararg exclude: NamedUuid) = sortedDamagers.map { it.key }
            .filter { player -> player.uuid != victim.uuid && exclude.none { it.uuid == player.uuid } }

        if (killer?.uuid == victim.uuid) return FragType.Suicide(assists())
        if (killer == null) {
            return if (indirect != null) FragType.Indirect(indirect, assists(indirect)) else FragType.Environment
        }
        val top = sortedDamagers.firstOrNull { it.key.uuid != victim.uuid }?.key
        return if (top == null || top.uuid == killer.uuid) {
            FragType.Kill(killer, assists(killer))
        } else {
            FragType.Finisher(killer, top, assists(killer, top))
        }
    }

    private fun clear(player: Player) {
        deathReports.newLife(player.uuid)
        DamageContextRegistry.clear(player)
        clearCombatState(player)
    }

    private fun clearCombatState(player: Player) {
        healthBeforeHit.remove(player.uuid)
        fatalHits.remove(player.uuid)
        crew.clear(player.uuid)
        tracker.clear(player.toNamedUuid())
    }

    private fun recoverIfAlive(player: ServerPlayer) {
        if (!deathReports.observeAlive(player.uuid, player.isAlive)) return
        // A weapon context for the incoming hit may already have been registered before Pre.
        clearCombatState(player)
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) = clear(event.entity)

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) = clear(event.entity)

    @SubscribeEvent
    fun onRespawn(event: PlayerEvent.PlayerRespawnEvent) = clear(event.entity)

    @SubscribeEvent
    fun onServerStarting(event: ServerStartingEvent) {
        deathReports.reset()
        event.server.gameRules.getRule(GameRules.RULE_SHOWDEATHMESSAGES).set(false, event.server)
    }

    private fun logPvpDamage(attacker: ServerPlayer, victim: ServerPlayer, damage: Float) {
        val message = Translator.translate(
            "metrics.message.pvp_damage",
            (attacker.displayName ?: attacker.name),
            String.format("%.1f", damage),
            (victim.displayName ?: victim.name)
        )
        logger.info(message.string)
    }
}

/** Keep the optional PlayerRevive event out of DamageListener's reflected method signatures. */
internal class ReviveRecovery(private val recovered: (Player) -> Unit) {
    @SubscribeEvent
    fun onRevive(event: PlayerRevivedEvent) = recovered(event.entity)
}
