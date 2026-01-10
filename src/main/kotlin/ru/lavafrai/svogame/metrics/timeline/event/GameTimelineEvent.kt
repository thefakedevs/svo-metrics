package ru.lavafrai.svogame.metrics.timeline.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.lavafrai.svogame.shared.models.SvoTeam

@Serializable
sealed class GameTimelineEvent {
    abstract val timestampMs: Long
}

@Serializable
@SerialName("game_started")
data class GameStartedEvent(
    override val timestampMs: Long,
    val gameId: String,
    val map: String,
): GameTimelineEvent() {
}

@Serializable
@SerialName("game_ended")
data class GameEndedEvent(
    override val timestampMs: Long,
    val gameId: String,
    val winningTeam: SvoTeam?,
): GameTimelineEvent() {
}