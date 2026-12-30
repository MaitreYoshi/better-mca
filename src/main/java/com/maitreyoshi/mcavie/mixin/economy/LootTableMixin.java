package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(LootTable.class)
public abstract class LootTableMixin {
    @Shadow @Final private Optional<ResourceLocation> randomSequence;

    @Inject(method = "fill", at = @At("TAIL"))
    private void betterMca$villageCoins(Container inventory, LootParams parameters, long seed, CallbackInfo ci) {
        if (randomSequence.map(id -> id.getPath().startsWith("chests/village/")).orElse(false)) {
            Coins.replaceEmeralds(inventory);
        }
    }
}
