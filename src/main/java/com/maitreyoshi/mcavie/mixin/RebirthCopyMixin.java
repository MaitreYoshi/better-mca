package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class RebirthCopyMixin {
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void mcavie$rebirthInventory(ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
        Rebirth.onCopy((ServerPlayer) (Object) this, oldPlayer, alive);
    }
}
