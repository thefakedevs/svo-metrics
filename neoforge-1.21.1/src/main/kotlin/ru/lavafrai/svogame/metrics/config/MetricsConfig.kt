package ru.lavafrai.svogame.metrics.config

import net.neoforged.neoforge.common.ModConfigSpec
import net.neoforged.fml.ModLoadingContext
import net.neoforged.fml.config.ModConfig

/**
 * Конфигурация мода
 */
object MetricsConfig {
    private val BUILDER = ModConfigSpec.Builder()

    val API_URL: ModConfigSpec.ConfigValue<String> = BUILDER
        .comment("Metrics endpoint ending in /api/metrics or /api/metrics/timeline. Empty keeps timelines local.")
        .define("apiUrl", "")

    val API_SECRET: ModConfigSpec.ConfigValue<String> = BUILDER
        .comment("Private upload token. Set on the server only. Never distribute this file with a client pack.")
        .define("apiSecret", "")

    private val SPEC: ModConfigSpec = BUILDER.build()

    fun register() {
        // Type.SERVER is automatically synchronized to clients by NeoForge.
        ModLoadingContext.get().activeContainer.registerConfig(ModConfig.Type.COMMON, SPEC)
    }
}
