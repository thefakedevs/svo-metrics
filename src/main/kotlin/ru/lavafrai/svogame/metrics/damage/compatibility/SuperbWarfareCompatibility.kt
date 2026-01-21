package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.registries.ForgeRegistries

class SuperbWarfareCompatibility : DamageCompatibilityLayer() {
    override fun resolve(event: LivingDamageEvent): WeaponDamageContext? {
        val source = event.source
        val directEntity = source.directEntity ?: return null

        if (directEntity.javaClass.simpleName == "HandGrenadeEntity") {
             val weaponId = ForgeRegistries.ENTITY_TYPES.getKey(directEntity.type)?.toString() ?: "superbwarfare:grenade"

             return WeaponDamageContext(
                weaponId = weaponId,
                isHeadshot = false,
                sourceType = "superbwarfare:grenade",
                isSingleUse = true
            )
        }
        return null
    }
}
