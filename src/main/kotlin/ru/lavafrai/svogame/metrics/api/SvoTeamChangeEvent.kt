package ru.lavafrai.svogame.metrics.api

import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.eventbus.api.Event

data class SvoTeamChangeEvent(
    val player: ServerPlayer,
    val previousTeam: String?,
    val newTeam: String,
    val timestampMs: Long = System.currentTimeMillis()
) : Event()
