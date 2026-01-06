package ru.lavafrai.svogame.metrics.damage

import java.util.UUID

/**
 * Отслеживает урон, нанесённый игрокам во время сессии
 */
class DamageTracker {
    private val history = mutableMapOf<UUID, PlayerDamageData>()

    fun track(victimId: UUID, attackerName: String?, damage: Float) {
        val data = history.computeIfAbsent(victimId) { PlayerDamageData() }
        data.totalDamage += damage

        attackerName?.let {
            data.damageByPlayer.merge(it, damage, Float::plus)
        }
    }

    fun get(victimId: UUID): PlayerDamageData? = history[victimId]

    fun remove(victimId: UUID): PlayerDamageData? = history.remove(victimId)

    fun clear(victimId: UUID) {
        history.remove(victimId)
    }
}

data class PlayerDamageData(
    var totalDamage: Float = 0f,
    val damageByPlayer: MutableMap<String, Float> = mutableMapOf()
) {
    val sortedDamagers: List<Map.Entry<String, Float>>
        get() = damageByPlayer.entries.sortedByDescending { it.value }

    val topDamager: Map.Entry<String, Float>?
        get() = sortedDamagers.firstOrNull()
}
