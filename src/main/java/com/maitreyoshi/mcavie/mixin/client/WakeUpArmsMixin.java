package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Réveil après une renaissance : on regarde ses deux mains nues.
@Mixin(HeldItemRenderer.class)
public abstract class WakeUpArmsMixin {
    @Shadow
    protected abstract void renderArmHoldingItem(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float equipProgress, float swingProgress, Arm arm);

    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void mcavie$wakeUpHands(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate consumers, ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (!RebirthClient.active()) {
            return;
        }
        float raised = RebirthClient.armsRaised(tickDelta);
        if (raised > 0.001f && !player.isInvisible()) {
            // la tête tourne vers une main : les deux mains glissent à l'opposé à l'écran
            float shift = RebirthClient.lookShift(tickDelta);
            for (Arm arm : Arm.values()) {
                float side = arm == Arm.RIGHT ? 1 : -1;
                float looked = Math.max(0, shift * side);
                matrices.push();
                matrices.translate(-side * 0.2f * raised - shift * 0.32f, 0.16f * raised + 0.05f * looked, -0.04f * looked);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * 14 * raised));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 8 * raised));
                renderArmHoldingItem(matrices, consumers, light, 1 - raised, 0, arm);
                matrices.pop();
            }
            consumers.draw();
        }
        ci.cancel();
    }
}
