package ru.lavafrai.svogame.metrics.damage

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageTypes
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent
import ru.lavafrai.svogame.metrics.damage.compatibility.metricsType
import ru.lavafrai.svogame.metrics.util.NamedUuid
import ru.lavafrai.svogame.metrics.util.toNamedUuid
import java.util.UUID

/** An aircraft may hit the ground well after SBW reports the actual kill. */
internal class CrewAttribution {
    private data class Wreck(val vehicle: UUID, val attacker: NamedUuid?, val airborne: Boolean, val tick: Long)
    private val crew = mutableMapOf<UUID, Wreck>()

    fun clear() = crew.clear()
    fun clear(playerId: UUID) { crew.remove(playerId) }

    fun remember(event: SvoVehicleDestroyedEvent) {
        val vehicle = event.vehicle
        if (!vehicle.isVehicle) return
        val aircraft = when (event.vehicleType) {
            VehicleType.HELICOPTER, VehicleType.AIRPLANE, VehicleType.AIRSHIP -> true
            else -> false
        }
        val wreck = Wreck(vehicle.uuid, event.attackerPlayer?.toNamedUuid(),
            aircraft && !vehicle.onGround() && !vehicle.isInFluidType, vehicle.level().gameTime)
        vehicle.indirectPassengers.filterIsInstance<ServerPlayer>().forEach { crew[it.uuid] = wreck }
    }

    fun tick(player: ServerPlayer) {
        val wreck = crew[player.uuid] ?: return
        if (player.rootVehicle.uuid == wreck.vehicle) return
        if (!inFall(player, wreck) || player.onGround() || player.isInFluidType || player.isFallFlying ||
            player.abilities.flying || player.isSpectator) clear(player.uuid)
    }

    private fun inFall(player: ServerPlayer, wreck: Wreck) = wreck.airborne && !player.isPassenger &&
        player.level().gameTime - wreck.tick in 0L..CombatAttribution.COMBAT_TICKS

    fun attacker(victim: ServerPlayer, source: DamageSource): NamedUuid? {
        if (source.`is`(DamageTypes.GENERIC_KILL)) return null
        val wreck = crew[victim.uuid]
        if (wreck != null) {
            // DamageSources.fall() is applied on the first landing, before PlayerTickEvent.Post.
            if (source.`is`(DamageTypes.FALL) && inFall(victim, wreck)) return wreck.attacker
            val direct = source.directEntity
            if (direct?.uuid == wreck.vehicle ||
                (direct == null && victim.rootVehicle.uuid == wreck.vehicle &&
                    source.metricsType() in crewDamageTypes)) return wreck.attacker
        }
        return CombatAttribution.player(source)?.toNamedUuid()
    }

    private companion object {
        val crewDamageTypes = setOf("superbwarfare:air_crash", "superbwarfare:vehicle_explosion")
    }
}
