package ru.lavafrai.svogame.metrics.util

import com.google.gson.JsonParser
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.io.InputStreamReader

/**
 * Загружает и форматирует локализованные сообщения
 */
object Translator {
    private val messages = mutableMapOf<String, List<String>>()

    init {
        loadMessages()
    }

    private fun loadMessages() {
        val stream = javaClass.getResourceAsStream("/assets/metrics/messages.json") ?: return

        try {
            InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                val json = JsonParser.parseReader(reader).asJsonObject
                json.entrySet().forEach { (key, element) ->
                    messages[key] = when {
                        element.isJsonPrimitive -> listOf(element.asString)
                        element.isJsonArray -> element.asJsonArray.map { it.asString }
                        else -> emptyList()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun translate(key: String, vararg args: Any): MutableComponent {
        val templates = messages[key] ?: return Component.literal(key)
        return formatComponent(templates.random(), *args)
    }

    private fun formatComponent(template: String, vararg args: Any): MutableComponent {
        val result = Component.empty()
        var lastIndex = 0
        var argIndex = 0

        while (true) {
            val placeholderIndex = template.indexOf("%s", lastIndex)

            if (placeholderIndex == -1) {
                result.append(Component.literal(template.substring(lastIndex)))
                break
            }

            result.append(Component.literal(template.substring(lastIndex, placeholderIndex)))

            if (argIndex < args.size) {
                val arg = args[argIndex++]
                result.append(if (arg is Component) arg else Component.literal(arg.toString()))
            }

            lastIndex = placeholderIndex + 2
        }

        return result
    }
}
