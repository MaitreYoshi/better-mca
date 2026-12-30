package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.village.TradeOffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TradeOffer.class)
public abstract class TradeOfferMixin {
    @Shadow @Final @Mutable private ItemStack firstBuyItem;
    @Shadow @Final @Mutable private ItemStack secondBuyItem;
    @Shadow @Final @Mutable private ItemStack sellItem;
    @Shadow private int specialPrice;
    @Shadow private int demandBonus;
    @Shadow private float priceMultiplier;

    @Inject(method = "getAdjustedFirstBuyItem", at = @At("HEAD"), cancellable = true)
    private void betterMca$goldPrice(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<ItemStack> cir) {
        if (Coins.GOLD != null && firstBuyItem.isOf(Coins.GOLD)) {
            int count = firstBuyItem.getCount();
            int extra = Math.max(0, (int) Math.floor(count * demandBonus * priceMultiplier));
            ItemStack adjusted = firstBuyItem.copy();
            adjusted.setCount(Math.max(1, Math.min(64, count + extra + specialPrice / 10)));
            cir.setReturnValue(adjusted);
        }
        if (Coins.BRONZE != null && firstBuyItem.isOf(Coins.BRONZE)) {
            int count = firstBuyItem.getCount();
            int extra = Math.max(0, (int) Math.floor(count * demandBonus * priceMultiplier));
            ItemStack adjusted = firstBuyItem.copy();
            adjusted.setCount(Math.max(1, Math.min(64, count + extra + specialPrice * 10)));
            cir.setReturnValue(adjusted);
        }
    }

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void betterMca$coins(CallbackInfo ci) {
        if (Coins.SILVER == null || Coins.READING_PACKET.get() || !Coins.enabled()) {
            return;
        }
        if (Coins.isCoin(sellItem)) {
            return;
        }
        boolean single = secondBuyItem == null || secondBuyItem.isEmpty();
        if (betterMca$emerald(firstBuyItem)) {
            int count = firstBuyItem.getCount();
            if (count >= 10 && (single || count % 10 == 0)) {
                firstBuyItem = new ItemStack(Coins.GOLD, count / 10);
                if (count % 10 > 0) {
                    secondBuyItem = new ItemStack(Coins.SILVER, count % 10);
                }
            } else if (single && count <= 2) {
                firstBuyItem = new ItemStack(Coins.BRONZE, betterMca$bronze(count));
            } else if (single) {
                firstBuyItem = new ItemStack(Coins.SILVER, count - 1);
                secondBuyItem = new ItemStack(Coins.BRONZE, 6 + java.util.concurrent.ThreadLocalRandom.current().nextInt(9));
            } else {
                firstBuyItem = new ItemStack(Coins.SILVER, count);
            }
        }
        if (betterMca$emerald(secondBuyItem)) {
            secondBuyItem = new ItemStack(Coins.SILVER, secondBuyItem.getCount());
        }
        if (betterMca$emerald(sellItem)) {
            int count = sellItem.getCount();
            sellItem = count >= 10 && count % 10 == 0 ? new ItemStack(Coins.GOLD, count / 10)
                    : count <= 2 ? new ItemStack(Coins.BRONZE, betterMca$bronze(count)) : new ItemStack(Coins.SILVER, count);
        }
    }

    private static int betterMca$bronze(int emeralds) {
        return Math.max(1, Math.min(64, Math.round(emeralds * 10 * (0.7F + 0.5F * java.util.concurrent.ThreadLocalRandom.current().nextFloat()))));
    }

    private static boolean betterMca$emerald(ItemStack stack) {
        return stack != null && stack.isOf(Items.EMERALD) && !stack.hasNbt();
    }
}
