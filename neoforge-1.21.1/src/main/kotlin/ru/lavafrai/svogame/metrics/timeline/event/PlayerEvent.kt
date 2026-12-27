package ru.lavafrai.svogame.metrics.timeline.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("player_joined")
data class PlayerJoinedEvent(
    override val timestampMs: Long,
    val playerId: String,
    val nickname: String,
    val team: String
): GameTimelineEvent()

@Serializable
@SerialName("player_left")
data class PlayerLeftEvent(
    override val timestampMs: Long,
    val playerId: String,
    val reason: String? = null
) : GameTimelineEvent()

@Serializable
@SerialName("player_team_changed")
data class PlayerTeamChangedEvent(
    override val timestampMs: Long,
    val playerId: String,
    val previousTeam: String?,
    val newTeam: String,
) : GameTimelineEvent()

@Serializable
@SerialName("player_damage")
data class PlayerDamageEvent(
    override val timestampMs: Long,

    val victimId: String,
    val attackerId: String? = null,

    val damage: Float,
    val source: DamageSource,
    val headshot: Boolean = false,
) : GameTimelineEvent()

@Serializable
@SerialName("player_death")
data class PlayerDeathEvent(
    override val timestampMs: Long,

    val victimId: String,
    val killerId: String? = null,

    val totalDamage: Float,
    val source: DamageSource,
) : GameTimelineEvent()

@Serializable
data class DamageSource(
    val type: String,
    val weaponId: String? = null
)

@Serializable
@SerialName("money_movement")
data class MoneyMovementEvent(
    override val timestampMs: Long,

    val playerId: String,
    val amountDelta: Int,
    val balanceBefore: Int,
    val balanceAfter: Int,

    val reason: String,
    val actorId: String? = null,
    val counterpartyId: String? = null,
    val transactionId: String? = null,
    val metadata: Map<String, String> = emptyMap(),
) : GameTimelineEvent()

@Serializable
@SerialName("vehicle_damage")
data class VehicleDamageEvent(
    override val timestampMs: Long,

    val vehicleId: String,
    val vehicleEntityId: String,
    val vehicleType: String? = null,
    val vehicleHealth: Float,
    val vehicleMaxHealth: Float,

    val attackerId: String? = null,
    val vehicleOwnerId: String? = null,

    val damage: Float,
    val source: DamageSource,
    val isFatal: Boolean = false
) : GameTimelineEvent()

@Serializable
@SerialName("vehicle_destroyed")
data class VehicleDestroyedEvent(
    override val timestampMs: Long,

    val vehicleId: String,
    val vehicleEntityId: String,
    val vehicleType: String? = null,
    val vehicleMaxHealth: Float,

    val attackerId: String? = null,
    val vehicleOwnerId: String? = null,

    val finalDamage: Float,
    val source: DamageSource,

    val isTeamKill: Boolean = false
) : GameTimelineEvent()
