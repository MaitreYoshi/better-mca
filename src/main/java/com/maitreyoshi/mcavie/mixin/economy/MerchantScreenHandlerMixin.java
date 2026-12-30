package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.village.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MerchantScreenHandler.class)
public abstract class MerchantScreenHandlerMixin {
    @Shadow @Final private Merchant merchant;

    @Inject(method = "autofill", at = @At("HEAD"))
    private void betterMca$makeChange(int slot, ItemStack stack, CallbackInfo ci) {
        PlayerEntity customer = merchant.getCustomer();
        if (customer instanceof ServerPlayerEntity player && !stack.isEmpty() && Coins.isCoin(stack)) {
            if (Coins.prepare(player, stack.getItem(), stack.getCount())) {
                player.currentScreenHandler.sendContentUpdates();
            }
        }
    }
}
