package ru.lavafrai.svogame.metrics.game

import com.mojang.logging.LogUtils
import net.neoforged.bus.api.SubscribeEvent
import ru.lavafrai.svogame.gameMod.shared.api.events.GameEndedEvent
import ru.lavafrai.svogame.gameMod.shared.api.events.GameResumedEvent
import ru.lavafrai.svogame.gameMod.shared.api.events.GameStartedEvent

class GameListener(
    val onGameStarted: ((event: GameStartedEvent) -> Unit),
    val onGameResumed: ((event: GameResumedEvent) -> Unit),
    val onGameEnded: ((event: GameEndedEvent) -> Unit),
) {
    companion object {
        private val LOGGER = LogUtils.getLogger()
    }

    @SubscribeEvent
    fun onGameResume(event: GameResumedEvent) {
        LOGGER.info("Game resume event received: ${event.game.gameId}")
        onGameResumed(event)
    }

    @SubscribeEvent
    fun onGameStart(event: GameStartedEvent) {
        LOGGER.info("Game start event received: ${event.game.gameId}")
        onGameStarted(event)
    }

    @SubscribeEvent
    fun onGameEnd(event: GameEndedEvent) {
        LOGGER.info("Game finished event received: ${event.game.gameId}")
        onGameEnded(event)
    }
}
