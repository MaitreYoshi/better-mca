package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.aging.client.AgingClient;
import net.conczin.mca.client.model.PlayerEntityExtendedModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Joueur âgé (apparence MCA) : dos voûté et bras de la canne, comme les villageois.
@Mixin(PlayerModel.class)
public abstract class PlayerModelAgingMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void mcavie$elderPose(LivingEntity entity, float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof Player player && (Object) this instanceof PlayerEntityExtendedModel<?> model) {
            AgingClient.posePlayer(model, player);
        }
    }
}
