package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.living.LivingDamageEvent

abstract class DamageCompatibilityLayer {
    open fun register() {
        MinecraftForge.EVENT_BUS.register(this)
    }

    open fun resolve(event: LivingDamageEvent): WeaponDamageContext? = null
}
