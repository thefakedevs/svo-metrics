package ru.lavafrai.svogame.metrics.damage

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.neoforged.neoforge.common.NeoForge
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent
import ru.lavafrai.svogame.metrics.damage.compatibility.metricsType
import ru.lavafrai.svogame.metrics.game.MatchTeams
import java.util.UUID
import java.util.WeakHashMap

/** One damage pipeline for SBW vehicles and Skyfront drones. A wreck is not another target. */
object VehicleDamage {
    private data class Hit(val attacker: UUID, val tick: Long, val health: Float, val type: String, val weapon: String?)
    private val lastHits = WeakHashMap<VehicleEntity, Hit>()

    fun clear() = lastHits.clear()

    @JvmStatic
    fun superb(vehicle: VehicleEntity, before: Float, attacker: Entity?, send: Boolean) {
        val source = (if (send) vehicle.lastDamageSource else null) ?: vehicle.damageSources().generic()
        val type = if (send) source.metricsType() else "superbwarfare:self_hurt"
        val owner = CombatAttribution.operator(vehicle)
        val shooter = if (!send || attacker === vehicle || source.directEntity === vehicle) null
            else CombatAttribution.player(source) ?: CombatAttribution.operator(attacker)
        // SBW can replace the last attacker with the pilot (or the wreck itself) upon impact.
        // An actual ram by another player's vehicle is still a direct hit.
        val crash = !send || (type == "superbwarfare:air_crash" || type == "superbwarfare:vehicle_strike") &&
            (shooter == null || shooter.uuid == owner?.uuid)
        val health = vehicle.health.coerceAtLeast(0f)
        val max = vehicle.getMaxHealth()
        if (!valid(before, health, max)) return

        val now = vehicle.level().gameTime
        val weapon = weapon(source)
        val previous = lastHits[vehicle]?.takeIf {
            now - it.tick in 0L..CombatAttribution.COMBAT_TICKS && before <= it.health
        }
        if (health <= 0f || previous == null) lastHits.remove(vehicle)
        if (health > 0f && !crash && shooter != null) {
            lastHits[vehicle] = Hit(shooter.uuid, now, health, type, weapon)
        }
        if (!send && health > 0f) return
        val credit = if (crash && health <= 0f) previous else null
        val player = if (crash) credit?.let { vehicle.server?.playerList?.getPlayer(it.attacker) } else shooter
        publish(vehicle, vehicle.computed().type, before, health, max, source,
            credit?.type ?: type, credit?.weapon ?: weapon, player, owner, send)
    }

    @JvmStatic
    fun drone(drone: Entity, before: Float, after: Float, max: Float, source: DamageSource) {
        val health = after.coerceAtLeast(0f)
        if (!valid(before, health, max)) return
        publish(drone, VehicleType.DRONE, before, health, max, source, source.metricsType(),
            weapon(source), CombatAttribution.player(source), CombatAttribution.operator(drone), true)
    }

    private fun valid(before: Float, after: Float, max: Float): Boolean =
        before.isFinite() && after.isFinite() && max.isFinite() && max > 0f && before > after

    private fun weapon(source: DamageSource) = CombatAttribution.droneId(source)
        ?: source.directEntity?.let { BuiltInRegistries.ENTITY_TYPE.getKey(it.type).toString() }

    private fun publish(
        vehicle: Entity, kind: VehicleType, before: Float, health: Float, max: Float,
        source: DamageSource, type: String, weapon: String?, shooter: ServerPlayer?, owner: ServerPlayer?,
        reportDamage: Boolean
    ) {
        val id = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.type).toString()
        val timestamp = System.currentTimeMillis()
        val damage = before - health
        val fatal = health <= 0f
        if (reportDamage) NeoForge.EVENT_BUS.post(SvoVehicleDamageEvent(
            vehicle, id, kind, health, max, source.entity, shooter, owner, owner,
            damage, source, type, weapon, source.directEntity, fatal, timestamp
        ))
        if (!fatal) return
        // Shooting one's own drone counts as a loss, never as an enemy vehicle destroyed.
        val destroyer = shooter?.takeUnless { it.uuid == owner?.uuid }
        val teamKill = destroyer != null && owner != null && MatchTeams.sameTeam(owner, destroyer)
        NeoForge.EVENT_BUS.post(SvoVehicleDestroyedEvent(
            vehicle, id, kind, max, source.entity, destroyer, owner, owner, damage,
            source, type, weapon, source.directEntity, teamKill, timestamp
        ))
    }
}
