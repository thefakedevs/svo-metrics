package ru.lavafrai.svogame.metrics.api

import net.minecraftforge.eventbus.api.Event

data class SvoMoneyMovementEvent(
    val timestampMs: Long,
    val playerId: String,
    val amountDelta: Int,
    val balanceBefore: Int,
    val balanceAfter: Int,
    val reason: String,
    val actorId: String? = null,
    val counterpartyId: String? = null,
    val transactionId: String? = null,
    val metadata: Map<String, String> = emptyMap(),
) : Event()
