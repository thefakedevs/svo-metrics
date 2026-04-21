package ru.lavafrai.svogame.metrics.mixin;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
import ru.lavafrai.svogame.metrics.api.SvoVehicleDamageEvent;
import ru.lavafrai.svogame.metrics.api.SvoVehicleDestroyedEvent;

/**
 * Mixin для перехвата урона по технике VehicleEntity.
 * Публикует события SvoVehicleDamageEvent и SvoVehicleDestroyedEvent.
 */
@Mixin(value = VehicleEntity.class)
public abstract class VehicleEntityMixin {

    /**
     * Перехватываем метод hurt после вычисления урона, но до его применения.
     * Используем INVOKE на super.hurt чтобы захватить computedAmount.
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

            String vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType()) != null
                ? ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType()).toString()
                : "superbwarfare:unknown_vehicle";

            VehicleType vehicleType = VehicleType.EMPTY;
            try {
                var computed = vehicle.computed();
                if (computed != null && computed.type != null) {
                    vehicleType = computed.type;
                }
            } catch (Exception ignored) {}

            Entity attacker = source.getEntity();
            Entity directEntity = source.getDirectEntity();
            ServerPlayer attackerPlayer = attacker instanceof ServerPlayer ? (ServerPlayer) attacker : null;

            // Получаем владельца техники
            Entity vehicleOwner = vehicle.getFirstPassenger();
            if (vehicleOwner == null) {
                String lastDriverUuid = vehicle.getEntityData().get(VehicleEntity.LAST_DRIVER_UUID);
                if (lastDriverUuid != null && !lastDriverUuid.equals("undefined")) {
                    try {
                        java.util.UUID uuid = java.util.UUID.fromString(lastDriverUuid);
                        vehicleOwner = vehicle.level().getPlayerByUUID(uuid);
                    } catch (Exception ignored) {}
                }
            }
            ServerPlayer vehicleOwnerPlayer = vehicleOwner instanceof ServerPlayer ? (ServerPlayer) vehicleOwner : null;

            // Определяем тип урона и ID оружия
            String sourceType = source.getMsgId();
            String weaponId = null;
            if (directEntity != null) {
                weaponId = ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()) != null
                    ? ForgeRegistries.ENTITY_TYPES.getKey(directEntity.getType()).toString()
                    : null;
            }

            // Публикуем событие урона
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

            // Если техника уничтожена, публикуем событие уничтожения
            if (isFatal) {
                boolean isTeamKill = false;
                if (attackerPlayer != null && vehicleOwnerPlayer != null && attackerPlayer != vehicleOwnerPlayer) {
                    var attackerTeam = attackerPlayer.getTeam();
                    var victimTeam = vehicleOwnerPlayer.getTeam();
                    isTeamKill = attackerTeam != null && victimTeam != null && attackerTeam == victimTeam;
                }

                SvoVehicleDestroyedEvent destroyedEvent = new SvoVehicleDestroyedEvent(
                    vehicle,
                    vehicleId,
                    vehicleType,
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
                    isTeamKill,
                    System.currentTimeMillis()
                );

                MinecraftForge.EVENT_BUS.post(destroyedEvent);
            }
        } catch (Exception e) {
            // Логируем ошибку но не прерываем выполнение
            System.err.println("[Metrics Mixin] Error in VehicleEntityMixin.onHurt: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
