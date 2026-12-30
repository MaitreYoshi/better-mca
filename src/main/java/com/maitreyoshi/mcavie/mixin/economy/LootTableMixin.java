package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.inventory.Inventory;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LootTable.class)
public abstract class LootTableMixin {
    @Shadow @Final Identifier randomSequenceId;

    @Inject(method = "supplyInventory", at = @At("TAIL"))
    private void betterMca$villageCoins(Inventory inventory, LootContextParameterSet parameters, long seed, CallbackInfo ci) {
        if (randomSequenceId != null && randomSequenceId.getPath().startsWith("chests/village/")) {
            Coins.replaceEmeralds(inventory);
        }
    }
}
