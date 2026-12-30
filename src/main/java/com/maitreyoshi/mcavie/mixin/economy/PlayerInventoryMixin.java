package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import com.maitreyoshi.mcavie.economy.PurseItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow @Final public Player player;

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void betterMca$intoPurse(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != -1 || player.level().isClientSide() || !Coins.isCoin(stack)) {
            return;
        }
        ItemStack purse = Coins.findPurse((Inventory) (Object) this);
        if (purse.isEmpty()) {
            return;
        }
        PurseItem.add(purse, Coins.value(stack));
        stack.setCount(0);
        cir.setReturnValue(true);
    }
}
