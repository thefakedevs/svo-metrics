package ru.lavafrai.svogame.metrics.timeline

import kotlinx.serialization.json.Json
import ru.lavafrai.svogame.metrics.timeline.event.GameTimelineEvent
import ru.lavafrai.svogame.shared.models.game.status.OngoingGame
import java.io.BufferedWriter
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

class GameTimelineRecorder(
    val gameId: String,
): Closeable {
    private val json = Json {
        encodeDefaults = true
        classDiscriminator = "type"
    }
    private val timelineFile: Path = BASE_DIR.resolve(gameId).resolve("timeline.ndjson")
    private val writer: BufferedWriter

    init {
        Files.createDirectories(timelineFile.parent)

        writer = Files.newBufferedWriter(
            timelineFile,
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
            StandardOpenOption.APPEND
        )
    }

    @Synchronized
    fun record(event: GameTimelineEvent) {
        val line = json.encodeToString(GameTimelineEvent.serializer(), event)
        writer.write(line)
        writer.newLine()
        writer.flush()
    }

    @Synchronized
    override fun close() {
        writer.close()
    }

    companion object {
        val BASE_DIR = Path.of("svogame_metrics")

        fun tryToRestore(gameId: String): GameTimelineRecorder? {
            val timelineFile = BASE_DIR.resolve(gameId).resolve("timeline.ndjson")
            return if (Files.isRegularFile(timelineFile) && Files.size(timelineFile) > 0) {
                GameTimelineRecorder(gameId)
            } else {
                null
            }
        }

        fun restoreOrCreate(gameId: String, game: OngoingGame): GameTimelineRecorder {
            return tryToRestore(gameId) ?: GameTimelineRecorder(gameId).also {
                it.record(
                    ru.lavafrai.svogame.metrics.timeline.event.GameStartedEvent(
                        timestampMs = System.currentTimeMillis(),
                        gameId = game.gameId.toString(),
                        map = game.mapInfo.mapId,
                        modeId = game.modeId.value,
                    )
                )
            }
        }
    }
}
