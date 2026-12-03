package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.phone.client.CameraMode;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.gui.Hud.class)
public abstract class CameraHudMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"), cancellable = true)
    private void mcavie$cameraOnly(GuiGraphicsExtractor context, net.minecraft.client.DeltaTracker delta, CallbackInfo ci) {
        if (com.maitreyoshi.mcavie.life.client.RebirthClient.active()) {
            com.maitreyoshi.mcavie.life.client.RebirthClient.render(context, delta.getGameTimeDeltaPartialTick(true));
            ci.cancel();
            return;
        }
        if (CameraMode.active()) {
            CameraMode.render(context, delta.getGameTimeDeltaPartialTick(true));
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"))
    private void mcavie$rebirthChapter(GuiGraphicsExtractor context, net.minecraft.client.DeltaTracker delta, CallbackInfo ci) {
        com.maitreyoshi.mcavie.client.CalendarHud.render(context);
        com.maitreyoshi.mcavie.life.client.RebirthClient.renderChapter(context, delta.getGameTimeDeltaPartialTick(true));
    }
}
