package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameRules
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.timeline.event.GameTimelineEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDamageEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDeathEvent
import ru.lavafrai.svogame.metrics.util.Translator
import kotlin.math.min

/**
 * Обработчик событий урона и смерти игроков
 */
class DamageListener(
    val recordTimelineEvent: (GameTimelineEvent) -> Unit,
) {
    private val logger = LogUtils.getLogger()
    private val tracker = DamageTracker()

    @SubscribeEvent
    fun onPlayerDamage(event: LivingDamageEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val attacker = event.source.entity as? ServerPlayer
        val actualDamage = min(event.amount, victim.health)

        tracker.track(victim.uuid, attacker?.name?.string, actualDamage)

        attacker?.let { logPvpDamage(it, victim, actualDamage) }

        val timelineEvent = PlayerDamageEvent(
            timestampMs = System.currentTimeMillis(),
            victimId = victim.uuid.toString(),
            attackerId = attacker?.uuid?.toString(),
            damage = actualDamage,
            source = DamageSource(
                type = event.source.msgId,
                weaponId = null // TODO
            )
        )
        recordTimelineEvent(timelineEvent)
    }

    @SubscribeEvent
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val damageData = tracker.remove(victim.uuid) ?: return

        DeathAnnouncer(victim.server).announce(victim, damageData, event.source)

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
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        tracker.clear(event.entity.uuid)

        val timelineEvent = ru.lavafrai.svogame.metrics.timeline.event.PlayerJoinedEvent(
            timestampMs = System.currentTimeMillis(),
            playerId = event.entity.uuid.toString(),
            nickname = event.entity.name.string
        )
        recordTimelineEvent(timelineEvent)
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        tracker.clear(event.entity.uuid)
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
}

