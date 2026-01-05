package ru.lavafrai.svogame.metrics

import com.mojang.logging.LogUtils
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.MinecraftServer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.GameRules
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import java.util.UUID
import kotlin.math.min

class DamageListener {
    private val LOGGER = LogUtils.getLogger()
    private val damageHistory = mutableMapOf<UUID, PlayerDamageTracker>()

    class PlayerDamageTracker {
        var totalDamage: Float = 0f
        val damageByPlayer = mutableMapOf<String, Float>()
    }

    @SubscribeEvent
    fun onPlayerDamage(event: LivingDamageEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val source = event.source.entity
        val actualDamage = min(event.amount, victim.health)

        trackDamage(victim, source, actualDamage)
    }

    private fun trackDamage(victim: ServerPlayer, source: Entity?, damage: Float) {
        val tracker = damageHistory.computeIfAbsent(victim.uuid) { PlayerDamageTracker() }
        tracker.totalDamage += damage

        if (source is ServerPlayer) {
            tracker.damageByPlayer.merge(source.name.string, damage, Float::plus)

            val message = Translator.translate(
                "metrics.message.pvp_damage",
                source.displayName,
                String.format("%.1f", damage),
                victim.displayName
            )

            LOGGER.info(message.string)
        }
    }

    @SubscribeEvent
    fun onPlayerDeath(event: LivingDeathEvent) {
        val victim = event.entity as? ServerPlayer ?: return
        val tracker = damageHistory.remove(victim.uuid) ?: return

        announceDeath(victim, tracker, event.source)
    }

    private fun announceDeath(victim: ServerPlayer, tracker: PlayerDamageTracker, source: DamageSource) {
        val sortedDamagers = tracker.damageByPlayer.entries.sortedByDescending { it.value }
        val topDamagerEntry = sortedDamagers.firstOrNull()
        val actualKiller = source.entity as? ServerPlayer

        if (actualKiller != null) {
            val killerName = actualKiller.name.string

            // Suicide check
            if (killerName == victim.name.string) {
                if (topDamagerEntry != null && topDamagerEntry.key != killerName && topDamagerEntry.value > victim.maxHealth * 0.5) {
                    announceKiller(victim, topDamagerEntry, sortedDamagers.drop(1))
                } else {
                    announceSuicide(victim, sortedDamagers.drop(1))
                }
                return
            }

            // PvP Kill
            if (topDamagerEntry != null) {
                if (killerName == topDamagerEntry.key) {
                    // Killer is the top damager
                    announceKiller(victim, topDamagerEntry, sortedDamagers.drop(1))
                } else {
                    // Killer is NOT the top damager
                    announceFinisher(victim, actualKiller, topDamagerEntry, sortedDamagers)
                }
                return
            }
        }

        if (topDamagerEntry != null && topDamagerEntry.value > victim.maxHealth * 0.5) {
            if (topDamagerEntry.key == victim.name.string) {
                announceSuicide(victim, sortedDamagers.drop(1))
            } else {
                announceKiller(victim, topDamagerEntry, sortedDamagers.drop(1))
            }
        } else {
            broadcastMessage(victim, Translator.translate("metrics.message.died_self", victim.displayName))
        }
    }

    private fun announceSuicide(victim: ServerPlayer, assists: List<Map.Entry<String, Float>>) {
        val message = Translator.translate(
            "metrics.message.suicide",
            victim.displayName
        )

        appendAssists(message, victim.server, assists)
        broadcastMessage(victim, message)
    }

    private fun announceKiller(victim: ServerPlayer, killerEntry: Map.Entry<String, Float>, assists: List<Map.Entry<String, Float>>) {
        val killerName = getDisplayName(victim.server, killerEntry.key)
        val isTeamKill = isTeammate(victim, killerEntry.key)
        val key = if (isTeamKill) "metrics.message.teamkilled" else "metrics.message.killed"

        val message = Translator.translate(
            key,
            killerName,
            victim.displayName
        )

        appendAssists(message, victim.server, assists)
        broadcastMessage(victim, message)
    }

    private fun announceFinisher(victim: ServerPlayer, killer: ServerPlayer, topDamagerEntry: Map.Entry<String, Float>, allDamagers: List<Map.Entry<String, Float>>) {
        val killerName = killer.displayName
        val topDamagerName = getDisplayName(victim.server, topDamagerEntry.key)

        val message = Translator.translate(
            "metrics.message.finished_off",
            killerName,
            victim.displayName,
            topDamagerName
        )

        val assists = allDamagers.filter { it.key != killer.name.string && it.key != topDamagerEntry.key }
        appendAssists(message, victim.server, assists)
        broadcastMessage(victim, message)
    }

    private fun appendAssists(message: net.minecraft.network.chat.MutableComponent, server: MinecraftServer?, assists: List<Map.Entry<String, Float>>) {
        if (assists.isNotEmpty()) {
            message.append(Translator.translate("metrics.message.assists_prefix"))

            val shownAssists = if (assists.size > 2) assists.take(2) else assists
            shownAssists.forEachIndexed { index, entry ->
                if (index > 0) message.append(", ")
                message.append(Translator.translate(
                    "metrics.message.assist_entry",
                    getDisplayName(server, entry.key)
                ))
            }

            if (assists.size > 2) {
                message.append(Translator.translate("metrics.message.assists_more", assists.size - 2))
            }
            message.append(Translator.translate("metrics.message.assists_suffix"))
        }
    }

    private fun isTeammate(victim: ServerPlayer, killerName: String): Boolean {
        val killer = victim.server?.playerList?.getPlayerByName(killerName) ?: return false
        return victim.isAlliedTo(killer)
    }

    private fun getDisplayName(server: MinecraftServer?, name: String): Component {
        val player = server?.playerList?.getPlayerByName(name)
        return player?.displayName ?: Component.literal(name)
    }

    private fun broadcastMessage(player: ServerPlayer, message: Component) {
        player.server?.playerList?.broadcastSystemMessage(message, false)
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        damageHistory.remove(event.entity.uuid)
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        damageHistory.remove(event.entity.uuid)
    }

    @SubscribeEvent
    fun onServerStarting(event: ServerStartingEvent) {
        event.server.gameRules.getRule(GameRules.RULE_SHOWDEATHMESSAGES).set(false, event.server)
    }
}
