package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.world.entity.Entity
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent
import net.minecraft.core.registries.BuiltInRegistries

/**
 * Универсальный обработчик для динамического обнаружения всех сущностей SuperbWarfare
 * Автоматически классифицирует неизвестные сущности из мода
 */
class SuperbWarfareUniversalHandler : DamageCompatibilityLayer() {

    // Run after the specific SBW handlers so generic projectiles cannot hide mines or missiles.
    override fun resolve(event: LivingDamageEvent.Post): WeaponDamageContext? {
        val source = event.source
        val directEntity = source.directEntity ?: return null
        if (!isSuperbWarfareEntity(directEntity)) return null
        return createUniversalContext(directEntity, source.metricsType())
    }

    /**
     * Проверяет, принадлежит ли сущность моду SuperbWarfare или его аддонам
     */
    private fun isSuperbWarfareEntity(entity: Entity): Boolean {
        val packageName = entity.javaClass.packageName

        // Проверка 1: Оригинальный SuperbWarfare
        if (packageName.contains("superbwarfare") && packageName.contains("entity")) {
            return true
        }

        // Проверка 2: Аддоны, которые наследуют от SuperbWarfare классов
        return try {
            val entityClass = entity.javaClass

            // Проверяем, наследует ли от классов SuperbWarfare
            var currentClass: Class<*>? = entityClass
            while (currentClass != null) {
                val className = currentClass.name
                if (className.contains("superbwarfare", ignoreCase = true)) {
                    return true
                }

                // Проверяем интерфейсы
                for (interfaceClass in currentClass.interfaces) {
                    if (interfaceClass.packageName.contains("superbwarfare")) {
                        return true
                    }
                }

                currentClass = currentClass.superclass
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Создает универсальный контекст для неизвестной сущности SuperbWarfare
     */
    private fun createUniversalContext(entity: Entity, damageType: String): WeaponDamageContext? {
        val entityType = entity.type
        val baseRegistryName = BuiltInRegistries.ENTITY_TYPE.getKey(entityType).toString()

        val simpleName = entity.javaClass.simpleName
        val packageName = entity.javaClass.packageName

        // Определяем реальный источник урона (техника или снаряд)
        val actualWeaponId = getActualWeaponId(entity, baseRegistryName)

        // Определяем категорию сущности по пакету и имени класса
        val category = when {
            packageName.contains("projectile") -> "projectile"
            packageName.contains("vehicle") -> "vehicle"
            packageName.contains("drone") -> "drone"
            // Мины и взрывчатки определяются по именам классов, т.к. находятся в корневом пакете entity
            simpleName in setOf("Tm62Entity", "Ptkm1rEntity", "ClaymoreEntity", "C4Entity", "Blu43Entity") ||
            simpleName.contains("Mine") ||
            simpleName.startsWith("Tm") ||
            simpleName.startsWith("Ptkm") ||
            simpleName.contains("mine", ignoreCase = true) -> "explosive"
            packageName.contains("laser") || simpleName.contains("Laser") -> "laser"
            else -> "unknown"
        }

        // Определяем тип источника урона
        val sourceType = when (category) {
            "projectile" -> when {
                simpleName.contains("Rocket") || simpleName.contains("Missile") -> "superbwarfare:missile"
                simpleName.contains("Shell") || simpleName.contains("Cannon") -> "superbwarfare:artillery"
                simpleName.contains("Grenade") -> "superbwarfare:grenade"
                simpleName.contains("Laser") -> "superbwarfare:laser"
                else -> "superbwarfare:projectile"
            }
            "vehicle" -> "superbwarfare:vehicle_weapon"
            "drone" -> "superbwarfare:drone_hit"
            "explosive" -> when (simpleName) {
                "Tm62Entity" -> "superbwarfare:mine"
                "Ptkm1rEntity" -> "superbwarfare:anti_tank_mine"
                "ClaymoreEntity" -> "superbwarfare:directional_mine"
                "C4Entity" -> "superbwarfare:remote_explosive"
                "Blu43Entity" -> "superbwarfare:cluster_mine"
                else -> "superbwarfare:mine"
            }
            "laser" -> "superbwarfare:laser"
            else -> "superbwarfare:unknown"
        }

        // Определяем, является ли урон одноразовым
        val isSingleUse = when (category) {
            "projectile" -> !simpleName.contains("Laser")
            "explosive" -> true
            "laser" -> false
            "vehicle" -> false
            "drone" -> false
            else -> true
        }

        // Проверяем хедшот
        val isHeadshot = damageType.contains("headshot")

        return WeaponDamageContext(
            weaponId = actualWeaponId,
            isHeadshot = isHeadshot,
            sourceType = sourceType,
            isSingleUse = isSingleUse,
            acceptedDamageTypes = getAcceptedDamageTypes(category, damageType)
        )
    }

    /**
     * Получает список принимаемых типов урона для категории
     */
    private fun getAcceptedDamageTypes(category: String, currentDamageType: String): List<String> {
        return when (category) {
            "laser" -> listOf(
                "superbwarfare:laser",
                "superbwarfare:laser_headshot",
                "superbwarfare:laser_static"
            )
            "projectile" -> if (currentDamageType.contains("gunfire")) {
                listOf(
                    "superbwarfare:gunfire",
                    "superbwarfare:gunfire_headshot",
                    "superbwarfare:gunfire_absolute",
                    "superbwarfare:gunfire_headshot_absolute"
                )
            } else {
                listOf(currentDamageType)
            }
            "vehicle" -> listOf(
                "superbwarfare:gunfire",
                "superbwarfare:gunfire_headshot",
                "superbwarfare:laser",
                "superbwarfare:laser_headshot",
                "superbwarfare:projectile_hit",
                "superbwarfare:vehicle_strike"
            )
            else -> listOf(currentDamageType)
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

    /**
     * Определяет реальный ID оружия - если снаряд выпущен техникой, возвращает ID техники,
     * иначе возвращает ID снаряда
     */
    private fun getActualWeaponId(projectileEntity: Entity, fallbackWeaponId: String): String {
        try {
            // Пытаемся получить владельца снаряда через рефлексию
            val getOwnerMethod = projectileEntity.javaClass.getMethod("getOwner")
            val owner = getOwnerMethod.invoke(projectileEntity) as? Entity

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

            // Если владелец не техника или его нет - возвращаем ID снаряда
            return fallbackWeaponId

        } catch (e: Exception) {
            // При ошибках рефлексии возвращаем fallback
            return fallbackWeaponId
        }
    }
}
