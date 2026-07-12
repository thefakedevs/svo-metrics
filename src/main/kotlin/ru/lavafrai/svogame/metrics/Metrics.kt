@file:Suppress("DEPRECATION", "removal")

package ru.lavafrai.svogame.metrics

import com.mojang.logging.LogUtils
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent
import ru.lavafrai.svogame.metrics.config.MetricsConfig
import ru.lavafrai.svogame.metrics.damage.DamageListener
import ru.lavafrai.svogame.metrics.damage.DamageLogListener
import ru.lavafrai.svogame.metrics.damage.DeathAnnouncerListener
import ru.lavafrai.svogame.metrics.game.GameListener
import ru.lavafrai.svogame.metrics.timeline.GameTimelineRecorder
import ru.lavafrai.svogame.metrics.timeline.event.GameEndedEvent
import ru.lavafrai.svogame.shared.models.SvoTeam
import ru.lavafrai.svogame.shared.models.game.status.OngoingGame
import thedarkcolour.kotlinforforge.forge.MOD_BUS

@Mod(Metrics.MODID)
class Metrics {
    companion object {
        const val MODID = "metrics"
        private val LOGGER = LogUtils.getLogger()
        private lateinit var instance: Metrics
    }

    var game: OngoingGame? = null
    var timelineRecorder: GameTimelineRecorder? = null

    init {
        //if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            initializeMod()
        //} else {
        //    LOGGER.info("Metrics mod is disabled on client side.")
        //}
    }

    fun initializeMod() {
        instance = this
        MOD_BUS.addListener(this::commonSetup)
        MetricsConfig.register()
        ModGameRules.register()
    }

    private fun commonSetup(@Suppress("UNUSED_PARAMETER") event: FMLCommonSetupEvent) {
        LOGGER.info("Metrics mod started")
        MinecraftForge.EVENT_BUS.register(DamageListener())
        MinecraftForge.EVENT_BUS.register(DeathAnnouncerListener())
        MinecraftForge.EVENT_BUS.register(TimelineLogListener({ timelineRecorder }, { game }))
        MinecraftForge.EVENT_BUS.register(DamageLogListener())
        MinecraftForge.EVENT_BUS.register(
            GameListener(
                onGameStarted = { gameStarted(it.game) },
                onGameResumed = { gameResumed(it.game) },
                onGameEnded = { gameEnded(it.game, it.winner) },
            )
        )
        timelineRecorder = GameTimelineRecorder("nogame")
    }

    fun gameStarted(ongoingGame: OngoingGame) {
        LOGGER.info("Metrics mod associated with game: ${ongoingGame.gameId}")
        this.game = ongoingGame
        timelineRecorder?.close()
        this.timelineRecorder = GameTimelineRecorder.restoreOrCreate(
            ongoingGame.gameId.toString(),
            ongoingGame,
        )
    }

    fun gameResumed(ongoingGame: OngoingGame) {
        LOGGER.info("Metrics mod re-associated with game: ${ongoingGame.gameId}")
        this.game = ongoingGame
        timelineRecorder?.close()
        this.timelineRecorder = GameTimelineRecorder.restoreOrCreate(
            ongoingGame.gameId.toString(),
            ongoingGame,
        )
    }

    fun gameEnded(@Suppress("UNUSED_PARAMETER") ongoingGame: OngoingGame, winner: SvoTeam?) {
        LOGGER.info("Metrics mod disassociating from game: ${game?.gameId}")
        this.game = null
        if (timelineRecorder == null) {
            LOGGER.warn("Timeline recorder is null on game end.")
            return
        }

        val gameMetrics = timelineRecorder!!
        timelineRecorder = GameTimelineRecorder("nogame")

        gameMetrics.record(GameEndedEvent(
            timestampMs = System.currentTimeMillis(),
            gameId = gameMetrics.gameId,
            winningTeam = winner,
        ))
        gameMetrics.close()
        uploadGameTimeline(gameMetrics.gameId)
    }

    /**
     * Uploads game timeline file to the server
     * @param gameId The game ID to upload timeline for
     */
    fun uploadGameTimeline(gameId: String) {
        val timelineFile = GameTimelineRecorder.BASE_DIR.resolve(gameId).resolve("timeline.ndjson")

        if (!java.nio.file.Files.exists(timelineFile)) {
            LOGGER.warn("Timeline file for game $gameId not found: $timelineFile")
            return
        }

        Thread {
            try {
                val apiUrl = MetricsConfig.API_URL.get()
                val apiSecret = MetricsConfig.API_SECRET.get()

                val normalizedApiUrl = apiUrl.trimEnd('/')
                val timelineEndpoint = if (normalizedApiUrl.endsWith("/timeline")) {
                    normalizedApiUrl
                } else {
                    "$normalizedApiUrl/timeline"
                }
                val url = java.net.URL("$timelineEndpoint/$gameId")
                LOGGER.info("Uploading timeline for game $gameId to $url")
                val connection = url.openConnection() as java.net.HttpURLConnection

                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 120_000
                connection.setFixedLengthStreamingMode(java.nio.file.Files.size(timelineFile))
                connection.setRequestProperty("Content-Type", "application/x-ndjson")
                connection.setRequestProperty("Authorization", apiSecret)

                java.nio.file.Files.newInputStream(timelineFile).use { input ->
                    connection.outputStream.use { output ->
                        input.copyTo(output)
                    }
                }

                val responseCode = connection.responseCode
                if (responseCode == java.net.HttpURLConnection.HTTP_OK || responseCode == java.net.HttpURLConnection.HTTP_CREATED) {
                    LOGGER.info("Successfully uploaded timeline for game $gameId")
                } else {
                    val responseBody = connection.errorStream
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?.take(4096)
                        .orEmpty()
                    LOGGER.error(
                        "Failed to upload timeline for game $gameId. Response code: $responseCode, body: $responseBody"
                    )
                }

                connection.disconnect()
            } catch (e: Exception) {
                LOGGER.error("Error uploading timeline for game $gameId: ${e.message}", e)
            }
        }.start()
    }
}
