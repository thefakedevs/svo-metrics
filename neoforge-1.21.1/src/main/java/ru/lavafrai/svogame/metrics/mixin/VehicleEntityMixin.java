package ru.lavafrai.svogame.metrics.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.lavafrai.svogame.metrics.damage.VehicleDamage;

/** SBW 0.8.9 passes the post-armour amount and internal damage to onHurt. */
@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleEntityMixin {
    @Unique private float svoMetrics$healthBefore;

    @Inject(method = "onHurt", at = @At("HEAD"))
    private void svoMetrics$beforeHurt(float amount, Entity attacker, boolean send, CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (!vehicle.level().isClientSide()) svoMetrics$healthBefore = vehicle.getHealth();
    }

    @Inject(method = "onHurt", at = @At("RETURN"))
    private void svoMetrics$afterHurt(float amount, Entity attacker, boolean send, CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (!vehicle.level().isClientSide() && svoMetrics$healthBefore > 0) {
            VehicleDamage.superb(vehicle, svoMetrics$healthBefore, attacker, send);
        }
    }
}
