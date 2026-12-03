package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.phone.PhotoItem;
import com.maitreyoshi.mcavie.phone.client.CameraMode;
import com.maitreyoshi.mcavie.phone.client.PhotoItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class PhotoHeldItemMixin {
    @Shadow
    private ItemStack offHandItem;

    @Shadow
    protected abstract void renderTwoHandedMap(PoseStack matrices, MultiBufferSource consumers, int light, float pitch, float equipProgress, float swingProgress);

    @Shadow
    protected abstract void renderOneHandedMap(PoseStack matrices, MultiBufferSource consumers, int light, float equipProgress, HumanoidArm arm, float swingProgress, ItemStack stack);

    // Iris (shaders) appelle ce rendu directement, sans passer par GameRenderer.renderItemInHand.
    @Inject(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At("HEAD"), cancellable = true)
    private void mcavie$hideInCamera(float tickDelta, PoseStack matrices, MultiBufferSource.BufferSource consumers, LocalPlayer player, int light, CallbackInfo ci) {
        if (CameraMode.active()) {
            ci.cancel();
        }
    }

    // La photo se tient comme une carte. NeoForge teste MapItem au lieu de FILLED_MAP : on passe par l'entrée de la méthode.
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mcavie$photoAsMap(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swingProgress, ItemStack stack,
                                   float equipProgress, PoseStack matrices, MultiBufferSource consumers, int light, CallbackInfo ci) {
        if (!(stack.getItem() instanceof PhotoItem) || player.isScoping()) {
            return;
        }
        boolean main = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
        matrices.pushPose();
        if (main && offHandItem.isEmpty()) {
            renderTwoHandedMap(matrices, consumers, light, pitch, equipProgress, swingProgress);
        } else {
            renderOneHandedMap(matrices, consumers, light, equipProgress, arm, swingProgress, stack);
        }
        matrices.popPose();
        ci.cancel();
    }

    @Inject(method = "renderMap", at = @At("HEAD"), cancellable = true)
    private void mcavie$renderPhoto(PoseStack matrices, MultiBufferSource consumers, int light, ItemStack stack, CallbackInfo ci) {
        if (stack.getItem() instanceof PhotoItem) {
            PhotoItemRenderer.renderMap(matrices, consumers, light, stack);
            ci.cancel();
        }
    }
}
