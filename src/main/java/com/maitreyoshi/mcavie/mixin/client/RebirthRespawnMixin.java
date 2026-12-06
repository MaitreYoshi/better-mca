package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class RebirthRespawnMixin {
    @Inject(method = "requestRespawn", at = @At("HEAD"), cancellable = true)
    private void mcavie$chooseBody(CallbackInfo ci) {
        if (RebirthClient.interceptRespawn()) {
            ci.cancel();
        }
    }
}
