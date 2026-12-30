package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(MerchantOffer.class)
public abstract class TradeOfferMixin {
    @Shadow @Final @Mutable private ItemCost baseCostA;
    @Shadow @Final @Mutable private Optional<ItemCost> costB;
    @Shadow @Final @Mutable private ItemStack result;
    @Shadow private int specialPriceDiff;
    @Shadow private int demand;
    @Shadow @Final private float priceMultiplier;

    @Inject(method = "getModifiedCostCount", at = @At("HEAD"), cancellable = true)
    private void betterMca$goldPrice(ItemCost cost, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (Coins.GOLD != null && cost.item().value() == Coins.GOLD) {
            int count = cost.count();
            int extra = Math.max(0, (int) Math.floor(count * demand * priceMultiplier));
            cir.setReturnValue(Math.max(1, Math.min(64, count + extra + specialPriceDiff / 10)));
        }
        if (Coins.BRONZE != null && cost.item().value() == Coins.BRONZE) {
            int count = cost.count();
            int extra = Math.max(0, (int) Math.floor(count * demand * priceMultiplier));
            cir.setReturnValue(Math.max(1, Math.min(64, count + extra + specialPriceDiff * 10)));
        }
    }

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void betterMca$coins(CallbackInfo ci) {
        if (Coins.SILVER == null || Coins.READING_PACKET.get() || !Coins.enabled()) {
            return;
        }
        if (Coins.isCoin(result)) {
            return;
        }
        boolean single = costB == null || costB.isEmpty();
        if (betterMca$emerald(baseCostA)) {
            int count = baseCostA.count();
            if (count >= 10 && (single || count % 10 == 0)) {
                baseCostA = new ItemCost(Coins.GOLD, count / 10);
                if (count % 10 > 0) {
                    costB = Optional.of(new ItemCost(Coins.SILVER, count % 10));
                }
            } else if (single && count <= 2) {
                baseCostA = new ItemCost(Coins.BRONZE, betterMca$bronze(count));
            } else if (single) {
                baseCostA = new ItemCost(Coins.SILVER, count - 1);
                costB = Optional.of(new ItemCost(Coins.BRONZE, 6 + java.util.concurrent.ThreadLocalRandom.current().nextInt(9)));
            } else {
                baseCostA = new ItemCost(Coins.SILVER, count);
            }
        }
        if (costB != null && costB.isPresent() && betterMca$emerald(costB.get())) {
            costB = Optional.of(new ItemCost(Coins.SILVER, costB.get().count()));
        }
        if (result != null && result.is(Items.EMERALD) && result.getComponentsPatch().isEmpty()) {
            int count = result.getCount();
            result = count >= 10 && count % 10 == 0 ? new ItemStack(Coins.GOLD, count / 10)
                    : count <= 2 ? new ItemStack(Coins.BRONZE, betterMca$bronze(count)) : new ItemStack(Coins.SILVER, count);
        }
    }

    private static int betterMca$bronze(int emeralds) {
        return Math.max(1, Math.min(64, Math.round(emeralds * 10 * (0.7F + 0.5F * java.util.concurrent.ThreadLocalRandom.current().nextFloat()))));
    }

    private static boolean betterMca$emerald(ItemCost cost) {
        return cost != null && cost.item().value().equals(Items.EMERALD) && DataComponentExactPredicate.EMPTY.equals(cost.components());
    }
}
