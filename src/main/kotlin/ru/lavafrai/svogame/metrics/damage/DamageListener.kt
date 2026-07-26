package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource as MinecraftDamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.GameRules
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.api.FragType
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.damage.compatibility.DamageContextRegistry
import ru.lavafrai.svogame.metrics.damage.compatibility.TaczCompatibility
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareCompatibility
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareWeaponHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.SuperbWarfareUniversalHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.VehicleDamageHandler
import ru.lavafrai.svogame.metrics.damage.compatibility.DamageCompatibilityLayer
import ru.lavafrai.svogame.metrics.damage.compatibility.FatalWeaponContext
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.util.NamedUuid
import ru.lavafrai.svogame.metrics.util.Translator
import ru.lavafrai.svogame.metrics.util.toNamedUuid
import kotlin.math.min

/**
 * Обработчик событий урона и смерти игроков
 */
class DamageListener {
    private val logger = LogUtils.getLogger()
    private val tracker = DamageTracker()
    private val compatibilityLayers = mutableListOf<DamageCompatibilityLayer>()

    init {
        try {
            val tacz = TaczCompatibility()
            tacz.register()
            compatibilityLayers.add(tacz)
        } catch (_: Throwable) {}
        try {
            val superb = SuperbWarfareCompatibility()
            superb.register()
            compatibilityLayers.add(superb)
        } catch (_: Throwable) {}
        try {
            val weaponHandler = SuperbWarfareWeaponHandler()
            weaponHandler.register()
            compatibilityLayers.add(weaponHandler)
        } catch (_: Throwable) {}
        try {
            val vehicleHandler = VehicleDamageHandler()
            vehicleHandler.register()
            compatibilityLayers.add(vehicleHandler)
        } catch (_: Throwable) {}
        try {
            val universalHandler = SuperbWarfareUniversalHandler()
            universalHandler.register()
            compatibilityLayers.add(universalHandler)
        } catch (_: Throwable) {}
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onPlayerDamage(event: LivingDamageEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val amount = event.amount
        if (amount <= 0 || event.isCanceled) return

        var specialWeaponContext = DamageContextRegistry.getContext(victim)

        if (specialWeaponContext != null && specialWeaponContext.acceptedDamageTypes != null) {
            // Not null assertion required by old compilators
            val isContextValid = specialWeaponContext.acceptedDamageTypes!!.any { event.source.msgId.contains(it) }
            if (!isContextValid) {
                specialWeaponContext = null
            }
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

        // Timeout is now handled by DamageContextRegistry (1000ms)
        // if (specialWeaponContext != null && (System.currentTimeMillis() - specialWeaponContext.timestamp >= 500)) {
        //    specialWeaponContext = null
        // }

        val isSpecialDamage = specialWeaponContext != null

        val attacker = resolveAttacker(event.source, victim)
        val actualDamage = min(amount, victim.health)
        val damageSource = if (isSpecialDamage && specialWeaponContext != null) {
            DamageSource(type = specialWeaponContext.sourceType, weaponId = specialWeaponContext.weaponId)
        } else {
            DamageSource(type = event.source.msgId, weaponId = null)
        }

        val isHeadshot = isSpecialDamage && specialWeaponContext?.isHeadshot == true

        MinecraftForge.EVENT_BUS.post(SvoDamageEvent(
            victim = victim,
            attacker = attacker,
            amount = actualDamage,
            sourceType = damageSource.type,
            weaponId = damageSource.weaponId,
            isHeadshot = isHeadshot,
            timestampMs = System.currentTimeMillis()
        ))

        if ((victim.health) - amount <= 0) {
            if (damageSource.weaponId != null) {
                DamageContextRegistry.setFatalWeapon(victim, damageSource.type, damageSource.weaponId)
            }
        }

        tracker.track(victim.toNamedUuid(), attacker?.toNamedUuid(), actualDamage)

        attacker?.let {
            logPvpDamage(it, victim, actualDamage)
        }
    }

    @SubscribeEvent
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val damageData = tracker.remove(victim.toNamedUuid()) ?: return
        val finalKillerEntity = resolveAttacker(event.source, victim)

        var fatalWeaponContext = DamageContextRegistry.removeFatalWeapon(victim)
        // The registry handles timeout now (1000ms)
        var isRecentFatal = fatalWeaponContext != null // && (System.currentTimeMillis() - fatalWeaponContext.timestamp < 500)

        if (!isRecentFatal) {
            val genericContext = DamageContextRegistry.getContext(victim)
            // if (genericContext != null && (System.currentTimeMillis() - genericContext.timestamp < 500)) {
            if (genericContext != null) {
                if (event.source.msgId.contains("tacz") || genericContext.sourceType.contains("tacz") || genericContext.sourceType.contains("superbwarfare")) {
                    fatalWeaponContext = FatalWeaponContext(genericContext.sourceType, genericContext.weaponId, genericContext.timestamp)
                    isRecentFatal = true
                }
            }
        }


        val fragType = resolveFragType(victim, finalKillerEntity, damageData.topDamager, damageData.sortedDamagers)
        val creditedKiller = resolveCreditedKiller(fragType)
        val isTeamKill = isTeamKill(victim, creditedKiller)

        val fragEvent = SvoFragEvent(
            victim = victim,
            killer = finalKillerEntity,
            totalDamage = damageData.totalDamage,
            damageSourceType = event.source,
            sourceType = if (isRecentFatal && fatalWeaponContext != null) fatalWeaponContext.type else event.source.msgId,
            weaponId = if (isRecentFatal) fatalWeaponContext?.weaponId else null,
            damageData = damageData,
            sortedDamagers = damageData.sortedDamagers,
            topDamager = damageData.topDamager,
            fragType = fragType,
            isTeamKill = isTeamKill,
            timestampMs = System.currentTimeMillis()
        )
        MinecraftForge.EVENT_BUS.post(fragEvent)
        logger.info("Published SvoFragEvent: $fragEvent")
    }

    private fun resolveFragType(
        victim: ServerPlayer,
        killer: ServerPlayer?,
        topDamager: Map.Entry<NamedUuid, Float>?,
        sortedDamagers: List<Map.Entry<NamedUuid, Float>>
    ): FragType {
        val victimName = victim.name.string
        val killerNamed = killer?.toNamedUuid()

        fun getAssists(exclude: List<NamedUuid?>): List<NamedUuid> {
            val excludeUuids = exclude.filterNotNull().map { it.uuid } + victim.uuid
            return sortedDamagers
                .map { it.key }
                .filter { it.uuid !in excludeUuids }
        }

        // 1. Suicide (Direct)
        if (killer != null && killer.name.string == victimName) {
            // Check if it's actually an indirect kill (someone dealt > 50% damage)
            if (topDamager != null && topDamager.key.uuid != victim.uuid && topDamager.value > victim.maxHealth * 0.5) {
                return FragType.Indirect(topDamager.key, getAssists(listOf(topDamager.key)))
            }
            return FragType.Suicide(getAssists(emptyList()))
        }

        // 2. PvP Kill
        if (killer != null && topDamager != null && killerNamed != null) {
            return if (killer.uuid == topDamager.key.uuid) {
                FragType.Kill(killerNamed, getAssists(listOf(killerNamed)))
            } else {
                FragType.Finisher(killerNamed, topDamager.key, getAssists(listOf(killerNamed, topDamager.key)))
            }
        }

        // 3. Indirect Kill (Environment)
        if (topDamager != null && topDamager.value > victim.maxHealth * 0.5) {
            return if (topDamager.key.uuid == victim.uuid) {
                FragType.Suicide(getAssists(emptyList()))
            } else {
                FragType.Indirect(topDamager.key, getAssists(listOf(topDamager.key)))
            }
        }

        // 4. Environment / Other
        return FragType.Environment
    }

    private fun resolveCreditedKiller(fragType: FragType): NamedUuid? {
        return when (fragType) {
            is FragType.Kill -> fragType.killer
            is FragType.Finisher -> fragType.killer
            is FragType.Indirect -> fragType.majorDamager
            else -> null
        }
    }

    private fun isTeamKill(victim: ServerPlayer, creditedKiller: NamedUuid?): Boolean {
        if (creditedKiller == null) return false
        val killerPlayer = victim.server.playerList.getPlayer(creditedKiller.uuid) ?: return false
        return victim.isAlliedTo(killerPlayer)
    }

    /**
     * SuperbWarfare can put a drone or its payload into DamageSource instead of
     * the controlling player. Resolve that ownership chain before classifying
     * the damage as a suicide or an environmental kill.
     */
    private fun resolveAttacker(source: MinecraftDamageSource, victim: ServerPlayer): ServerPlayer? {
        val sourceEntity = source.entity

        if (sourceEntity is ServerPlayer && sourceEntity != victim) {
            return sourceEntity
        }

        resolveOwningPlayer(source.directEntity, victim)?.let { return it }
        if (sourceEntity !== source.directEntity) {
            resolveOwningPlayer(sourceEntity, victim)?.let { return it }
        }

        return sourceEntity as? ServerPlayer
    }

    private fun resolveOwningPlayer(entity: Entity?, victim: ServerPlayer): ServerPlayer? {
        if (entity == null) return null
        if (entity is ServerPlayer && entity != victim) return entity

        val ownershipMethods = listOf("getController", "getOwner")
        for (methodName in ownershipMethods) {
            try {
                val owner = entity.javaClass.getMethod(methodName).invoke(entity) as? Entity ?: continue
                if (owner is ServerPlayer && owner != victim) {
                    return owner
                }
            } catch (_: ReflectiveOperationException) {
                // The entity does not expose this ownership mechanism.
            } catch (_: SecurityException) {
                // Reflection is unavailable; continue with the remaining fallbacks.
            }
        }

        val vehicle = entity.vehicle
        if (vehicle != null && vehicle !== entity) {
            resolveOwningPlayer(vehicle, victim)?.let { return it }
        }

        return null
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        tracker.clear(event.entity.toNamedUuid())
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        tracker.clear(event.entity.toNamedUuid())
    }

    @SubscribeEvent
    fun onServerStarting(event: ServerStartingEvent) {
        event.server.gameRules.getRule(GameRules.RULE_SHOWDEATHMESSAGES).set(false, event.server)
    }

    private fun logPvpDamage(attacker: ServerPlayer, victim: ServerPlayer, damage: Float) {
        val message = Translator.translate(
            "metrics.message.pvp_damage",
            attacker.displayName,
            String.format("%.1f", damage),
            victim.displayName
        )
        logger.info(message.string)
    }
}
