package ru.lavafrai.svogame.metrics.mixin;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent;
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent;

/**
 * Publishes vehicle damage and destroyed events for SuperbWarfare vehicles.
 */
@Mixin(value = VehicleEntity.class)
public abstract class VehicleEntityMixin {

    @Unique
    private Entity svoMetrics$lastCombatAttacker;
    @Unique
    private DamageSource svoMetrics$lastCombatDamageSource;
    @Unique
    private String svoMetrics$lastCombatSourceType;
    @Unique
    private String svoMetrics$lastCombatWeaponId;
    @Unique
    private Entity svoMetrics$lastCombatDirectEntity;

    @Inject(method = "hurt", at = @At("HEAD"))
    private void rememberCombatSource(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        Entity attacker = source.getEntity();

        // A collision with the ground is attributed to the vehicle/driver by SBW and
        // must not replace the player whose attack caused the aircraft to crash.
        if (vehicle.level().isClientSide() || attacker == null || attacker == vehicle
            || source.getMsgId().contains("vehicle_strike")) {
            return;
        }

        Entity directEntity = source.getDirectEntity();
        svoMetrics$lastCombatAttacker = attacker;
        svoMetrics$lastCombatDamageSource = source;
        svoMetrics$lastCombatSourceType = source.getMsgId();
        svoMetrics$lastCombatDirectEntity = directEntity;
        svoMetrics$lastCombatWeaponId = directEntity == null || ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()) == null
            ? null
            : ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()).toString();
    }

    @Inject(method = "onHurt", at = @At("RETURN"), remap = false)
    private void onSelfHurt(float amount, Entity attacker, boolean send, CallbackInfo ci) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;

        if (vehicle.level().isClientSide() || send || amount <= 0) {
            return;
        }

        try {
            float healthAfter = vehicle.getHealth();
            float healthBefore = Math.min(vehicle.getMaxHealth(), healthAfter + amount);
            if (healthBefore <= 0 || healthAfter > 0) {
                return;
            }

            Entity creditedAttacker = svoMetrics$lastCombatAttacker != null
                ? svoMetrics$lastCombatAttacker
                : (attacker != null ? attacker : vehicle.getLastAttacker());
            DamageSource creditedSource = svoMetrics$lastCombatDamageSource != null
                ? svoMetrics$lastCombatDamageSource
                : vehicle.damageSources().generic();
            postDestroyedEvent(
                vehicle,
                creditedAttacker,
                amount,
                creditedSource,
                svoMetrics$lastCombatSourceType != null ? svoMetrics$lastCombatSourceType : "superbwarfare:self_hurt",
                svoMetrics$lastCombatWeaponId,
                svoMetrics$lastCombatDirectEntity
            );
        } catch (Exception e) {
            System.err.println("[Metrics Mixin] Error in VehicleEntityMixin.onSelfHurt: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Captures computed damage after SBW applies it and before Entity.hurt returns.
     */
    @Inject(
        method = "hurt",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"
        ),
        locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void onHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir, float computedAmount) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;

        if (vehicle.level().isClientSide()) {
            return;
        }

        try {
            float healthAfter = vehicle.getHealth();
            float healthBefore = Math.min(vehicle.getMaxHealth(), healthAfter + computedAmount);
            boolean isFatal = healthBefore > 0 && healthAfter <= 0;

            String vehicleId = getVehicleId(vehicle);
            VehicleType vehicleType = getVehicleType(vehicle);

            Entity attacker = source.getEntity();
            Entity directEntity = source.getDirectEntity();
            ServerPlayer attackerPlayer = attacker instanceof ServerPlayer ? (ServerPlayer) attacker : null;

            Entity vehicleOwner = getVehicleOwner(vehicle);
            ServerPlayer vehicleOwnerPlayer = vehicleOwner instanceof ServerPlayer ? (ServerPlayer) vehicleOwner : null;

            String sourceType = source.getMsgId();
            String weaponId = null;
            if (directEntity != null) {
                weaponId = ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()) != null
                    ? ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()).toString()
                    : null;
            }

            SvoVehicleDamageEvent damageEvent = new SvoVehicleDamageEvent(
                vehicle,
                vehicleId,
                vehicleType,
                healthAfter,
                vehicle.getMaxHealth(),
                attacker,
                attackerPlayer,
                vehicleOwner,
                vehicleOwnerPlayer,
                computedAmount,
                source,
                sourceType,
                weaponId,
                directEntity,
                isFatal,
                System.currentTimeMillis()
            );

            MinecraftForge.EVENT_BUS.post(damageEvent);

            if (isFatal) {
                boolean secondaryCrashDamage = sourceType.contains("vehicle_strike");
                if (secondaryCrashDamage && svoMetrics$lastCombatAttacker != null) {
                    postDestroyedEvent(
                        vehicle,
                        svoMetrics$lastCombatAttacker,
                        computedAmount,
                        svoMetrics$lastCombatDamageSource,
                        svoMetrics$lastCombatSourceType,
                        svoMetrics$lastCombatWeaponId,
                        svoMetrics$lastCombatDirectEntity
                    );
                } else {
                    postDestroyedEvent(vehicle, attacker, computedAmount, source, sourceType, weaponId, directEntity);
                }
            }
        } catch (Exception e) {
            System.err.println("[Metrics Mixin] Error in VehicleEntityMixin.onHurt: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void postDestroyedEvent(
        VehicleEntity vehicle,
        Entity attacker,
        float finalDamage,
        DamageSource damageSource,
        String sourceType,
        String weaponId,
        Entity directEntity
    ) {
        Entity vehicleOwner = getVehicleOwner(vehicle);
        ServerPlayer attackerPlayer = attacker instanceof ServerPlayer ? (ServerPlayer) attacker : null;
        ServerPlayer vehicleOwnerPlayer = vehicleOwner instanceof ServerPlayer ? (ServerPlayer) vehicleOwner : null;

        boolean isTeamKill = false;
        if (attackerPlayer != null && vehicleOwnerPlayer != null && attackerPlayer != vehicleOwnerPlayer) {
            var attackerTeam = attackerPlayer.getTeam();
            var victimTeam = vehicleOwnerPlayer.getTeam();
            isTeamKill = attackerTeam != null && victimTeam != null && attackerTeam == victimTeam;
        }

        SvoVehicleDestroyedEvent destroyedEvent = new SvoVehicleDestroyedEvent(
            vehicle,
            getVehicleId(vehicle),
            getVehicleType(vehicle),
            vehicle.getMaxHealth(),
            attacker,
            attackerPlayer,
            vehicleOwner,
            vehicleOwnerPlayer,
            finalDamage,
            damageSource,
            sourceType,
            weaponId,
            directEntity,
            isTeamKill,
            System.currentTimeMillis()
        );

        MinecraftForge.EVENT_BUS.post(destroyedEvent);
    }

    private String getVehicleId(VehicleEntity vehicle) {
        return ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType()) != null
            ? ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType()).toString()
            : "superbwarfare:unknown_vehicle";
    }

    private VehicleType getVehicleType(VehicleEntity vehicle) {
        try {
            var computed = vehicle.computed();
            if (computed != null && computed.type != null) {
                return computed.type;
            }
        } catch (Exception ignored) {}
        return VehicleType.EMPTY;
    }

    private Entity getVehicleOwner(VehicleEntity vehicle) {
        Entity vehicleOwner = vehicle.getFirstPassenger();
        if (vehicleOwner != null) {
            return vehicleOwner;
        }

        String lastDriverUuid = vehicle.getEntityData().get(VehicleEntity.LAST_DRIVER_UUID);
        if (lastDriverUuid == null || lastDriverUuid.equals("undefined")) {
            return null;
        }

        try {
            java.util.UUID uuid = java.util.UUID.fromString(lastDriverUuid);
            return vehicle.level().getPlayerByUUID(uuid);
        } catch (Exception ignored) {
            return null;
        }
    }
}
