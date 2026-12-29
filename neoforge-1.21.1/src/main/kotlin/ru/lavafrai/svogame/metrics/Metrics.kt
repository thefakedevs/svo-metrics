package ru.lavafrai.svogame.metrics

import com.mojang.logging.LogUtils
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.IEventBus
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.Mod
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent
import net.neoforged.neoforge.event.server.ServerStoppedEvent
import ru.lavafrai.svogame.metrics.config.MetricsConfig
import ru.lavafrai.svogame.metrics.damage.DamageListener
import ru.lavafrai.svogame.metrics.damage.DamageLogListener
import ru.lavafrai.svogame.metrics.damage.DeathAnnouncerListener
import ru.lavafrai.svogame.metrics.game.GameListener
import ru.lavafrai.svogame.metrics.timeline.GameTimelineRecorder
import ru.lavafrai.svogame.metrics.timeline.MatchPositions
import java.nio.file.Files
import ru.lavafrai.svogame.metrics.timeline.TimelineUploader
import ru.lavafrai.svogame.metrics.timeline.event.GameEndedEvent
import ru.lavafrai.svogame.shared.models.SvoTeam
import ru.lavafrai.svogame.shared.models.game.status.OngoingGame

@Mod(Metrics.MODID)
class Metrics(modBus: IEventBus) {
    companion object {
        const val MODID = "metrics"
        private val LOGGER = LogUtils.getLogger()
    }

    var game: OngoingGame? = null
        private set
    var timelineRecorder: GameTimelineRecorder? = null
        private set
    private val timeline = TimelineLogListener({ timelineRecorder }, { game })
    private lateinit var damage: DamageListener

    init {
        modBus.addListener(FMLCommonSetupEvent::class.java, this::commonSetup)
        MetricsConfig.register()
    }

    private fun commonSetup(event: FMLCommonSetupEvent) {
        event.enqueueWork {
            ModGameRules.register()
            damage = DamageListener()
            NeoForge.EVENT_BUS.register(this)
            NeoForge.EVENT_BUS.register(damage)
            NeoForge.EVENT_BUS.register(DeathAnnouncerListener())
            NeoForge.EVENT_BUS.register(timeline)
            NeoForge.EVENT_BUS.register(DamageLogListener())
            NeoForge.EVENT_BUS.register(GameListener(
                onGameStarted = { gameStarted(it.game) },
                onGameResumed = { gameResumed(it.game) },
                onGameEnded = { gameEnded(it.game, it.winner) },
            ))
            LOGGER.info("Metrics mod started")
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun onServerStart(@Suppress("UNUSED_PARAMETER") event: ServerAboutToStartEvent) {
        if (timelineRecorder == null) timelineRecorder = GameTimelineRecorder("nogame")
    }

    @SubscribeEvent
    fun onServerStop(@Suppress("UNUSED_PARAMETER") event: ServerStoppedEvent) {
        timelineRecorder?.close()
        timelineRecorder = null
        game = null
        timeline.reset()
        damage.reset()
    }

    fun gameStarted(ongoingGame: OngoingGame) {
        if (game?.gameId == ongoingGame.gameId) return
        LOGGER.info("Metrics mod associated with game {}", ongoingGame.gameId)
        game = ongoingGame
        timelineRecorder?.close()
        timelineRecorder = GameTimelineRecorder.restoreOrCreate(ongoingGame.gameId.toString(), ongoingGame)
        damage.reset()
        timeline.beginMatch()
    }

    fun gameResumed(ongoingGame: OngoingGame) = gameStarted(ongoingGame)

    fun gameEnded(ongoingGame: OngoingGame, winner: SvoTeam?) {
        if (game?.gameId != ongoingGame.gameId) return
        val gameMetrics = timelineRecorder ?: return
        LOGGER.info("Metrics mod disassociating from game {}", gameMetrics.gameId)
        game = null
        timelineRecorder = GameTimelineRecorder("nogame")
        timeline.reset()
        damage.reset()
        gameMetrics.use {
            it.record(GameEndedEvent(
                timestampMs = System.currentTimeMillis(),
                gameId = it.gameId,
                // Keep the established Attack / Defense spelling on the metrics wire.
                winningTeam = winner?.name ?: ongoingGame.result?.winnerId,
                scores = ongoingGame.result?.scores,
                reason = ongoingGame.result?.reason,
            ))
        }
        uploadGameTimeline(gameMetrics.gameId)
    }

    fun uploadGameTimeline(gameId: String) {
        val apiUrl = MetricsConfig.API_URL.get().trim()
        val secret = MetricsConfig.API_SECRET.get().trim()
        if (!TimelineUploader.isConfigured(apiUrl, secret)) {
            LOGGER.info("Metrics upload disabled. Saved local timeline for game {}", gameId)
            return
        }
        val file = GameTimelineRecorder.BASE_DIR.resolve(gameId).resolve("timeline.ndjson")
        Thread({
            try {
                val status = TimelineUploader.post(apiUrl, secret, gameId, file)
                if (status == 200 || status == 201) {
                    LOGGER.info("Uploaded timeline for game {} (HTTP {})", gameId, status)
                } else {
                    LOGGER.error("Failed to upload timeline for game {} (HTTP {}). Local copy retained", gameId, status)
                    return@Thread
                }
            } catch (e: Exception) {
                LOGGER.error("Failed to upload timeline for game {} ({}). Local copy retained", gameId, e.javaClass.simpleName)
                return@Thread
            }
            val positions = file.resolveSibling(MatchPositions.FILE)
            if (!Files.isRegularFile(positions)) return@Thread
            try {
                val status = TimelineUploader.postPositions(apiUrl, secret, gameId, positions)
                if (status == 200 || status == 201) {
                    LOGGER.info("Uploaded player positions for game {} (HTTP {})", gameId, status)
                } else {
                    LOGGER.error("Failed to upload positions for game {} (HTTP {}). Local copy retained", gameId, status)
                }
            } catch (e: Exception) {
                LOGGER.error("Failed to upload positions for game {} ({}). Local copy retained", gameId, e.javaClass.simpleName)
            }
        }, "SVO Metrics upload").start()
    }
}
