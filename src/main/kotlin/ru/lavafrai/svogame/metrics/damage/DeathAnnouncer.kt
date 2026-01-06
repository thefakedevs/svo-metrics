package ru.lavafrai.svogame.metrics.damage

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import ru.lavafrai.svogame.metrics.util.Translator

/**
 * Формирует и отправляет сообщения о смерти игроков
 */
class DeathAnnouncer(private val server: MinecraftServer?) {

    fun announce(victim: ServerPlayer, damageData: PlayerDamageData, source: DamageSource) {
        val message = buildDeathMessage(victim, damageData, source)
        broadcast(message)
    }

    private fun buildDeathMessage(
        victim: ServerPlayer,
        data: PlayerDamageData,
        source: DamageSource
    ): MutableComponent {
        val actualKiller = source.entity as? ServerPlayer
        val topDamager = data.topDamager
        val victimName = victim.name.string

        return when {
            actualKiller != null && actualKiller.name.string == victimName ->
                handleSuicide(victim, data, topDamager)

            actualKiller != null && topDamager != null ->
                handlePvpKill(victim, actualKiller, topDamager, data.sortedDamagers)

            topDamager != null && topDamager.value > victim.maxHealth * 0.5 ->
                handleIndirectKill(victim, topDamager, data.sortedDamagers)

            else ->
                Translator.translate("metrics.message.died_self", victim.displayName)
        }
    }

    private fun handleSuicide(
        victim: ServerPlayer,
        data: PlayerDamageData,
        topDamager: Map.Entry<String, Float>?
    ): MutableComponent {
        val victimName = victim.name.string

        // Если кто-то нанёс >50% урона, засчитать ему убийство
        if (topDamager != null && topDamager.key != victimName && topDamager.value > victim.maxHealth * 0.5) {
            return buildKillerMessage(victim, topDamager, data.sortedDamagers.drop(1))
        }

        return buildSuicideMessage(victim, data.sortedDamagers.filter { it.key != victimName })
    }

    private fun handlePvpKill(
        victim: ServerPlayer,
        killer: ServerPlayer,
        topDamager: Map.Entry<String, Float>,
        allDamagers: List<Map.Entry<String, Float>>
    ): MutableComponent {
        val killerName = killer.name.string

        return if (killerName == topDamager.key) {
            buildKillerMessage(victim, topDamager, allDamagers.drop(1))
        } else {
            buildFinisherMessage(victim, killer, topDamager, allDamagers)
        }
    }

    private fun handleIndirectKill(
        victim: ServerPlayer,
        topDamager: Map.Entry<String, Float>,
        allDamagers: List<Map.Entry<String, Float>>
    ): MutableComponent {
        return if (topDamager.key == victim.name.string) {
            buildSuicideMessage(victim, allDamagers.drop(1))
        } else {
            buildKillerMessage(victim, topDamager, allDamagers.drop(1))
        }
    }

    private fun buildSuicideMessage(victim: ServerPlayer, assists: List<Map.Entry<String, Float>>): MutableComponent {
        val message = Translator.translate("metrics.message.suicide", victim.displayName)
        appendAssists(message, assists)
        return message
    }

    private fun buildKillerMessage(
        victim: ServerPlayer,
        killerEntry: Map.Entry<String, Float>,
        assists: List<Map.Entry<String, Float>>
    ): MutableComponent {
        val killerName = getDisplayName(killerEntry.key)
        val isTeamKill = isTeammate(victim, killerEntry.key)
        val key = if (isTeamKill) "metrics.message.teamkilled" else "metrics.message.killed"

        val message = Translator.translate(key, killerName, victim.displayName)
        appendAssists(message, assists)
        return message
    }

    private fun buildFinisherMessage(
        victim: ServerPlayer,
        finisher: ServerPlayer,
        topDamager: Map.Entry<String, Float>,
        allDamagers: List<Map.Entry<String, Float>>
    ): MutableComponent {
        val message = Translator.translate(
            "metrics.message.finished_off",
            finisher.displayName,
            victim.displayName,
            getDisplayName(topDamager.key)
        )

        val assists = allDamagers.filter {
            it.key != finisher.name.string && it.key != topDamager.key
        }
        appendAssists(message, assists)
        return message
    }

    private fun appendAssists(message: MutableComponent, assists: List<Map.Entry<String, Float>>) {
        if (assists.isEmpty()) return

        message.append(Translator.translate("metrics.message.assists_prefix"))

        assists.take(2).forEachIndexed { index, entry ->
            if (index > 0) message.append(", ")
            message.append(Translator.translate("metrics.message.assist_entry", getDisplayName(entry.key)))
        }

        if (assists.size > 2) {
            message.append(Translator.translate("metrics.message.assists_more", assists.size - 2))
        }

        message.append(Translator.translate("metrics.message.assists_suffix"))
    }

    private fun isTeammate(victim: ServerPlayer, killerName: String): Boolean {
        val killer = server?.playerList?.getPlayerByName(killerName) ?: return false
        return victim.isAlliedTo(killer)
    }

    private fun getDisplayName(name: String): Component {
        val player = server?.playerList?.getPlayerByName(name)
        return player?.displayName ?: Component.literal(name)
    }

    private fun broadcast(message: Component) {
        server?.playerList?.broadcastSystemMessage(message, false)
    }
}

