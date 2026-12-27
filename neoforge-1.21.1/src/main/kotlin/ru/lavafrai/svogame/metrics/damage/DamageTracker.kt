package ru.lavafrai.svogame.metrics.damage

import ru.lavafrai.svogame.metrics.util.NamedUuid

/**
 * Отслеживает урон, нанесённый игрокам во время сессии
 */
class DamageTracker {
    private val history = mutableMapOf<NamedUuid, PlayerDamageData>()
    private data class Hit(val attacker: NamedUuid, val amount: Float, val tick: Long)
    private val recent = mutableMapOf<NamedUuid, ArrayDeque<Hit>>()

    fun clear() {
        history.clear()
        recent.clear()
    }

    fun track(victimId: NamedUuid, attacker: NamedUuid?, damage: Float, tick: Long) {
        val data = history.computeIfAbsent(victimId) { PlayerDamageData() }
        data.totalDamage += damage

        attacker?.let {
            data.damageByPlayer.merge(it, damage, Float::plus)
            if (it.uuid != victimId.uuid) {
                val hits = recent.getOrPut(victimId) { ArrayDeque() }
                hits.trim(tick)
                hits.addLast(Hit(it, damage, tick))
            }
        }
    }

    private fun ArrayDeque<Hit>.trim(tick: Long) {
        while (isNotEmpty() && tick - first().tick !in 0L..CombatAttribution.COMBAT_TICKS) removeFirst()
    }

    fun indirect(victim: NamedUuid, maxHealth: Float, tick: Long): NamedUuid? {
        val hits = recent[victim] ?: return null
        hits.trim(tick)
        val totals = mutableMapOf<NamedUuid, Float>()
        hits.forEach { totals.merge(it.attacker, it.amount, Float::plus) }
        return totals.maxByOrNull { it.value }?.takeIf { it.value > maxHealth * 0.5f }?.key
    }

    fun recovered(victimId: NamedUuid) { recent.remove(victimId) }

    fun get(victimId: NamedUuid): PlayerDamageData? = history[victimId]

    fun remove(victimId: NamedUuid): PlayerDamageData? {
        recovered(victimId)
        return history.remove(victimId)
    }

    fun clear(victimId: NamedUuid) {
        remove(victimId)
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
