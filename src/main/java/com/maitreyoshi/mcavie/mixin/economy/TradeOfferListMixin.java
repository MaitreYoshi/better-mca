package com.maitreyoshi.mcavie.mixin.economy;

import com.maitreyoshi.mcavie.economy.Coins;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.village.TradeOfferList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TradeOfferList.class)
public abstract class TradeOfferListMixin {
    @Inject(method = "fromPacket", at = @At("HEAD"))
    private static void betterMca$readStart(PacketByteBuf buf, CallbackInfoReturnable<TradeOfferList> cir) {
        Coins.READING_PACKET.set(true);
    }

    @Inject(method = "fromPacket", at = @At("RETURN"))
    private static void betterMca$readEnd(PacketByteBuf buf, CallbackInfoReturnable<TradeOfferList> cir) {
        Coins.READING_PACKET.set(false);
    }
}
