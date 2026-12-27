package ru.lavafrai.svogame.metrics.game

import net.minecraft.server.level.ServerPlayer
import ru.lavafrai.svogame.gameMod.shared.api.SvoTeamResolver
import ru.lavafrai.svogame.gameMod.shared.data.TeamManager
import ru.lavafrai.svogame.shared.models.match.GameModeIds
import ru.lavafrai.svogame.shared.models.SvoTeam
import ru.lavafrai.svogame.shared.models.game.status.OngoingGame

object MatchTeams {
    /** Keep CTF's historical wire names. Other modes own their stable identifiers. */
    fun timelineName(player: ServerPlayer, game: OngoingGame?): String {
        val assignment = SvoTeamResolver.resolveForMatch(player, game)
        if (assignment.observer) return SvoTeam.Spectators.name
        val id = assignment.teamId ?: return ""
        val mode = game?.modeId?.value ?: SvoTeamResolver.activeMode(player.server)
        if (mode != GameModeIds.CTF.value && mode != SvoTeamResolver.DEFAULT_MODE) return id
        return when (id) {
            TeamManager.ATTACK_TEAM_NAME -> SvoTeam.Attack.name
            TeamManager.DEFENCE_TEAM_NAME -> SvoTeam.Defense.name
            else -> id
        }
    }

    @JvmStatic
    fun sameTeam(victim: ServerPlayer, attacker: ServerPlayer): Boolean =
        SvoTeamResolver.sameTeam(victim, attacker)
}
