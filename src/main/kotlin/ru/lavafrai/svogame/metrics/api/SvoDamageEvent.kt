package ru.lavafrai.svogame.metrics.api

import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.eventbus.api.Event

data class SvoDamageEvent(
    val victim: ServerPlayer,
    val attacker: ServerPlayer?,
    val amount: Float,
    val sourceType: String,
    val weaponId: String?,
    val isHeadshot: Boolean,
    val timestampMs: Long
) : Event()
