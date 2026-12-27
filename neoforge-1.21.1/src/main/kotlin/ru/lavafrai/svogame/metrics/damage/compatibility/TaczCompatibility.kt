package ru.lavafrai.svogame.metrics.damage.compatibility

import com.tacz.guns.api.event.common.EntityHurtByGunEvent
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent

class TaczCompatibility: DamageCompatibilityLayer() {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onGunDamage(event: EntityHurtByGunEvent.Pre) {
        if (event.isCanceled) return

        val entity = event.hurtEntity as? net.minecraft.server.level.ServerPlayer ?: return

        DamageContextRegistry.putContext(entity, WeaponDamageContext(
            weaponId = event.gunId.toString(),
            isHeadshot = event.isHeadShot,
            sourceType = "tacz:gun",
            isSingleUse = false,
            acceptedDamageTypes = listOf("tacz:gun", "tacz.bullet")
        ))
    }
}

