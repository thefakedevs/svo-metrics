package ru.lavafrai.svogame.metrics.timeline.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ru.lavafrai.svogame.gameMod.trigger.SidePresence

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
    val modeId: String,
): GameTimelineEvent() {
}

@Serializable
@SerialName("game_ended")
data class GameEndedEvent(
    override val timestampMs: Long,
    val gameId: String,
    val winningTeam: String?,
    val scores: Map<String, Int>? = null,
    val reason: String? = null,
): GameTimelineEvent()

@Serializable
@SerialName("trigger_presence")
data class TriggerPresenceSnapshot(
    override val timestampMs: Long,
    val ticks: Int,
    val players: Map<String, Map<String, SidePresence>>,
) : GameTimelineEvent()
