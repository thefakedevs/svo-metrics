@file:Suppress("DEPRECATION", "removal")

package ru.lavafrai.svogame.metrics

import com.mojang.logging.LogUtils
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent
import net.minecraftforge.fml.loading.FMLEnvironment
import ru.lavafrai.svogame.metrics.config.MetricsConfig
import ru.lavafrai.svogame.metrics.damage.DamageListener
import thedarkcolour.kotlinforforge.forge.MOD_BUS

@Mod(Metrics.MODID)
class Metrics {
    companion object {
        const val MODID = "metrics"
        private val LOGGER = LogUtils.getLogger()
    }

    init {
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            MOD_BUS.addListener(this::commonSetup)
            MetricsConfig.register()
        } else {
            LOGGER.info("Metrics mod is disabled on client side.")
        }
    }

    private fun commonSetup(event: FMLCommonSetupEvent) {
        LOGGER.info("Metrics mod started. API URL: ${MetricsConfig.API_URL.get()}")
        MinecraftForge.EVENT_BUS.register(DamageListener())
    }
}
