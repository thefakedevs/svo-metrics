package ru.lavafrai.svogame.metrics

import net.minecraftforge.common.ForgeConfigSpec
import net.minecraftforge.fml.ModLoadingContext
import net.minecraftforge.fml.config.ModConfig

object Config {
    private val BUILDER = ForgeConfigSpec.Builder()

    val API_URL: ForgeConfigSpec.ConfigValue<String> = BUILDER
        .comment("URL for the metrics API")
        .define("apiUrl", "https://example.com/api")

    val API_SECRET: ForgeConfigSpec.ConfigValue<String> = BUILDER
        .comment("Secret key for the metrics API")
        .define("apiSecret", "secret")

    val SPEC: ForgeConfigSpec = BUILDER.build()

    fun register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC)
    }
}

