package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MerchantOffer.class)
public abstract class TradeOfferListMixin {
    @Inject(method = "createFromStream", at = @At("HEAD"))
    private static void betterMca$readStart(RegistryFriendlyByteBuf buf, CallbackInfoReturnable<MerchantOffer> cir) {
        Coins.READING_PACKET.set(true);
    }

    @Inject(method = "createFromStream", at = @At("RETURN"))
    private static void betterMca$readEnd(RegistryFriendlyByteBuf buf, CallbackInfoReturnable<MerchantOffer> cir) {
        Coins.READING_PACKET.set(false);
    }
}
