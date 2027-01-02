package ru.lavafrai.svogame.metrics.damage

import java.util.UUID

/** Deduplicate accepted death hooks until a player actually returns to life. */
internal class DeathReports {
    private val reported = mutableSetOf<UUID>()

    fun report(victim: UUID, canceled: Boolean): Boolean =
        !canceled && reported.add(victim)

    fun observeAlive(victim: UUID, alive: Boolean): Boolean =
        alive && reported.remove(victim)

    fun newLife(victim: UUID) {
        reported.remove(victim)
    }

    fun reset() = reported.clear()
}
