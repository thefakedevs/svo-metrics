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

    override fun resolve(event: LivingDamageEvent): WeaponDamageContext? {
        val source = event.source
        val directEntity = source.directEntity
        val damageType = source.msgId

        // Обработка урона от снарядов и взрывчаток
        if (directEntity != null) {
            val entitySimpleName = directEntity.javaClass.simpleName
            val weaponId = ForgeRegistries.ENTITY_TYPES.getKey(directEntity.type)?.toString()

            return when {
                // Ручная граната
                entitySimpleName == "HandGrenadeEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:hand_grenade",
                        isHeadshot = false,
                        sourceType = "superbwarfare:grenade",
                        isSingleUse = true
                    )
                }

                // Снаряды различных калибров
                entitySimpleName == "CannonShellEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:cannon_shell",
                        isHeadshot = false,
                        sourceType = "superbwarfare:artillery",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "SmallCannonShellEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:small_cannon_shell",
                        isHeadshot = false,
                        sourceType = "superbwarfare:small_artillery",
                        isSingleUse = true
                    )
                }

                // Ракеты и ракетные снаряды
                entitySimpleName == "SmallRocketEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:small_rocket",
                        isHeadshot = false,
                        sourceType = "superbwarfare:rocket",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "Ru9m336MissileEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:ru9m336_missile",
                        isHeadshot = false,
                        sourceType = "superbwarfare:missile",
                        isSingleUse = true
                    )
                }

                entitySimpleName == "Agm65Entity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:agm65",
                        isHeadshot = false,
                        sourceType = "superbwarfare:guided_missile",
                        isSingleUse = true
                    )
                }

                // Мины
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

                // Лазерные сущности
                entitySimpleName.contains("Laser") -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:laser",
                        isHeadshot = damageType.contains("headshot"),
                        sourceType = "superbwarfare:laser",
                        isSingleUse = false,
                        acceptedDamageTypes = listOf("superbwarfare:laser", "superbwarfare:laser_headshot", "superbwarfare:laser_static")
                    )
                }

                // Дымовые гранаты и декой
                entitySimpleName == "SmokeDecoyEntity" -> {
                    WeaponDamageContext(
                        weaponId = weaponId ?: "superbwarfare:smoke_decoy",
                        isHeadshot = false,
                        sourceType = "superbwarfare:smoke",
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
                    val vehicleTypeInfo = getVehicleTypeFromEntity(directEntity)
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
     * Проверяет, является ли сущность транспортным средством SuperbWarfare динамически
     */
    private fun isVehicleEntity(entity: net.minecraft.world.entity.Entity): Boolean {
        val vehicleClass = vehicleEntityClass ?: return false

        return try {
            vehicleClass.isInstance(entity)
        } catch (e: Exception) {
            // Fallback: проверяем по пакету
            val packageName = entity.javaClass.packageName
            packageName.contains("superbwarfare") && packageName.contains("vehicle")
        }
    }

    /**
     * Получает информацию о типе техники динамически
     */
    private fun getVehicleTypeFromEntity(entity: net.minecraft.world.entity.Entity): String? {
        return try {
            val vehicleClass = vehicleEntityClass ?: return null
            if (!vehicleClass.isInstance(entity)) return null

            val getVehicleTypeMethod = vehicleClass.getDeclaredMethod("getVehicleType")
            val vehicleTypeInstance = getVehicleTypeMethod.invoke(entity)

            vehicleTypeInstance?.toString()?.lowercase()
        } catch (e: Exception) {
            null
        }
    }
}
