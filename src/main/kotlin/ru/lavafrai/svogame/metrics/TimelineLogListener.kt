package ru.lavafrai.svogame.metrics

import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.api.SvoMoneyMovementEvent
import ru.lavafrai.svogame.metrics.api.SvoTeamChangeEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent
import ru.lavafrai.svogame.metrics.timeline.GameTimelineRecorder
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
import ru.lavafrai.svogame.shared.models.SvoTeam

class TimelineLogListener(
    private val recorderProvider: () -> GameTimelineRecorder?,
    private val gameProvider: () -> OngoingGame?
) {

    @SubscribeEvent
    fun onDamage(event: SvoDamageEvent) {
        val recorder = recorderProvider() ?: return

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

    @SubscribeEvent
    fun onFrag(event: SvoFragEvent) {
        val recorder = recorderProvider() ?: return

        recorder.record(
            PlayerDeathEvent(
                timestampMs = event.timestampMs,
                victimId = event.victim.stringUUID,
                killerId = event.killer?.stringUUID,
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
        val recorder = recorderProvider() ?: return

        recorder.record(
            PlayerTeamChangedEvent(
                timestampMs = event.timestampMs,
                playerId = event.player.stringUUID,
                previousTeam = event.previousTeam,
                newTeam = event.newTeam,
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
        val recorder = recorderProvider() ?: return

        val game = gameProvider()
        val playerUUID = event.entity.uuid
        val team = when {
            game == null -> null
            game.attackTeam.any { it.uuid == playerUUID } -> SvoTeam.Attack
            game.defenseTeam.any { it.uuid == playerUUID } -> SvoTeam.Defense
            game.spectatorTeam.any { it.uuid == playerUUID } -> SvoTeam.Spectators
            else -> null
        }

        recorder.record(
            PlayerJoinedEvent(
                timestampMs = System.currentTimeMillis(),
                playerId = event.entity.stringUUID,
                nickname = event.entity.name.string,
                team = team?.name ?: ""
            )
        )
    }

    @SubscribeEvent
    fun onPlayerLogout(event: PlayerEvent.PlayerLoggedOutEvent) {
        val recorder = recorderProvider() ?: return

        recorder.record(
            PlayerLeftEvent(
                timestampMs = System.currentTimeMillis(),
                playerId = event.entity.stringUUID,
                reason = null
            )
        )
    }
}
