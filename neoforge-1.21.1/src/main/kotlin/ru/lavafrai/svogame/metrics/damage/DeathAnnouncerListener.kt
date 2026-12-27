package ru.lavafrai.svogame.metrics.damage

import com.mojang.logging.LogUtils
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.neoforged.bus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.api.FragType
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.util.NamedUuid
import ru.lavafrai.svogame.metrics.util.Translator

/**
 * Формирует и отправляет сообщения о смерти игроков
 */
class DeathAnnouncerListener {
    private val LOGGER = LogUtils.getLogger()

    @SubscribeEvent
    fun onFrag(event: SvoFragEvent) {
        val message = buildDeathMessage(event)
        broadcast(event.victim.server, message)
    }

    private fun buildDeathMessage(event: SvoFragEvent): MutableComponent {
        val victim = event.victim

        return when (val type = event.fragType) {
            is FragType.Suicide ->
                buildSuicideMessage(victim, type.assists)

            is FragType.Kill ->
                buildKillerMessage(victim, type.killer, type.assists, event.isTeamKill)

            is FragType.Indirect ->
                buildKillerMessage(victim, type.majorDamager, type.assists, event.isTeamKill)

            is FragType.Finisher ->
                buildFinisherMessage(victim, type.killer, type.majorDamager, type.assists)

            is FragType.Environment ->
                Translator.translate("metrics.message.died_self", (victim.displayName ?: victim.name))
        }
    }

    private fun buildSuicideMessage(victim: ServerPlayer, assists: List<NamedUuid>): MutableComponent {
        val message = Translator.translate("metrics.message.suicide", (victim.displayName ?: victim.name))
        appendAssists(victim.server, message, assists)
        return message
    }

    private fun buildKillerMessage(
        victim: ServerPlayer,
        killer: NamedUuid,
        assists: List<NamedUuid>,
        isTeamKill: Boolean
    ): MutableComponent {
        val killerName = getDisplayName(victim.server, killer)
        val key = if (isTeamKill) "metrics.message.teamkilled" else "metrics.message.killed"

        val message = Translator.translate(key, killerName, (victim.displayName ?: victim.name))
        appendAssists(victim.server, message, assists)
        return message
    }

    private fun buildFinisherMessage(
        victim: ServerPlayer,
        finisher: NamedUuid,
        topDamager: NamedUuid,
        assists: List<NamedUuid>
    ): MutableComponent {
        val message = Translator.translate(
            "metrics.message.finished_off",
            getDisplayName(victim.server, finisher),
            (victim.displayName ?: victim.name),
            getDisplayName(victim.server, topDamager)
        )

        appendAssists(victim.server, message, assists)
        return message
    }

    private fun appendAssists(server: MinecraftServer, message: MutableComponent, assists: List<NamedUuid>) {
        if (assists.isEmpty()) return

        message.append(Translator.translate("metrics.message.assists_prefix"))

        assists.take(2).forEachIndexed { index, assist ->
            if (index > 0) message.append(", ")
            message.append(Translator.translate("metrics.message.assist_entry", getDisplayName(server, assist)))
        }

        if (assists.size > 2) {
            message.append(Translator.translate("metrics.message.assists_more", assists.size - 2))
        }

        message.append(Translator.translate("metrics.message.assists_suffix"))
    }

    private fun getDisplayName(server: MinecraftServer, name: NamedUuid): Component {
        val player = server.playerList.getPlayer(name.uuid)
        return player?.displayName ?: Component.literal(name.name)
    }

    private fun broadcast(server: MinecraftServer?, message: Component) {
        server?.playerList?.broadcastSystemMessage(message, false)
    }
}
