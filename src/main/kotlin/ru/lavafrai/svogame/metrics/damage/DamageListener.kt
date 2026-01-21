package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import com.tacz.guns.api.event.common.EntityHurtByGunEvent
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameRules
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.api.FragType
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.timeline.event.GameTimelineEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDamageEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDeathEvent
import ru.lavafrai.svogame.metrics.util.NamedUuid
import ru.lavafrai.svogame.metrics.util.Translator
import ru.lavafrai.svogame.metrics.util.toNamedUuid
import kotlin.math.min

/**
 * Обработчик событий урона и смерти игроков
 */
class DamageListener(
    val recordTimelineEvent: (GameTimelineEvent) -> Unit,
) {
    private val logger = LogUtils.getLogger()
    private val tracker = DamageTracker()

    // Флаг для отслеживания урона от оружия TACZ, чтобы избежать дублирования
    private val tacezDamageIds = mutableSetOf<String>()

    @SubscribeEvent
    fun onGunDamage(event: EntityHurtByGunEvent.Pre) {
        val victim = event.hurtEntity as? ServerPlayer ?: return
        val attacker = event.attacker as? ServerPlayer
        val actualDamage = min(event.baseAmount * event.headshotMultiplier, victim.health)

        // Создаем уникальный ID для этого события урона, чтобы избежать дублирования
        val damageId = "${victim.uuid}-${System.currentTimeMillis()}-${actualDamage}"
        tacezDamageIds.add(damageId)

        tracker.track(victim.toNamedUuid(), attacker?.toNamedUuid(), actualDamage)
        attacker?.let { logPvpDamage(it, victim, actualDamage) }

        val timelineEvent = PlayerDamageEvent(
            timestampMs = System.currentTimeMillis(),
            victimId = victim.uuid.toString(),
            attackerId = attacker?.uuid?.toString(),
            damage = actualDamage,
            source = DamageSource(
                type = "gun",
                weaponId = event.gunId.toString()
            ),
            headshot = event.isHeadShot
        )
        recordTimelineEvent(timelineEvent)

        // Очищаем старые ID (старше 1 секунды)
        cleanOldDamageIds()
    }

    @SubscribeEvent
    fun onPlayerDamage(event: LivingDamageEvent) {
        // Пропускаем урон от оружия TACZ (он обрабатывается в onGunDamage)
        if (event.source.msgId == "gun" || event.source.msgId.contains("tacz")) {
            return
        }

        val victim = event.entity as? ServerPlayer ?: return
        val attacker = event.source.entity as? ServerPlayer
        val actualDamage = min(event.amount, victim.health)

        tracker.track(victim.toNamedUuid(), attacker?.toNamedUuid(), actualDamage)

        attacker?.let { logPvpDamage(it, victim, actualDamage) }

        val timelineEvent = PlayerDamageEvent(
            timestampMs = System.currentTimeMillis(),
            victimId = victim.uuid.toString(),
            attackerId = attacker?.uuid?.toString(),
            damage = actualDamage,
            source = DamageSource(
                type = event.source.msgId,
                weaponId = null
            )
        )
        recordTimelineEvent(timelineEvent)
    }

    @SubscribeEvent
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val damageData = tracker.remove(victim.toNamedUuid()) ?: return

        val timelineEvent = PlayerDeathEvent(
            timestampMs = System.currentTimeMillis(),
            victimId = victim.uuid.toString(),
            killerId = (event.source.entity as? ServerPlayer)?.stringUUID,
            finalDamage = damageData.totalDamage,
            source = DamageSource(
                type = event.source.msgId,
                weaponId = null // TODO
            )
        )
        recordTimelineEvent(timelineEvent)

        // Публикуем публичное API событие в Forge Event Bus
        val killer = event.source.entity as? ServerPlayer
        val fragType = resolveFragType(victim, killer, damageData.topDamager, damageData.sortedDamagers)
        val creditedKiller = resolveCreditedKiller(fragType)
        val isTeamKill = isTeamKill(victim, creditedKiller)

        val fragEvent = SvoFragEvent(
            victim = victim,
            killer = killer,
            totalDamage = damageData.totalDamage,
            damageSourceType = event.source,
            weaponId = null, // TODO
            damageData = damageData,
            sortedDamagers = damageData.sortedDamagers,
            topDamager = damageData.topDamager,
            fragType = fragType,
            isTeamKill = isTeamKill,
            timestampMs = System.currentTimeMillis()
        )
        MinecraftForge.EVENT_BUS.post(fragEvent)
        logger.info("Published SvoFragEvent: ${victim.name.string} killed by ${killer?.name?.string ?: "unknown"} (Type: $fragType, TeamKill: $isTeamKill)")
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

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        tracker.clear(event.entity.toNamedUuid())

        val timelineEvent = ru.lavafrai.svogame.metrics.timeline.event.PlayerJoinedEvent(
            timestampMs = System.currentTimeMillis(),
            playerId = event.entity.uuid.toString(),
            nickname = event.entity.name.string
        )
        recordTimelineEvent(timelineEvent)
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        tracker.clear(event.entity.toNamedUuid())
        val timelineEvent = ru.lavafrai.svogame.metrics.timeline.event.PlayerLeftEvent(
            timestampMs = System.currentTimeMillis(),
            playerId = event.entity.uuid.toString(),
            reason = null,
        )
        recordTimelineEvent(timelineEvent)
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

    private fun cleanOldDamageIds() {
        // Очищаем ID старше 1 секунды для освобождения памяти
        // Поскольку мы используем timestamp в ID, можем очистить по времени
        // Для простоты очищаем каждые 100 записей
        if (tacezDamageIds.size > 100) {
            tacezDamageIds.clear()
        }
    }
}

