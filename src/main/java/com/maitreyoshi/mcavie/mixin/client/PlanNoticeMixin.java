package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.village.client.PlanScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class PlanNoticeMixin {
    @Inject(method = "setOverlayMessage", at = @At("TAIL"))
    private void mcavie$showInPlan(Component message, boolean tinted, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof PlanScreen screen) {
            screen.notice(message);
        }
    }
}
