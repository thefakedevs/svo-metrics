package ru.lavafrai.svogame.metrics.damage.compatibility

import net.minecraft.world.entity.Entity
import net.minecraftforge.event.entity.living.LivingDamageEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.registries.ForgeRegistries

/**
 * Дополнительный обработчик для прямого урона от оружия SuperbWarfare
 */
class SuperbWarfareWeaponHandler : DamageCompatibilityLayer() {

    @SubscribeEvent(priority = EventPriority.HIGH)
    fun onWeaponDamage(event: LivingDamageEvent) {
        if (event.isCanceled) return

        val source = event.source
        val damageType = source.msgId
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
     */
    private fun getWeaponIdFromEntity(entity: Entity?): String? {
        if (entity == null) return null

        val entityType = entity.type
        val registryName = ForgeRegistries.ENTITY_TYPES.getKey(entityType)
        return registryName?.toString()
    }
}
