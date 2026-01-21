package ru.lavafrai.svogame.metrics

import net.minecraftforge.eventbus.api.SubscribeEvent
import ru.lavafrai.svogame.metrics.api.SvoDamageEvent
import ru.lavafrai.svogame.metrics.api.SvoFragEvent
import ru.lavafrai.svogame.metrics.timeline.GameTimelineRecorder
import ru.lavafrai.svogame.metrics.timeline.event.DamageSource
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDamageEvent
import ru.lavafrai.svogame.metrics.timeline.event.PlayerDeathEvent

class TimelineLogListener(private val recorderProvider: () -> GameTimelineRecorder?) {

    @SubscribeEvent
    fun onDamage(event: SvoDamageEvent) {
        val recorder = recorderProvider() ?: return

        recorder.record(
            PlayerDamageEvent(
                timestampMs = event.timestampMs,
                victimId = event.victim.stringUUID,
                attackerId = event.attacker?.stringUUID,
                damage = event.amount,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                ),
                headshot = event.isHeadshot
            )
        )
    }

    @SubscribeEvent
    fun onFrag(event: SvoFragEvent) {
        val recorder = recorderProvider() ?: return

        recorder.record(
            PlayerDeathEvent(
                timestampMs = event.timestampMs,
                victimId = event.victim.stringUUID,
                killerId = event.killer?.stringUUID,
                totalDamage = event.totalDamage,
                source = DamageSource(
                    type = event.sourceType,
                    weaponId = event.weaponId
                )
            )
        )
    }
}
