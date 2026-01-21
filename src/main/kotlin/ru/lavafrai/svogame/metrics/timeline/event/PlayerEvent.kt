package ru.lavafrai.svogame.metrics.timeline.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("player_joined")
data class PlayerJoinedEvent(
    override val timestampMs: Long,
    val playerId: String,
    val nickname: String
): GameTimelineEvent()

@Serializable
@SerialName("player_left")
data class PlayerLeftEvent(
    override val timestampMs: Long,
    val playerId: String,
    val reason: String? = null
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