package ru.lavafrai.svogame.metrics.timeline

import com.mojang.logging.LogUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import ru.lavafrai.svogame.shared.models.SvoTeam
import java.io.BufferedWriter
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*
import java.util.UUID
import kotlin.math.round

/** Elapsed server time. Do not invent missing frames when a tick stalls. */
internal class SampleClock {
    private var next: Long? = null

    fun due(now: Long): Boolean {
        val remaining = now - (next ?: now)
        if (remaining < 0) return false
        next = now + (1_000_000_000L - remaining % 1_000_000_000L)
        return true
    }
}

@Serializable
internal data class PositionFrame(val gameId: String, val timestampMs: Long, val players: List<PositionSample>)

@Serializable
internal data class PositionSample(
    val playerId: String,
    val team: String,
    val dimension: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val segment: String,
    val vehicle: String? = null,
    val vehicleId: String? = null,
)

/** Only the match thread touches players or the journal. Keep the existing timeline independent. */
internal class MatchPositions(private val gameId: String, private val directory: Path) : Closeable {
    private val clock = SampleClock()
    private val segments = mutableMapOf<UUID, Segment>()
    private var output: BufferedWriter? = null
    private var failed = false

    private class Segment(val entityId: Int, val team: String, val dimension: String) {
        val id = UUID.randomUUID().toString()
    }

    fun due() = clock.due(System.nanoTime())

    fun split(id: UUID) { segments.remove(id) }

    fun sample(players: List<ServerPlayer>, teams: Map<UUID, String>, timestampMs: Long) {
        if (failed) return
        try {
            val rows = players.mapNotNull { player ->
                val team = teams[player.uuid]
                if (team.isNullOrBlank() || team == SvoTeam.Spectators.name ||
                    player.isSpectator || !player.isAlive || player.isRemoved) {
                    split(player.uuid)
                    return@mapNotNull null
                }
                val dimension = player.level().dimension().location().toString()
                val segment = segments[player.uuid]?.takeIf {
                    it.entityId == player.id && it.team == team && it.dimension == dimension
                } ?: Segment(player.id, team, dimension).also { segments[player.uuid] = it }
                val mount = player.rootVehicle.takeIf { it !== player }
                PositionSample(
                    player.stringUUID, team, dimension, cm(player.x), cm(player.y), cm(player.z), segment.id,
                    mount?.let { BuiltInRegistries.ENTITY_TYPE.getKey(it.type).toString() }, mount?.stringUUID
                )
            }
            if (rows.isEmpty()) return
            val line = Json.encodeToString(PositionFrame.serializer(), PositionFrame(gameId, timestampMs, rows))
            val writer = output ?: Files.newBufferedWriter(directory.resolve(FILE), CREATE, APPEND).also { output = it }
            writer.write(line)
            writer.newLine()
            writer.flush()
        } catch (e: Exception) {
            failed = true
            LOGGER.error("Cannot record positions for game {}. Ordinary metrics remain active", gameId, e)
            close()
        }
    }

    override fun close() {
        try {
            output?.close()
        } catch (e: Exception) {
            LOGGER.error("Cannot close position journal for game {}", gameId, e)
        } finally {
            output = null
            segments.clear()
        }
    }

    companion object {
        const val FILE = "positions.ndjson"
        private val LOGGER = LogUtils.getLogger()
        private fun cm(v: Double) = round(v * 100.0) / 100.0
    }
}
