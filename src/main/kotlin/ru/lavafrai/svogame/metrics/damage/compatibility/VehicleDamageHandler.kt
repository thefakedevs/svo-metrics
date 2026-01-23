package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.registries.ForgeRegistries

/**
 * Обработчик урона от/по технике SuperbWarfare
 * Использует динамическое определение техники через рефлексию
 */
class VehicleDamageHandler : DamageCompatibilityLayer() {

    // Кеш для оптимизации проверок
    private val vehicleEntityClass: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    private val vehicleTypeEnum: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    fun onVehicleDamage(event: LivingDamageEvent) {
        if (event.isCanceled) return

        val source = event.source
        val directEntity = source.directEntity
        val attacker = source.entity
        val victim = event.entity

        // Урон ОТ техники
        when {
            // Прямой урон от техники (наезд)
            directEntity != null && isVehicleEntity(directEntity) -> {
                handleVehicleStrikeDamage(directEntity, victim)
            }

            // Урон от игрока, сидящего в технике
            attacker is ServerPlayer && attacker.vehicle != null && isVehicleEntity(attacker.vehicle!!) -> {
                handleVehicleMountedDamage(attacker.vehicle!!, victim, event)
            }

            // Урон ПО технике (когда жертва - игрок в технике)
            victim is ServerPlayer && victim.vehicle != null && isVehicleEntity(victim.vehicle!!) -> {
                handleDamageToVehicleOccupant(victim.vehicle!!, victim, event)
            }
        }
    }

    /**
     * Обрабатывает урон от наезда техники
     */
    private fun handleVehicleStrikeDamage(vehicle: Entity, victim: Entity) {
        val weaponId = getVehicleId(vehicle)

        val context = createVehicleContext(
            vehicle = vehicle,
            weaponId = weaponId,
            sourceType = "superbwarfare:vehicle_strike",
            isSingleUse = false,
            acceptedDamageTypes = listOf("superbwarfare:vehicle_strike")
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Обрабатывает урон от игрока, использующего оружие техники
     */
    private fun handleVehicleMountedDamage(vehicle: Entity, victim: Entity, event: LivingDamageEvent) {
        val weaponId = getVehicleId(vehicle)
        val damageType = event.source.msgId

        // Определяем тип оружия техники
        val weaponType = when {
            damageType.contains("gunfire") -> "main_gun"
            damageType.contains("laser") -> "laser_system"
            damageType.contains("projectile") -> "cannon"
            else -> "mounted_weapon"
        }

        val context = createVehicleContext(
            vehicle = vehicle,
            weaponId = "$weaponId:$weaponType",
            sourceType = "superbwarfare:vehicle_weapon",
            isHeadshot = damageType.contains("headshot"),
            isSingleUse = false,
            acceptedDamageTypes = listOf(
                "superbwarfare:gunfire",
                "superbwarfare:gunfire_headshot",
                "superbwarfare:laser",
                "superbwarfare:laser_headshot",
                "superbwarfare:projectile_hit"
            )
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Обрабатывает урон по игроку в технике
     */
    private fun handleDamageToVehicleOccupant(vehicle: Entity, victim: ServerPlayer, event: LivingDamageEvent) {
        // Регистрируем контекст для отслеживания урона по технике
        val vehicleId = getVehicleId(vehicle)
        val damageType = event.source.msgId

        val context = createVehicleContext(
            vehicle = vehicle,
            weaponId = "vehicle_damage:$vehicleId",
            sourceType = "superbwarfare:damage_to_vehicle",
            isSingleUse = true,
            acceptedDamageTypes = listOf(damageType)
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Проверяет, является ли сущность транспортным средством SuperbWarfare
     * Использует рефлексию для динамической проверки
     */
    private fun isVehicleEntity(entity: Entity): Boolean {
        val vehicleClass = vehicleEntityClass ?: return false

        return try {
            vehicleClass.isInstance(entity)
        } catch (e: Exception) {
            // Fallback: проверяем по пакету и имени класса
            val packageName = entity.javaClass.packageName
            val simpleName = entity.javaClass.simpleName

            packageName.contains("superbwarfare") &&
            packageName.contains("vehicle") &&
            simpleName.endsWith("Entity")
        }
    }

    /**
     * Получает тип техники из мода SuperbWarfare динамически
     */
    private fun getVehicleTypeFromMod(vehicle: Entity): String? {
        return try {
            val vehicleClass = vehicleEntityClass ?: return null
            if (!vehicleClass.isInstance(vehicle)) return null

            val getVehicleTypeMethod = vehicleClass.getDeclaredMethod("getVehicleType")
            val vehicleTypeInstance = getVehicleTypeMethod.invoke(vehicle)

            // Получаем строковое представление enum
            vehicleTypeInstance?.toString()?.lowercase()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Получает расширенную информацию о технике из мода
     */
    private fun getVehicleExtendedInfo(vehicle: Entity): Map<String, Any?> {
        val info = mutableMapOf<String, Any?>()

        try {
            val vehicleClass = vehicleEntityClass ?: return info
            if (!vehicleClass.isInstance(vehicle)) return info

            // Пытаемся получить различные свойства техники через рефлексию
            val methods = vehicleClass.declaredMethods

            for (method in methods) {
                when (method.name) {
                    "getVehicleType" -> {
                        try {
                            val type = method.invoke(vehicle)
                            info["type"] = type?.toString()?.lowercase()
                        } catch (e: Exception) { /* ignore */ }
                    }
                    "getMaxHealth" -> {
                        try {
                            info["maxHealth"] = method.invoke(vehicle)
                        } catch (e: Exception) { /* ignore */ }
                    }
                    "data" -> {
                        try {
                            val data = method.invoke(vehicle)
                            info["data"] = data
                        } catch (e: Exception) { /* ignore */ }
                    }
                }
            }

        } catch (e: Exception) {
            // Игнорируем ошибки рефлексии
        }

        return info
    }

    /**
     * Получает идентификатор техники с дополнительной информацией
     */
    private fun getVehicleId(vehicle: Entity): String {
        val entityType = vehicle.type
        val registryName = ForgeRegistries.ENTITY_TYPES.getKey(entityType)
        val baseId = registryName?.toString() ?: "superbwarfare:unknown_vehicle"

        // Пытаемся получить тип техники из мода
        val vehicleType = getVehicleTypeFromMod(vehicle)

        return if (vehicleType != null) {
            "$baseId:$vehicleType"
        } else {
            baseId
        }
    }

    /**
     * Создает контекст с расширенной информацией о технике
     */
    private fun createVehicleContext(
        vehicle: Entity,
        weaponId: String,
        sourceType: String,
        isHeadshot: Boolean = false,
        isSingleUse: Boolean = false,
        acceptedDamageTypes: List<String> = emptyList()
    ): WeaponDamageContext {

        val extendedInfo = getVehicleExtendedInfo(vehicle)
        val vehicleType = extendedInfo["type"] as? String ?: "unknown"

        // Формируем расширенный ID с типом техники
        val finalWeaponId = if (weaponId.contains(":") && !weaponId.endsWith(vehicleType)) {
            "$weaponId:$vehicleType"
        } else if (!weaponId.contains(vehicleType)) {
            "$weaponId:$vehicleType"
        } else {
            weaponId
        }

        return WeaponDamageContext(
            weaponId = finalWeaponId,
            isHeadshot = isHeadshot,
            sourceType = sourceType,
            isSingleUse = isSingleUse,
            acceptedDamageTypes = acceptedDamageTypes
        )
    }
}
