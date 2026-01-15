package ru.lavafrai.svogame.metrics.damage

import ru.lavafrai.svogame.metrics.util.NamedUuid

/**
 * Отслеживает урон, нанесённый игрокам во время сессии
 */
class DamageTracker {
    private val history = mutableMapOf<NamedUuid, PlayerDamageData>()

    fun track(victimId: NamedUuid, attacker: NamedUuid?, damage: Float) {
        val data = history.computeIfAbsent(victimId) { PlayerDamageData() }
        data.totalDamage += damage

        attacker?.let {
            data.damageByPlayer.merge(it, damage, Float::plus)
        }
    }

    fun get(victimId: NamedUuid): PlayerDamageData? = history[victimId]

    fun remove(victimId: NamedUuid): PlayerDamageData? = history.remove(victimId)

    fun clear(victimId: NamedUuid) {
        history.remove(victimId)
    }
}

data class PlayerDamageData(
    var totalDamage: Float = 0f,
    val damageByPlayer: MutableMap<NamedUuid, Float> = mutableMapOf()
) {
    val sortedDamagers: List<Map.Entry<NamedUuid, Float>>
        get() = damageByPlayer.entries.sortedByDescending { it.value }

    val topDamager: Map.Entry<NamedUuid, Float>?
        get() = sortedDamagers.firstOrNull()
}
