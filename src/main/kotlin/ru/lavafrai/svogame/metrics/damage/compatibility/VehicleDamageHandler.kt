package ru.lavafrai.svogame.metrics.damage.compatibility

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.registries.ForgeRegistries
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent

/**
 * Обработчик урона от техники SuperbWarfare к игрокам.
 *
 * Этот обработчик отвечает за:
 * 1. Регистрацию контекста урона, когда игрок получает урон ОТ техники
 * 2. Регистрацию контекста урона, когда игрок стреляет ИЗ техники
 *
 * Для урона ПО технике используется mixin (VehicleEntityMixin) и
 * публикуется отдельное событие SvoVehicleDamageEvent.
 */
class VehicleDamageHandler : DamageCompatibilityLayer() {
    private val logger = LogUtils.getLogger()

    // Кеш для оптимизации проверок
    private val vehicleEntityClass: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    /**
     * Обрабатывает урон ОТ техники к игрокам.
     * Регистрирует контекст для последующего использования в DamageListener.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    fun onLivingDamageFromVehicle(event: LivingDamageEvent) {
        if (event.isCanceled) return

        val source = event.source
        val directEntity = source.directEntity
        val attacker = source.entity
        val victim = event.entity

        // Проверяем различные сценарии урона от техники
        when {
            // Прямой урон от техники (наезд)
            directEntity != null && isVehicleEntity(directEntity) -> {
                handleVehicleStrikeDamage(directEntity, victim)
            }

            // Урон от игрока, сидящего в технике
            attacker is ServerPlayer && attacker.vehicle != null && isVehicleEntity(attacker.vehicle!!) -> {
                handleVehicleMountedDamage(attacker.vehicle!!, victim, event)
            }

            // Снаряд выпущен техникой (проверяем владельца снаряда)
            directEntity != null -> {
                val projectileOwner = getProjectileOwner(directEntity)
                if (projectileOwner != null && isVehicleEntity(projectileOwner)) {
                    handleVehicleProjectileDamage(projectileOwner, directEntity, victim, event)
                } else if (projectileOwner?.vehicle != null && isVehicleEntity(projectileOwner.vehicle!!)) {
                    handleVehicleMountedDamage(projectileOwner.vehicle!!, victim, event)
                }
            }
        }
    }

    /**
     * Обрабатывает урон от наезда техники.
     */
    private fun handleVehicleStrikeDamage(vehicle: Entity, victim: Entity) {
        val weaponId = getVehicleId(vehicle)
        val vehicleType = getVehicleType(vehicle)

        val context = WeaponDamageContext(
            weaponId = if (vehicleType != null) "$weaponId:$vehicleType" else weaponId,
            isHeadshot = false,
            sourceType = "superbwarfare:vehicle_strike",
            isSingleUse = false,
            acceptedDamageTypes = listOf("superbwarfare:vehicle_strike")
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Обрабатывает урон от игрока, использующего оружие техники.
     */
    private fun handleVehicleMountedDamage(vehicle: Entity, victim: Entity, event: LivingDamageEvent) {
        val vehicleId = getVehicleId(vehicle)
        val vehicleType = getVehicleType(vehicle)
        val damageType = event.source.msgId

        // Определяем тип оружия техники на основе типа урона
        val weaponSuffix = when {
            damageType.contains("gunfire") -> "main_gun"
            damageType.contains("laser") -> "laser_system"
            damageType.contains("projectile") || damageType.contains("explosion") -> "cannon"
            else -> "mounted_weapon"
        }

        val baseId = if (vehicleType != null) "$vehicleId:$vehicleType" else vehicleId

        val context = WeaponDamageContext(
            weaponId = "$baseId:$weaponSuffix",
            isHeadshot = damageType.contains("headshot"),
            sourceType = "superbwarfare:vehicle_weapon",
            isSingleUse = false,
            acceptedDamageTypes = listOf(
                "superbwarfare:gunfire",
                "superbwarfare:gunfire_headshot",
                "superbwarfare:gunfire_absolute",
                "superbwarfare:gunfire_headshot_absolute",
                "superbwarfare:laser",
                "superbwarfare:laser_headshot",
                "superbwarfare:projectile_hit",
                "superbwarfare:projectile_explosion",
                "superbwarfare:custom_explosion"
            )
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Обрабатывает урон от снаряда, выпущенного техникой напрямую.
     */
    private fun handleVehicleProjectileDamage(
        vehicle: Entity,
        projectile: Entity,
        victim: Entity,
        event: LivingDamageEvent
    ) {
        val vehicleId = getVehicleId(vehicle)
        val vehicleType = getVehicleType(vehicle)
        val projectileId = ForgeRegistries.ENTITY_TYPES.getKey(projectile.type)?.toString()
        val damageType = event.source.msgId

        val baseId = if (vehicleType != null) "$vehicleId:$vehicleType" else vehicleId

        val context = WeaponDamageContext(
            weaponId = if (projectileId != null) "$baseId:$projectileId" else baseId,
            isHeadshot = damageType.contains("headshot"),
            sourceType = "superbwarfare:vehicle_projectile",
            isSingleUse = true,
            acceptedDamageTypes = listOf(
                "superbwarfare:projectile_hit",
                "superbwarfare:projectile_explosion",
                "superbwarfare:custom_explosion",
                "superbwarfare:gunfire",
                "superbwarfare:gunfire_headshot"
            )
        )

        DamageContextRegistry.putContext(victim, context)
    }

    /**
     * Проверяет, является ли сущность техникой SuperbWarfare.
     */
    private fun isVehicleEntity(entity: Entity): Boolean {
        val vehicleClass = vehicleEntityClass ?: return false
        return try {
            vehicleClass.isInstance(entity)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Получает владельца снаряда через рефлексию.
     */
    private fun getProjectileOwner(projectile: Entity): Entity? {
        return try {
            val getOwnerMethod = projectile.javaClass.getMethod("getOwner")
            getOwnerMethod.invoke(projectile) as? Entity
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Получает тип техники через рефлексию.
     */
    private fun getVehicleType(vehicle: Entity): String? {
        return try {
            val vehicleClass = vehicleEntityClass ?: return null
            if (!vehicleClass.isInstance(vehicle)) return null

            // Вызываем computed() для получения DefaultVehicleData
            val computedMethod = vehicleClass.getDeclaredMethod("computed")
            val computedData = computedMethod.invoke(vehicle) ?: return null

            // Получаем поле type из DefaultVehicleData
            val typeField = computedData.javaClass.getField("type")
            val vehicleTypeInstance = typeField.get(computedData)
            vehicleTypeInstance?.toString()?.lowercase()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Получает ID техники из реестра.
     */
    private fun getVehicleId(vehicle: Entity): String {
        return ForgeRegistries.ENTITY_TYPES.getKey(vehicle.type)?.toString()
            ?: "superbwarfare:unknown_vehicle"
    }
}
