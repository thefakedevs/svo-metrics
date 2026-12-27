package ru.lavafrai.svogame.metrics.mixin;

import dev.krutlexik.skyfront.drone.entity.DroneEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.lavafrai.svogame.metrics.damage.PilotedDrone;
import ru.lavafrai.svogame.metrics.damage.VehicleDamage;

import java.util.UUID;

/** FPV, Molniya and Bayraktar use Skyfront's own health, not LivingDamageEvent. */
@Pseudo
@Mixin(targets = "dev.krutlexik.skyfront.drone.entity.DroneEntity", remap = false)
public abstract class SkyfrontDroneMixin implements PilotedDrone {
    @Shadow private UUID lastPilotId;
    @Shadow protected abstract double maxHitpoints();
    @Shadow private float health;
    @Unique private float svoMetrics$healthBefore;

    @Override
    public UUID metricsPilotId() {
        var keeper = ((DroneEntity) (Object) this).keeper();
        return lastPilotId != null ? lastPilotId : keeper == null ? null : keeper.id();
    }

    // Only the active, accepted hit reads health. A second shot at a falling wreck skips it.
    @Inject(method = "hurt", at = @At(value = "INVOKE",
        target = "Ldev/krutlexik/skyfront/drone/entity/DroneEntity;getHealth()F"))
    private void svoMetrics$beforeHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        svoMetrics$healthBefore = health < 0 ? (float) maxHitpoints() : health;
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void svoMetrics$afterHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() || svoMetrics$healthBefore <= 0) return;
        float before = svoMetrics$healthBefore;
        svoMetrics$healthBefore = 0;
        // Skyfront's getter treats negative HP as uninitialised, so read the raw field here.
        VehicleDamage.drone((DroneEntity) (Object) this, before, health, (float) maxHitpoints(), source);
    }
}
