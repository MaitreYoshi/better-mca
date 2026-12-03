package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Réveil après une renaissance : on regarde ses deux mains nues.
@Mixin(ItemInHandRenderer.class)
public abstract class WakeUpArmsMixin {
    @Shadow
    protected abstract void renderPlayerArm(PoseStack matrices, MultiBufferSource collector, int light, float equipProgress, float swingProgress, HumanoidArm arm);

    @Inject(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"), cancellable = true)
    private void mcavie$wakeUpHands(float tickDelta, PoseStack matrices, MultiBufferSource.BufferSource consumers, LocalPlayer player, int light, CallbackInfo ci) {
        if (!RebirthClient.active()) {
            return;
        }
        float raised = RebirthClient.armsRaised(tickDelta);
        if (raised > 0.001f && !player.isInvisible()) {
            // la tête tourne vers une main : les deux mains glissent à l'opposé à l'écran
            float shift = RebirthClient.lookShift(tickDelta);
            for (HumanoidArm arm : HumanoidArm.values()) {
                float side = arm == HumanoidArm.RIGHT ? 1 : -1;
                float looked = Math.max(0, shift * side);
                matrices.pushPose();
                matrices.translate(-side * 0.2f * raised - shift * 0.32f, 0.16f * raised + 0.05f * looked, -0.04f * looked);
                matrices.mulPose(Axis.YP.rotationDegrees(-side * 14 * raised));
                matrices.mulPose(Axis.ZP.rotationDegrees(side * 8 * raised));
                renderPlayerArm(matrices, consumers, light, 1 - raised, 0, arm);
                matrices.popPose();
            }
            consumers.endBatch();
        }
        ci.cancel();
    }
}
