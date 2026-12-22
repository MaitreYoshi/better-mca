package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.block.TombstoneBlock;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = TombstoneBlock.Data.class, remap = false)
public abstract class TombstoneDataMixinEdit {
    @Inject(method = "beginEditing", at = @At("HEAD"), cancellable = true)
    private void mcavie$emptyBegin(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (!((TombstoneBlock.Data) (Object) this).hasEntity()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "finishEditing", at = @At("HEAD"), cancellable = true)
    private void mcavie$emptyFinish(ServerPlayer player, Optional<String> text, CallbackInfo ci) {
        if (!((TombstoneBlock.Data) (Object) this).hasEntity()) {
            ci.cancel();
        }
    }
}
