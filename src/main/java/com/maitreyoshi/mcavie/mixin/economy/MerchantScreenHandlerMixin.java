package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MerchantMenu.class)
public abstract class MerchantScreenHandlerMixin {
    @Shadow @Final private Merchant trader;

    @Inject(method = "moveFromInventoryToPaymentSlot", at = @At("HEAD"))
    private void betterMca$makeChange(int slot, ItemCost cost, CallbackInfo ci) {
        Player customer = trader.getTradingPlayer();
        if (customer instanceof ServerPlayer player && cost != null && Coins.isCoin(cost.itemStack())) {
            if (Coins.prepare(player, cost.item().value(), cost.count())) {
                player.containerMenu.broadcastChanges();
            }
        }
    }
}
