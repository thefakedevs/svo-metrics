package ru.lavafrai.svogame.metrics

import net.minecraft.world.level.GameRules
import java.lang.reflect.Method
import java.lang.reflect.Modifier

object ModGameRules {
    var LOG_DAMAGE_TO_CHAT: GameRules.Key<GameRules.BooleanValue>? = null

    fun register() {
        try {
            var method: Method? = null
            try {
                method = GameRules::class.java.getDeclaredMethod("register", String::class.java, GameRules.Category::class.java, GameRules.Type::class.java)
} catch (_: NoSuchMethodException) {
                val methods = GameRules::class.java.declaredMethods
                for (m in methods) {
                    if (Modifier.isStatic(m.modifiers) && m.parameterCount == 3) {
                        val params = m.parameterTypes
                        if (params[0] == String::class.java && params[1] == GameRules.Category::class.java && params[2] == GameRules.Type::class.java) {
                            method = m
                            break
                        }
                    }
                }
            }

            if (method != null) {
                method.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                LOG_DAMAGE_TO_CHAT = method.invoke(null, "logDamageToChat", GameRules.Category.CHAT, GameRules.BooleanValue.create(false)) as GameRules.Key<GameRules.BooleanValue>
            } else {
                throw RuntimeException("Could not find GameRules.register method via reflection")
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

