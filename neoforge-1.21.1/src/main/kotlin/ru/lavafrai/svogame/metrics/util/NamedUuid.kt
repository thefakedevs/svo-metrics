package ru.lavafrai.svogame.metrics.util

import net.minecraft.world.entity.player.Player
import java.util.UUID

data class NamedUuid(
    val name: String,
    val uuid: UUID,
)

fun Player.toNamedUuid(): NamedUuid =
    NamedUuid(this.name.string, this.uuid)