package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.conczin.mca.entity.interaction.gifts.GiftPredicate;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = GiftPredicate.class, remap = false)
public abstract class GiftPredicateMixin {
    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;count(Lnet/minecraft/item/Item;)I", remap = true), require = 0)
    private static int betterMca$countMoney(PlayerInventory inventory, Item item) {
        if (item == Items.EMERALD && Coins.enabled()) {
            return (int) Math.min(Integer.MAX_VALUE, Coins.total(inventory) / Coins.SILVER_VALUE + inventory.count(Items.EMERALD));
        }
        return inventory.count(item);
    }
}
