package ru.lavafrai.svogame.metrics

import com.google.gson.JsonParser
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.io.InputStreamReader

object Translator {
    private val messages = mutableMapOf<String, List<String>>()

    init {
        loadMessages()
    }

    private fun loadMessages() {
        val path = "/assets/metrics/messages.json"
        val stream = javaClass.getResourceAsStream(path)
        if (stream != null) {
            try {
                val jsonObject = JsonParser.parseReader(InputStreamReader(stream, Charsets.UTF_8)).asJsonObject
                for ((key, element) in jsonObject.entrySet()) {
                    if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
                        messages[key] = listOf(element.asString)
                    } else if (element.isJsonArray) {
                        val list = mutableListOf<String>()
                        element.asJsonArray.forEach { list.add(it.asString) }
                        messages[key] = list
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun translate(key: String, vararg args: Any): MutableComponent {
        val list = messages[key] ?: return Component.literal(key)
        val template = list.random()

        return formatComponent(template, *args)
    }

    private fun formatComponent(template: String, vararg args: Any): MutableComponent {
        val component = Component.empty()
        var lastIndex = 0
        var argIndex = 0

        while (true) {
            val index = template.indexOf("%s", lastIndex)
            if (index == -1) {
                component.append(Component.literal(template.substring(lastIndex)))
                break
            }

            component.append(Component.literal(template.substring(lastIndex, index)))

            if (argIndex < args.size) {
                val arg = args[argIndex]
                if (arg is Component) {
                    component.append(arg)
                } else {
                    component.append(Component.literal(arg.toString()))
                }
                argIndex++
            }

            lastIndex = index + 2
        }

        return component
    }
}
