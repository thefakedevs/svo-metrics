package ru.lavafrai.svogame.metrics

import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.bus.api.EventPriority
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.api.SvoMoneyMovementEvent
import ru.lavafrai.svogame.metrics.api.SvoTeamChangeEvent
import ru.lavafrai.svogame.gameMod.trigger.TriggerPresenceEvent
import ru.lavafrai.svogame.metrics.timeline.event.TriggerPresenceSnapshot
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent
import ru.lavafrai.svogame.metrics.timeline.GameTimelineRecorder
import ru.lavafrai.svogame.metrics.timeline.MatchPositions
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDamageEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDeathEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerJoinedEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerLeftEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerTeamChangedEvent
import ru.lavafrai.svogame.metrics.timeline.event.MoneyMovementEvent
import ru.lavafrai.svogame.metrics.timeline.event.VehicleDamageEvent
import ru.lavafrai.svogame.metrics.timeline.event.VehicleDestroyedEvent
import ru.lavafrai.svogame.shared.models.game.status.OngoingGame
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.server.ServerLifecycleHooks
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.ServerTickEvent
import ru.lavafrai.svogame.metrics.game.MatchTeams
import ru.lavafrai.svogame.shared.models.SvoTeam
import java.util.UUID

class TimelineLogListener(
    private val recorderProvider: () -> GameTimelineRecorder?,
    private val gameProvider: () -> OngoingGame?
) {
    private val teams = mutableMapOf<UUID, String>()

    private var positions: MatchPositions? = null

    fun reset() {
        positions?.close()
        positions = null
        teams.clear()
    }

    fun beginMatch() {
        reset()
        val id = gameProvider()?.gameId?.toString() ?: return
        positions = MatchPositions(id, GameTimelineRecorder.BASE_DIR.resolve(id))
        // Players may have connected before the operator started the match.
        ServerLifecycleHooks.getCurrentServer()?.playerList?.players?.forEach(::recordJoin)
    }

    @SubscribeEvent
    fun onTriggerPresence(event: TriggerPresenceEvent) {
        if (gameProvider()?.gameId != event.gameId) return
        val now = System.currentTimeMillis()
        ServerLifecycleHooks.getCurrentServer()?.playerList?.players
            ?.filter { it.uuid in teams }?.forEach { refreshTeam(it, now) }
        recorderProvider()?.record(TriggerPresenceSnapshot(now, event.ticks, event.players))
    }

    @SubscribeEvent
    fun onTick(event: ServerTickEvent.Post) {
        val journal = positions ?: return
        if (gameProvider() == null || !journal.due()) return
        val now = System.currentTimeMillis()
        val players = event.server.playerList.players
        players.forEach { refreshTeam(it, now) }
        journal.sample(players, teams, now)
    }

    private fun refreshTeam(player: ServerPlayer, timestampMs: Long = System.currentTimeMillis()) {
        val game = gameProvider() ?: return
        val previous = teams[player.uuid] ?: return recordJoin(player, timestampMs)
        val current = MatchTeams.timelineName(player, game)
        if (previous != current) {
            NeoForge.EVENT_BUS.post(SvoTeamChangeEvent(player, previous, current, timestampMs))
        }
    }

    @SubscribeEvent
    fun onDamage(event: SvoDamageEvent) {
        val recorder = recorderProvider() ?: return
        refreshTeam(event.victim, event.timestampMs)
        event.attacker?.let { refreshTeam(it, event.timestampMs) }

        recorder.record(
            PlayerDamageEvent(
                timestampMs = event.timestampMs,
                victimId = event.victim.stringUUID,
                attackerId = event.attacker?.stringUUID,
                damage = event.amount,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                ),
                headshot = event.isHeadshot
            )
        )
    }

    // Record a death before the Shop listener posts a nested money movement.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun onFrag(event: SvoFragEvent) {
        positions?.split(event.victim.uuid)
        val recorder = recorderProvider() ?: return
        refreshTeam(event.victim, event.timestampMs)
        event.killer?.let { refreshTeam(it, event.timestampMs) }

        recorder.record(
            PlayerDeathEvent(
                timestampMs = event.timestampMs,
                victimId = event.victim.stringUUID,
                killerId = event.killerId?.toString(),
                totalDamage = event.totalDamage,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                )
            )
        )
    }

    @SubscribeEvent
    fun onVehicleDamage(event: SvoVehicleDamageEvent) {
        val recorder = recorderProvider() ?: return
        event.attackerPlayer?.let { refreshTeam(it, event.timestampMs) }
        event.vehicleOwnerPlayer?.let { refreshTeam(it, event.timestampMs) }

        recorder.record(
            VehicleDamageEvent(
                timestampMs = event.timestampMs,
                vehicleId = event.vehicleId,
                vehicleEntityId = event.vehicle.stringUUID,
                vehicleType = event.vehicleType.name.uppercase(),
                vehicleHealth = event.vehicleHealth,
                vehicleMaxHealth = event.vehicleMaxHealth,
                attackerId = event.attackerPlayer?.stringUUID,
                vehicleOwnerId = event.vehicleOwnerPlayer?.stringUUID,
                damage = event.amount,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                ),
                isFatal = event.isFatal
            )
        )
    }

    @SubscribeEvent
    fun onVehicleDestroyed(event: SvoVehicleDestroyedEvent) {
        val recorder = recorderProvider() ?: return
        event.attackerPlayer?.let { refreshTeam(it, event.timestampMs) }
        event.vehicleOwnerPlayer?.let { refreshTeam(it, event.timestampMs) }

        recorder.record(
            VehicleDestroyedEvent(
                timestampMs = event.timestampMs,
                vehicleId = event.vehicleId,
                vehicleEntityId = event.vehicle.stringUUID,
                vehicleType = event.vehicleType.name.uppercase(),
                vehicleMaxHealth = event.vehicleMaxHealth,
                attackerId = event.attackerPlayer?.stringUUID,
                vehicleOwnerId = event.vehicleOwnerPlayer?.stringUUID,
                finalDamage = event.finalDamage,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                ),
                isTeamKill = event.isTeamKill
            )
        )
    }

    @SubscribeEvent
    fun onTeamChange(event: SvoTeamChangeEvent) {
        positions?.split(event.player.uuid)
        val recorder = recorderProvider() ?: return
        teams[event.player.uuid] = event.newTeam

        recorder.record(
            PlayerTeamChangedEvent(
                timestampMs = event.timestampMs,
                playerId = event.player.stringUUID,
                previousTeam = event.previousTeam,
                // Backend accepts a missing team on join, but requires a nonempty newTeam.
                newTeam = event.newTeam.ifBlank { SvoTeam.Spectators.name },
            )
        )
    }

    @SubscribeEvent
    fun onMoneyMovement(event: SvoMoneyMovementEvent) {
        val recorder = recorderProvider() ?: return

        recorder.record(
            MoneyMovementEvent(
                timestampMs = event.timestampMs,
                playerId = event.playerId,
                amountDelta = event.amountDelta,
                balanceBefore = event.balanceBefore,
                balanceAfter = event.balanceAfter,
                reason = event.reason,
                actorId = event.actorId,
                counterpartyId = event.counterpartyId,
                transactionId = event.transactionId,
                metadata = event.metadata,
            )
        )
    }

    @SubscribeEvent
    fun onPlayerLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (!teams.containsKey(player.uuid)) recordJoin(player)
    }

    private fun recordJoin(player: ServerPlayer, timestampMs: Long = System.currentTimeMillis()) {
        val recorder = recorderProvider() ?: return
        val team = MatchTeams.timelineName(player, gameProvider())
        teams[player.uuid] = team

        recorder.record(
            PlayerJoinedEvent(
                timestampMs = timestampMs,
                playerId = player.stringUUID,
                nickname = player.name.string,
                team = team
            )
        )
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        positions?.split(event.entity.uuid)
        val recorder = recorderProvider() ?: return
        teams.remove(event.entity.uuid)

        recorder.record(
            PlayerLeftEvent(
                timestampMs = System.currentTimeMillis(),
                playerId = event.entity.stringUUID,
                reason = null
            )
        )
    }
}
