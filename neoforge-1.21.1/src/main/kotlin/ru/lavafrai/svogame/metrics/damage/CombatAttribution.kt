package ru.lavafrai.svogame.metrics.damage

import com.atsuishio.superbwarfare.entity.vehicle.DroneEntity
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.projectile.Projectile
import java.util.UUID

/** Implemented only on the optional Skyfront entities. The pilot can leave the camera before impact. */
interface PilotedDrone {
    fun metricsPilotId(): UUID?
}

internal object CombatAttribution {
    const val COMBAT_TICKS = 15 * 20

    fun player(source: DamageSource): ServerPlayer? =
        source.entity as? ServerPlayer ?: operator(source.directEntity) ?: operator(source.entity)

    fun operator(entity: Entity?, depth: Int = 0): ServerPlayer? {
        if (entity == null || depth >= 4) return null
        if (entity is ServerPlayer) return entity
        if (entity is PilotedDrone) {
            entity.metricsPilotId()?.let { id ->
                entity.server?.playerList?.getPlayer(id)?.let { return it }
            }
        }
        if (entity is Projectile) return operator(entity.owner, depth + 1)
        if (entity is DroneEntity) (entity.getController() as? ServerPlayer)?.let { return it }
        if (entity is VehicleEntity) {
            return entity.firstPassenger as? ServerPlayer ?: entity.lastDriver as? ServerPlayer
        }

        // Compatibility with payload entities which do not inherit Projectile.
        for (methodName in listOf("getController", "getOwner")) {
            val owner = try {
                entity.javaClass.getMethod(methodName).invoke(entity) as? Entity
            } catch (_: ReflectiveOperationException) {
                null
            } catch (_: SecurityException) {
                null
            }
            if (owner != null && owner !== entity) operator(owner, depth + 1)?.let { return it }
        }
        return operator(entity.vehicle, depth + 1)
    }

    fun droneId(source: DamageSource): String? {
        val drone = listOfNotNull(source.directEntity, source.entity).firstOrNull {
            it is PilotedDrone || it is DroneEntity
        } ?: return null
        return BuiltInRegistries.ENTITY_TYPE.getKey(drone.type).toString()
    }
}
