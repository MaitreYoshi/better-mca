package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.conczin.mca.entity.interaction.VillagerCommandHandler;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VillagerCommandHandler.class, remap = false)
public abstract class VillagerCommandHandlerMixin {
    @Inject(method = "payEmeralds", at = @At("HEAD"), cancellable = true)
    private void betterMca$payCoins(ServerPlayer player, int emeralds, CallbackInfo ci) {
        if (Coins.enabled()) {
            Coins.take(player, emeralds * Coins.SILVER_VALUE);
            ci.cancel();
        }
    }
}
