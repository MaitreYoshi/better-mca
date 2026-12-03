package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.aging.client.AgingClient;
import net.conczin.mca.client.model.PlayerEntityExtendedModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Joueur âgé (apparence MCA) : dos voûté et bras de la canne, comme les villageois.
// Les calques MCA reprennent ensuite cette pose (receiveDeferredAnimationPose).
@Mixin(PlayerModel.class)
public abstract class PlayerModelAgingMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void mcavie$elderPose(AvatarRenderState state, CallbackInfo ci) {
        if ((Object) this instanceof PlayerEntityExtendedModel<?> model) {
            AgingClient.posePlayer(model, state);
        }
    }
}
