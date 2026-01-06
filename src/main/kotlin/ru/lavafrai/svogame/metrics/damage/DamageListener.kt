package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.GameRules
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.util.Translator
import kotlin.math.min

/**
 * Обработчик событий урона и смерти игроков
 */
class DamageListener {
    private val logger = LogUtils.getLogger()
    private val tracker = DamageTracker()

    @SubscribeEvent
    fun onPlayerDamage(event: LivingDamageEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val attacker = event.source.entity as? ServerPlayer
        val actualDamage = min(event.amount, victim.health)

        tracker.track(victim.uuid, attacker?.name?.string, actualDamage)

        attacker?.let { logPvpDamage(it, victim, actualDamage) }
    }

    @SubscribeEvent
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val damageData = tracker.remove(victim.uuid) ?: return

        DeathAnnouncer(victim.server).announce(victim, damageData, event.source)
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        tracker.clear(event.entity.uuid)
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        tracker.clear(event.entity.uuid)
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

