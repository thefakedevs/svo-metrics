package ru.lavafrai.svogame.metrics.api

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraftforge.eventbus.api.Event

/**
 * Публичное API событие, которое публикуется в Forge Event Bus когда техника была уничтожена.
 *
 * Это событие содержит подробную информацию об уничтожении техники:
 * - уничтоженная техника и её владелец
 * - атакующий и оружие
 * - источник урона
 * - финальный урон, убивший технику
 */
data class SvoVehicleDestroyedEvent(
    /** Сущность техники, которая была уничтожена */
    val vehicle: Entity,

    /** ID техники в реестре (например superbwarfare:t_90) */
    val vehicleId: String,

    /** Тип техники (tank, aircraft и т.д.) */
    val vehicleType: VehicleType,

    /** Максимальное здоровье техники */
    val vehicleMaxHealth: Float,

    /** Атакующая сущность (может быть null если уничтожена средой) */
    val attacker: Entity?,

    /** Игрок-атакующий (может быть null если атаковал не игрок) */
    val attackerPlayer: ServerPlayer?,

    /** Владелец/последний водитель техники (может быть null) */
    val vehicleOwner: Entity?,

    /** Игрок-владелец техники (может быть null) */
    val vehicleOwnerPlayer: ServerPlayer?,

    /** Финальный урон, убивший технику */
    val finalDamage: Float,

    /** Оригинальный источник урона Minecraft */
    val damageSource: DamageSource,

    /** Тип источника урона (строковый идентификатор) */
    val sourceType: String,

    /** ID оружия/снаряда, нанесшего финальный урон (может быть null) */
    val weaponId: String?,

    /** Прямая сущность урона (снаряд и т.д.) */
    val directEntity: Entity?,

    /** Является ли уничтожение тимкиллом */
    val isTeamKill: Boolean,

    /** Timestamp в миллисекундах */
    val timestampMs: Long
) : Event()
