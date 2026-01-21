package ru.lavafrai.svogame.metrics.damage

import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.ModGameRules
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent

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
}

