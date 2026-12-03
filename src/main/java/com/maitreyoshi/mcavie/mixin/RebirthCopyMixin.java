package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
public abstract class RebirthCopyMixin {
    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void mcavie$rebirthInventory(ServerPlayerEntity oldPlayer, boolean alive, CallbackInfo ci) {
        Rebirth.onCopy((ServerPlayerEntity) (Object) this, oldPlayer, alive);
    }
}
