package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.aging.client.AgingClient;
import net.conczin.mca.client.model.VillagerOverlayModel;
import net.conczin.mca.client.model.VillagerPlayerModel;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerPlayerModel.class)
public abstract class VillagerModelAgingMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void mcavie$elderPose(AvatarRenderState state, CallbackInfo ci) {
        if ((Object) this instanceof VillagerOverlayModel) {
            return;
        }
        VillagerPlayerModel model = (VillagerPlayerModel) (Object) this;
        if (AgingClient.entity(state) instanceof VillagerEntityMCA villager) {
            com.maitreyoshi.mcavie.work.client.WorkPoses.apply(model, villager, state.ageInTicks);
            AgingClient.pose(model, villager, state.attackTime);
        } else {
            AgingClient.posePlayer(model, state);
        }
    }
}
