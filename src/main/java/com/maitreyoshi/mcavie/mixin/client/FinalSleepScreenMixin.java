package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SleepingChatScreen.class)
public abstract class FinalSleepScreenMixin extends ChatScreen {
    private FinalSleepScreenMixin(String text) {
        super(text);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void mcavie$finalSleep(CallbackInfo ci) {
        if (RebirthClient.finalSleepOffered()) {
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.better_mca.final_sleep"), b -> RebirthClient.sleepForever())
                    .dimensions(width / 2 - 100, height - 64, 200, 20).build());
        }
    }
}
