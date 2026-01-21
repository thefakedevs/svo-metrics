package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.world.entity.Entity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class WeaponDamageContext(
    val weaponId: String,
    val isHeadshot: Boolean,
    val sourceType: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isSingleUse: Boolean = true,
    val acceptedDamageTypes: List<String>? = null
)

data class FatalWeaponContext(
    val type: String,
    val weaponId: String,
    val timestamp: Long = System.currentTimeMillis()
)

object DamageContextRegistry {
    private val contexts = ConcurrentHashMap<UUID, WeaponDamageContext>()
    private val fatalWeapons = ConcurrentHashMap<UUID, FatalWeaponContext>()

    fun putContext(entity: Entity, context: WeaponDamageContext) {
        contexts[entity.uuid] = context
    }

    fun getContext(entity: Entity): WeaponDamageContext? {
        val context = contexts[entity.uuid] ?: return null
        if (System.currentTimeMillis() - context.timestamp > 1000) {
            contexts.remove(entity.uuid)
            return null
        }
        return context
    }

    fun removeContext(entity: Entity): WeaponDamageContext? {
        return contexts.remove(entity.uuid)
    }

    fun setFatalWeapon(entity: Entity, type: String, weaponId: String) {
        fatalWeapons[entity.uuid] = FatalWeaponContext(type, weaponId)
    }

    fun removeFatalWeapon(entity: Entity): FatalWeaponContext? {
        val context = fatalWeapons.remove(entity.uuid) ?: return null
        if (System.currentTimeMillis() - context.timestamp > 1000) {
            return null
        }
        return context
    }
}
