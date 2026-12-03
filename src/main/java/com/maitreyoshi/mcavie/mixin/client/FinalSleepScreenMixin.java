package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Mode génération, grand âge : « S'endormir pour la dernière fois » au-dessus de « Quitter le lit ».
@Mixin(InBedChatScreen.class)
public abstract class FinalSleepScreenMixin extends ChatScreen {
    private FinalSleepScreenMixin(String text) {
        super(text, false);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void mcavie$finalSleep(CallbackInfo ci) {
        if (RebirthClient.finalSleepOffered()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.mca_vie.final_sleep"), b -> RebirthClient.sleepForever())
                    .bounds(width / 2 - 100, height - 64, 200, 20).build());
        }
    }
}
