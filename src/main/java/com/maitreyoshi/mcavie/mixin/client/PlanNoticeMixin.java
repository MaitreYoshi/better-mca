package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.village.client.PlanScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class PlanNoticeMixin {
    @Inject(method = "setOverlayMessage", at = @At("TAIL"))
    private void mcavie$showInPlan(Text message, boolean tinted, CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen instanceof PlanScreen screen) {
            screen.notice(message);
        }
    }
}
