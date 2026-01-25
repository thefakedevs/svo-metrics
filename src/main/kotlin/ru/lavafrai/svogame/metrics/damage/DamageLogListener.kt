package ru.lavafrai.svogame.metrics.damage

import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.ModGameRules
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent

class DamageLogListener {
    @SubscribeEvent
    fun onDamage(event: SvoDamageEvent) {
        val victim = event.victim
        if (ModGameRules.LOG_DAMAGE_TO_CHAT != null && victim.level().gameRules.getBoolean(ModGameRules.LOG_DAMAGE_TO_CHAT!!)) {
            val attackerName = event.attacker?.displayName?.string ?: "Environment"
            val weaponDetails = if (event.weaponId != null) " (${event.weaponId})" else ""
            val message = "§c[Damage] §f$attackerName -> ${victim.displayName.string}: §6${String.format("%.1f", event.amount)} §7[${event.sourceType}$weaponDetails]"
            victim.server?.playerList?.broadcastSystemMessage(net.minecraft.network.chat.Component.literal(message), false)
        }
    }

    @SubscribeEvent
    fun onVehicleDamage(event: SvoVehicleDamageEvent) {
        val vehicle = event.vehicle
        val server = vehicle.level().server ?: return

        if (ModGameRules.LOG_DAMAGE_TO_CHAT != null && vehicle.level().gameRules.getBoolean(ModGameRules.LOG_DAMAGE_TO_CHAT!!)) {
            val attackerName = event.attacker?.displayName?.string ?: "Environment"
            val vehicleType = event.vehicleType.name.uppercase()
            val vehicleName = event.vehicleId
            val weaponDetails = if (event.weaponId != null) " (${event.weaponId})" else ""
            val healthInfo = "§a${String.format("%.0f", event.vehicleHealth)}§7/§a${String.format("%.0f", event.vehicleMaxHealth)}"

            val message = "§c[Vehicle Damage] §f$attackerName -> §e$vehicleType($vehicleName): §6${String.format("%.1f", event.amount)} §7[$healthInfo§7]§7[${event.sourceType}$weaponDetails]"
            server.playerList.broadcastSystemMessage(net.minecraft.network.chat.Component.literal(message), false)
        }
    }
}

