package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.PlayerAges;
import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
public abstract class RebirthCopyMixin {
    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void mcavie$rebirthInventory(ServerPlayerEntity oldPlayer, boolean alive, CallbackInfo ci) {
        Rebirth.onCopy((ServerPlayerEntity) (Object) this, oldPlayer, alive);
    }

    @ModifyArg(method = "onDeath", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/packet/s2c/play/DeathMessageS2CPacket;<init>(ILnet/minecraft/text/Text;)V"), index = 1)
    private Text mcavie$oldAgeDeathScreen(Text message) {
        Text reason = PlayerAges.deathScreenReason((ServerPlayerEntity) (Object) this);
        return reason != null ? reason : message;
    }
}
