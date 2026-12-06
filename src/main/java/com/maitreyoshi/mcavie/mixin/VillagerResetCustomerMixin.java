package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.village.VillageMarketExtras;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerResetCustomerMixin {
    @Inject(method = "stopTrading", at = @At("HEAD"))
    private void mcavie$clearMarketOffer(CallbackInfo ci) {
        VillageMarketExtras.clearRare((Villager) (Object) this);
    }
}
