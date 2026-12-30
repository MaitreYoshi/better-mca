package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.conczin.mca.entity.interaction.gifts.GiftPredicate;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = GiftPredicate.class, remap = false)
public abstract class GiftPredicateMixin {
    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;countItem(Lnet/minecraft/world/item/Item;)I", remap = true), require = 0)
    private static int betterMca$countMoney(Inventory inventory, Item item) {
        if (item == Items.EMERALD && Coins.enabled()) {
            return (int) Math.min(Integer.MAX_VALUE, Coins.total(inventory) / Coins.SILVER_VALUE + inventory.countItem(Items.EMERALD));
        }
        return inventory.countItem(item);
    }
}
