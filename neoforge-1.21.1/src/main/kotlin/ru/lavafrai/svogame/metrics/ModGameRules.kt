package ru.lavafrai.svogame.metrics

import net.minecraft.world.level.GameRules
import ru.lavafrai.svogame.gameMod.shared.api.SvoGameRules

object ModGameRules {
    lateinit var LOG_DAMAGE_TO_CHAT: GameRules.Key<GameRules.BooleanValue>
        private set

    fun register() {
        LOG_DAMAGE_TO_CHAT = SvoGameRules.registerBoolean("logDamageToChat", GameRules.Category.CHAT, false)
    }
}
