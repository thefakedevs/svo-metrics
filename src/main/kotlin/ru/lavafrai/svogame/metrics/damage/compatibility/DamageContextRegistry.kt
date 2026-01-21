package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.world.entity.Entity
import java.util.WeakHashMap

data class WeaponDamageContext(
    val weaponId: String,
    val isHeadshot: Boolean,
    val sourceType: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSingleUse: Boolean = true
)

data class FatalWeaponContext(
    val type: String,
    val weaponId: String,
    val timestamp: Long = System.currentTimeMillis()
)

object DamageContextRegistry {
    private val contexts = WeakHashMap<Entity, WeaponDamageContext>()
    private val fatalWeapons = WeakHashMap<Entity, FatalWeaponContext>()

    fun putContext(entity: Entity, context: WeaponDamageContext) {
        contexts[entity] = context
    }

    fun getContext(entity: Entity): WeaponDamageContext? {
        return contexts[entity]
    }

    fun removeContext(entity: Entity): WeaponDamageContext? {
        return contexts.remove(entity)
    }

    fun setFatalWeapon(entity: Entity, type: String, weaponId: String) {
        fatalWeapons[entity] = FatalWeaponContext(type, weaponId)
    }

    fun removeFatalWeapon(entity: Entity): FatalWeaponContext? {
        return fatalWeapons.remove(entity)
    }
}
