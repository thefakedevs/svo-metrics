package ru.lavafrai.svogame.metrics.mixin;

import dev.krutlexik.skyfront.entity.ShahedEntity;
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

/** Shahed and Flamingo can start falling or detonate without ever writing zero HP. */
@Pseudo
@Mixin(targets = "dev.krutlexik.skyfront.entity.ShahedEntity", remap = false)
public abstract class SkyfrontShahedMixin implements PilotedDrone {
    @Shadow private boolean isFalling;
    @Shadow private boolean pendingSelfDiscard;
    @Shadow private int fuse;
    @Shadow private float maxDroneHealth() { throw new AssertionError(); }
    @Unique private float svoMetrics$healthBefore;

    @Override
    public UUID metricsPilotId() {
        var keeper = ((ShahedEntity) (Object) this).keeper();
        return keeper == null ? null : keeper.id();
    }

    // After Skyfront checks removal, fuse, invulnerability, ownership and friendly fire.
    @Inject(method = "hurt", at = @At(value = "FIELD",
        target = "Lnet/minecraft/tags/DamageTypeTags;IS_EXPLOSION:Lnet/minecraft/tags/TagKey;"))
    private void svoMetrics$beforeHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        float health = ((ShahedEntity) (Object) this).getDroneHealth();
        svoMetrics$healthBefore = isFalling ? 0 : health < 0 ? maxDroneHealth() : health;
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void svoMetrics$afterHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() || svoMetrics$healthBefore <= 0) return;
        float before = svoMetrics$healthBefore;
        svoMetrics$healthBefore = 0;
        ShahedEntity drone = (ShahedEntity) (Object) this;
        boolean down = isFalling || pendingSelfDiscard || fuse > 0 || drone.isRemoved();
        VehicleDamage.drone(drone, before, down ? 0 : drone.getDroneHealth(), maxDroneHealth(), source);
    }
}
