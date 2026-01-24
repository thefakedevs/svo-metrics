package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.registries.ForgeRegistries

class SuperbWarfareCompatibility : DamageCompatibilityLayer() {

    // Кеш для проверки техники
    private val vehicleEntityClass: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    // Кеш для проверки снарядов
    private val fastThrowableProjectileClass: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    private val missileProjectileClass: Class<*>? by lazy {
        try {
            Class.forName("com.atsuishio.superbwarfare.entity.projectile.MissileProjectile")
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    override fun resolve(event: LivingDamageEvent): WeaponDamageContext? {
        val source = event.source
        val directEntity = source.directEntity
        val damageType = source.msgId

        // Обработка урона от снарядов и взрывчаток
        if (directEntity != null) {
            val entitySimpleName = directEntity.javaClass.simpleName
            val weaponId = ForgeRegistries.ENTITY_TYPES.getKey(directEntity.type)?.toString()

            // Проверяем, выпущен ли снаряд техникой
            val actualWeaponId = getActualWeaponId(directEntity, weaponId)

            return when {
                // Проверяем по базовым классам вместо хардкода
                isFastThrowableProjectile(directEntity) -> {
                    createProjectileContext(entitySimpleName, actualWeaponId, weaponId, damageType)
                }

                isMissileProjectile(directEntity) -> {
                    createMissileContext(entitySimpleName, actualWeaponId, weaponId, damageType)
                }

                // Мины (у них нет базового класса снарядов)
                entitySimpleName == "Tm62Entity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:tm62_mine",
                        isHeadshot = false,
                        sourceType = "superbwarfare:mine",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "Ptkm1rEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:ptkm1r_mine",
                        isHeadshot = false,
                        sourceType = "superbwarfare:anti_tank_mine",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "ClaymoreEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:claymore_mine",
                        isHeadshot = false,
                        sourceType = "superbwarfare:directional_mine",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "C4Entity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:c4_explosive",
                        isHeadshot = false,
                        sourceType = "superbwarfare:remote_explosive",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "Blu43Entity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:blu43_mine",
                        isHeadshot = false,
                        sourceType = "superbwarfare:cluster_mine",
                        isSingleUse = true
                    )
                }

                // Дроны
                entitySimpleName == "DroneEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:drone",
                        isHeadshot = false,
                        sourceType = "superbwarfare:drone_hit",
                        isSingleUse = false
                    )
                }

                // Техника - динамическая проверка
                isVehicleEntity(directEntity) -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:vehicle",
                        isHeadshot = false,
                        sourceType = if (damageType.contains("vehicle_strike")) "superbwarfare:vehicle_strike" else "superbwarfare:vehicle_damage",
                        isSingleUse = false
                    )
                }

                else -> null
            }
        }

        // Обработка урона по типам урона (когда нет прямой сущности)
        return when {
            // Урон от оружия SuperbWarfare
            damageType.contains("superbwarfare:gunfire") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:firearm",
                    isHeadshot = damageType.contains("headshot"),
                    sourceType = damageType,
                    isSingleUse = false,
                    acceptedDamageTypes = listOf("superbwarfare:gunfire", "superbwarfare:gunfire_headshot", "superbwarfare:gunfire_absolute", "superbwarfare:gunfire_headshot_absolute")
                )
            }

            // Взрывы
            damageType.contains("superbwarfare:custom_explosion") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:explosion",
                    isHeadshot = false,
                    sourceType = "superbwarfare:custom_explosion",
                    isSingleUse = true
                )
            }

            damageType.contains("superbwarfare:projectile_explosion") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:projectile",
                    isHeadshot = false,
                    sourceType = "superbwarfare:projectile_explosion",
                    isSingleUse = true
                )
            }

            // Урон от техники
            damageType.contains("superbwarfare:vehicle_strike") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:vehicle",
                    isHeadshot = false,
                    sourceType = "superbwarfare:vehicle_strike",
                    isSingleUse = false
                )
            }

            damageType.contains("superbwarfare:vehicle_explosion") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:vehicle",
                    isHeadshot = false,
                    sourceType = "superbwarfare:vehicle_explosion",
                    isSingleUse = true
                )
            }

            damageType.contains("superbwarfare:air_crash") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:aircraft",
                    isHeadshot = false,
                    sourceType = "superbwarfare:air_crash",
                    isSingleUse = true
                )
            }

            // Лазеры
            damageType.contains("superbwarfare:laser") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:laser_weapon",
                    isHeadshot = damageType.contains("headshot"),
                    sourceType = damageType,
                    isSingleUse = false,
                    acceptedDamageTypes = listOf("superbwarfare:laser", "superbwarfare:laser_headshot", "superbwarfare:laser_static")
                )
            }

            // Мины
            damageType.contains("superbwarfare:mine") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:explosive_mine",
                    isHeadshot = false,
                    sourceType = "superbwarfare:mine",
                    isSingleUse = true
                )
            }

            damageType.contains("superbwarfare:lunge_mine") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:lunge_mine",
                    isHeadshot = false,
                    sourceType = "superbwarfare:lunge_mine",
                    isSingleUse = true
                )
            }

            // Другие типы урона
            damageType.contains("superbwarfare:burn") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:incendiary",
                    isHeadshot = false,
                    sourceType = "superbwarfare:burn",
                    isSingleUse = false
                )
            }

            damageType.contains("superbwarfare:shock") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:electric",
                    isHeadshot = false,
                    sourceType = "superbwarfare:shock",
                    isSingleUse = false
                )
            }

            damageType.contains("superbwarfare:grapeshot_hit") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:grapeshot",
                    isHeadshot = false,
                    sourceType = "superbwarfare:grapeshot_hit",
                    isSingleUse = true
                )
            }

            damageType.contains("superbwarfare:projectile_hit") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:projectile_weapon",
                    isHeadshot = false,
                    sourceType = "superbwarfare:projectile_hit",
                    isSingleUse = true
                )
            }

            damageType.contains("superbwarfare:beast") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:creature",
                    isHeadshot = false,
                    sourceType = "superbwarfare:beast",
                    isSingleUse = false
                )
            }

            damageType.contains("superbwarfare:repair_tool") -> {
                WeaponDamageContext(
                    weaponId = "superbwarfare:repair_tool",
                    isHeadshot = false,
                    sourceType = "superbwarfare:repair_tool",
                    isSingleUse = false
                )
            }

            else -> null
        }
    }

    /**
     * Проверяет, является ли сущность транспортным средством SuperbWarfare или его аддонов
     */
    private fun isVehicleEntity(entity: net.minecraft.world.entity.Entity): Boolean {
        val vehicleClass = vehicleEntityClass ?: return false

        return try {
            // Простая проверка через instanceof - если наследует от VehicleEntity, то это техника
            vehicleClass.isInstance(entity)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Проверяет, является ли сущность снарядом FastThrowableProjectile
     */
    private fun isFastThrowableProjectile(entity: net.minecraft.world.entity.Entity): Boolean {
        val projectileClass = fastThrowableProjectileClass ?: return false

        return try {
            projectileClass.isInstance(entity)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Проверяет, является ли сущность ракетой MissileProjectile
     */
    private fun isMissileProjectile(entity: net.minecraft.world.entity.Entity): Boolean {
        val missileClass = missileProjectileClass ?: return false

        return try {
            missileClass.isInstance(entity)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Создает контекст для снарядов FastThrowableProjectile
     */
    private fun createProjectileContext(simpleName: String, actualWeaponId: String?, fallbackId: String?, damageType: String): WeaponDamageContext {
        return when {
            // Артиллерийские снаряды
            simpleName.contains("Shell", ignoreCase = true) -> {
                val sourceType = if (simpleName.contains("Small")) "superbwarfare:small_artillery" else "superbwarfare:artillery"
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:artillery_shell",
                    isHeadshot = false,
                    sourceType = sourceType,
                    isSingleUse = true
                )
            }

            // Гранаты
            simpleName.contains("Grenade", ignoreCase = true) -> {
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:grenade",
                    isHeadshot = false,
                    sourceType = "superbwarfare:grenade",
                    isSingleUse = true
                )
            }

            // Ракеты
            simpleName.contains("Rocket", ignoreCase = true) -> {
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:rocket",
                    isHeadshot = false,
                    sourceType = "superbwarfare:rocket",
                    isSingleUse = true
                )
            }

            // Лазеры
            simpleName.contains("Laser", ignoreCase = true) -> {
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:laser",
                    isHeadshot = damageType.contains("headshot"),
                    sourceType = "superbwarfare:laser",
                    isSingleUse = false,
                    acceptedDamageTypes = listOf("superbwarfare:laser", "superbwarfare:laser_headshot", "superbwarfare:laser_static")
                )
            }

            // Дым/декой
            simpleName.contains("Smoke") || simpleName.contains("Decoy") -> {
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:smoke",
                    isHeadshot = false,
                    sourceType = "superbwarfare:smoke",
                    isSingleUse = true
                )
            }

            // Общий снаряд
            else -> {
                WeaponDamageContext(
                    weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:projectile",
                    isHeadshot = damageType.contains("headshot"),
                    sourceType = "superbwarfare:projectile_hit",
                    isSingleUse = true
                )
            }
        }
    }

    /**
     * Создает контекст для ракет MissileProjectile
     */
    @Suppress("UNUSED_PARAMETER")
    private fun createMissileContext(simpleName: String, actualWeaponId: String?, fallbackId: String?, damageType: String): WeaponDamageContext {
        val sourceType = when {
            simpleName.contains("Guided") || simpleName.contains("Wire") -> "superbwarfare:guided_missile"
            else -> "superbwarfare:missile"
        }

        return WeaponDamageContext(
            weaponId = actualWeaponId ?: fallbackId ?: "superbwarfare:missile",
            isHeadshot = false,
            sourceType = sourceType,
            isSingleUse = true
        )
    }

    /**
     * Получает информацию о типе техники динамически
     */
    private fun getVehicleTypeFromEntity(entity: net.minecraft.world.entity.Entity): String? {
        return try {
            val vehicleClass = vehicleEntityClass ?: return null
            if (!vehicleClass.isInstance(entity)) return null

            // Вызываем computed() для получения DefaultVehicleData
            val computedMethod = vehicleClass.getDeclaredMethod("computed")
            val computedData = computedMethod.invoke(entity) ?: return null

            // Получаем поле type из DefaultVehicleData
            val typeField = computedData.javaClass.getField("type")
            val vehicleTypeInstance = typeField.get(computedData)

            vehicleTypeInstance?.toString()?.lowercase()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Определяет реальный ID оружия - если снаряд выпущен техникой, возвращает ID техники,
     * иначе возвращает ID снаряда
     */
    private fun getActualWeaponId(projectileEntity: net.minecraft.world.entity.Entity, fallbackWeaponId: String?): String? {
        try {
            // Пытаемся получить владельца снаряда через рефлексию
            val getOwnerMethod = projectileEntity.javaClass.getDeclaredMethod("getOwner")
            val owner = getOwnerMethod.invoke(projectileEntity) as? net.minecraft.world.entity.Entity

            if (owner != null) {
                // Проверяем, является ли владелец техникой
                if (isVehicleEntity(owner)) {
                    // Возвращаем ID техники
                    val vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(owner.type)?.toString()
                    val vehicleType = getVehicleTypeFromEntity(owner)

                    return if (vehicleType != null) {
                        "$vehicleId:$vehicleType"
                    } else {
                        vehicleId
                    }
                } else if (owner.vehicle != null && isVehicleEntity(owner.vehicle!!)) {
                    // Владелец находится в технике - возвращаем ID техники
                    val vehicle = owner.vehicle!!
                    val vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.type)?.toString()
                    val vehicleType = getVehicleTypeFromEntity(vehicle)

                    return if (vehicleType != null) {
                        "$vehicleId:$vehicleType"
                    } else {
                        vehicleId
                    }
                }
            }

            // Если владелец не техника или его нет - возвращаем ID снаряда
            return fallbackWeaponId

        } catch (@Suppress("UNUSED_VARIABLE") e: Exception) {
            // При ошибках рефлексии возвращаем fallback
            return fallbackWeaponId
        }
    }
}
