package ru.lavafrai.svogame.metrics.damage.compatibility

import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.minecraft.world.damagesource.DamageSource

// SBW 0.8.9 uses bare message IDs and reuses them for e.g. gunfire_absolute.
// The registered key retains both the namespace and the exact variant.
fun DamageSource.metricsType(): String {
    val id = typeHolder().unwrapKey().orElse(null)?.location()
    return if (id?.namespace == "superbwarfare") id.toString() else msgId
}

abstract class DamageCompatibilityLayer {
    open fun register() {
        NeoForge.EVENT_BUS.register(this)
    }

    open fun resolve(event: LivingDamageEvent.Post): WeaponDamageContext? = null
}
