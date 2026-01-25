package ru.lavafrai.svogame.metrics.api

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraftforge.eventbus.api.Event

/**
 * Событие, публикуемое когда техника SuperbWarfare получает урон.
 *
 * Содержит информацию о:
 * - Технике, получившей урон
 * - Атакующем игроке (если есть)
 * - Количестве урона
 * - Источнике урона
 * - Оружии/снаряде
 */
data class SvoVehicleDamageEvent(
    /** Сущность техники, получившей урон */
    val vehicle: Entity,

    /** ID техники в реестре (например superbwarfare:t_90) */
    val vehicleId: String,

    /** Тип техники (tank, aircraft и т.д.) */
    val vehicleType: VehicleType,

    /** Текущее здоровье техники после урона */
    val vehicleHealth: Float,

    /** Максимальное здоровье техники */
    val vehicleMaxHealth: Float,

    /** Атакующая сущность (может быть null) */
    val attacker: Entity?,

    /** Игрок-атакующий (может быть null если атаковал не игрок) */
    val attackerPlayer: ServerPlayer?,

    /** Владелец/последний водитель техники (может быть null) */
    val vehicleOwner: Entity?,

    /** Игрок-владелец техники (может быть null) */
    val vehicleOwnerPlayer: ServerPlayer?,

    /** Количество урона (после расчета модификаторов) */
    val amount: Float,

    /** Оригинальный источник урона Minecraft */
    val damageSource: DamageSource,

    /** Тип источника урона (строковый идентификатор) */
    val sourceType: String,

    /** ID оружия/снаряда, нанесшего урон (может быть null) */
    val weaponId: String?,

    /** Прямая сущность урона (снаряд и т.д.) */
    val directEntity: Entity?,

    /** Является ли урон смертельным (техника уничтожена) */
    val isFatal: Boolean,

    /** Timestamp в миллисекундах */
    val timestampMs: Long
) : Event()
