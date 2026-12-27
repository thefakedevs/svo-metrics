package ru.lavafrai.svogame.metrics.api

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.neoforged.bus.api.Event
import ru.lavafrai.svogame.metrics.damage.PlayerDamageData
import ru.lavafrai.svogame.metrics.util.NamedUuid

/**
 * Публичное API событие, которое публикуется в NeoForge Event Bus когда произошло убийство игрока.
 *
 * Это событие содержит подробную информацию об убийстве:
 * - жертва и убийца
 * - источник урона
 * - статистика урона от разных игроков
 * - топ дамагер (игрок нанесший больше всего урона)
 */
data class SvoFragEvent(
    /** Игрок-жертва */
    val victim: ServerPlayer,

    /** Игрок, которому засчитан фраг, если он ещё на сервере. */
    val killer: ServerPlayer?,

    /** Общий урон полученный жертвой */
    val totalDamage: Float,

    /** Тип источника урона, убивший игрокаб последний полученный урон */
    val damageSourceType: DamageSource,

    /** Строковый идентификатор типа урона (может быть уточнен контекстом, например tacz:gun вместо tacz.bullet) */
    val sourceType: String,

    /** ID оружия (если применимо, может быть null) */
    val weaponId: String?,

    /** Полная информация об уроне за всю жизнь игрока */
    val damageData: PlayerDamageData,

    /** Список игроков нанесших урон, отсортированный по количеству урона (по убыванию) */
    val sortedDamagers: List<Map.Entry<NamedUuid, Float>>,

    /** Игрок нанесший больше всего урона (может отличаться от killer) */
    val topDamager: Map.Entry<NamedUuid, Float>?,

    /** Тип убийства с подробной информацией */
    val fragType: FragType,

    /** Является ли убийство тимкиллом */
    val isTeamKill: Boolean,

    /** Timestamp в миллисекундах когда произошло убийство */
    val timestampMs: Long
) : Event() {
    /** UUID сохраняется и при выходе стрелка за время кровотечения. */
    val killerId get() = killer?.uuid ?: when (val type = fragType) {
        is FragType.Kill -> type.killer.uuid
        is FragType.Finisher -> type.killer.uuid
        is FragType.Indirect -> type.majorDamager.uuid
        is FragType.Suicide -> victim.uuid
        FragType.Environment -> null
    }
}

/**
 * Тип убийства
 */
sealed class FragType {
    /**
     * Обычное убийство (убийца нанес больше всего урона)
     */
    data class Kill(val killer: NamedUuid, val assists: List<NamedUuid>) : FragType()

    /**
     * Добивание (кто-то другой нанес больше урона, чем убийца)
     */
    data class Finisher(val killer: NamedUuid, val majorDamager: NamedUuid, val assists: List<NamedUuid>) : FragType()

    /**
     * Косвенное убийство (смерть от среды, но есть виновник с >50% урона)
     */
    data class Indirect(val majorDamager: NamedUuid, val assists: List<NamedUuid>) : FragType()

    /**
     * Самоубийство
     */
    data class Suicide(val assists: List<NamedUuid>) : FragType()

    /**
     * Смерть от окружения
     */
    data object Environment : FragType()
}
