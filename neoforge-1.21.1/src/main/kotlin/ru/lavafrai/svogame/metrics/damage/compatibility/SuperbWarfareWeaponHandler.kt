package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.world.entity.Entity
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.neoforged.bus.api.EventPriority
import net.neoforged.bus.api.SubscribeEvent
import net.minecraft.core.registries.BuiltInRegistries

/**
 * Дополнительный обработчик для прямого урона от оружия SuperbWarfare
 */
class SuperbWarfareWeaponHandler : DamageCompatibilityLayer() {

    @SubscribeEvent(priority = EventPriority.HIGH)
    fun onWeaponDamage(event: LivingDamageEvent.Post) {
        if (event.entity !is net.minecraft.server.level.ServerPlayer || event.newDamage <= 0f) return

        val source = event.source
        val damageType = source.metricsType()
        val directEntity = source.directEntity
        val victim = event.entity

        // Проверяем, является ли это урон от оружия SuperbWarfare
        if (!damageType.startsWith("superbwarfare:")) return

        // Обрабатываем различные типы урона от оружия
        val context = when {
            // Урон от огнестрельного оружия
            damageType.contains("gunfire") -> {
                createGunfireContext(damageType, directEntity)
            }

            // Урон от лазерного оружия
            damageType.contains("laser") -> {
                createLaserContext(damageType, directEntity)
            }

            // Урон от ручного инструмента
            damageType.contains("repair_tool") -> {
                createToolContext(damageType, directEntity)
            }

            // Урон от огня/поджога
            damageType.contains("burn") -> {
                createBurnContext(damageType, directEntity)
            }

            // Урон от электричества
            damageType.contains("shock") -> {
                createShockContext(damageType, directEntity)
            }

            else -> null
        }

        context?.let { DamageContextRegistry.putContext(victim, it) }
    }

    private fun createGunfireContext(damageType: String, directEntity: Entity?): WeaponDamageContext {
        val weaponId = getWeaponIdFromEntity(directEntity) ?: "superbwarfare:firearm"
        val isHeadshot = damageType.contains("headshot")
        val isAbsolute = damageType.contains("absolute")

        return WeaponDamageContext(
            weaponId = weaponId,
            isHeadshot = isHeadshot,
            sourceType = if (isAbsolute) "superbwarfare:gunfire_absolute" else "superbwarfare:gunfire",
            isSingleUse = false,
            acceptedDamageTypes = listOf(
                "superbwarfare:gunfire",
                "superbwarfare:gunfire_headshot",
                "superbwarfare:gunfire_absolute",
                "superbwarfare:gunfire_headshot_absolute"
            )
        )
    }

    private fun createLaserContext(damageType: String, directEntity: Entity?): WeaponDamageContext {
        val weaponId = getWeaponIdFromEntity(directEntity) ?: "superbwarfare:laser_weapon"
        val isHeadshot = damageType.contains("headshot")
        val isStatic = damageType.contains("static")

        return WeaponDamageContext(
            weaponId = weaponId,
            isHeadshot = isHeadshot,
            sourceType = if (isStatic) "superbwarfare:laser_static" else "superbwarfare:laser",
            isSingleUse = false,
            acceptedDamageTypes = listOf(
                "superbwarfare:laser",
                "superbwarfare:laser_headshot",
                "superbwarfare:laser_static"
            )
        )
    }

    @Suppress("UNUSED_PARAMETER")
    private fun createToolContext(damageType: String, directEntity: Entity?): WeaponDamageContext {
        val weaponId = getWeaponIdFromEntity(directEntity) ?: "superbwarfare:repair_tool"

        return WeaponDamageContext(
            weaponId = weaponId,
            isHeadshot = false,
            sourceType = "superbwarfare:repair_tool",
            isSingleUse = false,
            acceptedDamageTypes = listOf("superbwarfare:repair_tool")
        )
    }

    @Suppress("UNUSED_PARAMETER")
    private fun createBurnContext(damageType: String, directEntity: Entity?): WeaponDamageContext {
        val weaponId = getWeaponIdFromEntity(directEntity) ?: "superbwarfare:incendiary"

        return WeaponDamageContext(
            weaponId = weaponId,
            isHeadshot = false,
            sourceType = "superbwarfare:burn",
            isSingleUse = false,
            acceptedDamageTypes = listOf("superbwarfare:burn")
        )
    }

    @Suppress("UNUSED_PARAMETER")
    private fun createShockContext(damageType: String, directEntity: Entity?): WeaponDamageContext {
        val weaponId = getWeaponIdFromEntity(directEntity) ?: "superbwarfare:electric"

        return WeaponDamageContext(
            weaponId = weaponId,
            isHeadshot = false,
            sourceType = "superbwarfare:shock",
            isSingleUse = false,
            acceptedDamageTypes = listOf("superbwarfare:shock")
        )
    }

    /**
     * Получает ID оружия из сущности, если возможно
     * Проверяет, выпущен ли снаряд техникой
     */
    private fun getWeaponIdFromEntity(entity: Entity?): String? {
        if (entity == null) return null

        try {
            // Сначала пытаемся получить владельца снаряда
            val getOwnerMethod = entity.javaClass.getMethod("getOwner")
            val owner = getOwnerMethod.invoke(entity) as? Entity

            if (owner != null) {
                // Проверяем, является ли владелец техникой
                if (isVehicleEntity(owner)) {
                    // Возвращаем ID техники
                    val vehicleId = BuiltInRegistries.ENTITY_TYPE.getKey(owner.type).toString()
                    return vehicleId
                } else if (owner.vehicle != null && isVehicleEntity(owner.vehicle!!)) {
                    // Владелец находится в технике - возвращаем ID техники
                    val vehicle = owner.vehicle!!
                    val vehicleId = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.type).toString()
                    return vehicleId
                }
            }

            // Если владелец не техника или его нет - возвращаем ID сущности
            val entityType = entity.type
            val registryName = BuiltInRegistries.ENTITY_TYPE.getKey(entityType)
            return registryName.toString()

        } catch (e: Exception) {
            // При ошибках рефлексии возвращаем обычный ID сущности
            val entityType = entity.type
            val registryName = BuiltInRegistries.ENTITY_TYPE.getKey(entityType)
            return registryName.toString()
        }
    }

    /**
     * Проверяет, является ли сущность техникой SuperbWarfare или его аддонов
     */
    private fun isVehicleEntity(entity: Entity): Boolean {
        return try {
            // Проверка через рефлексию на наследование от VehicleEntity
            val vehicleEntityClass = Class.forName("com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity")
            vehicleEntityClass.isInstance(entity)
        } catch (e: Exception) {
            false
        }
    }
}
