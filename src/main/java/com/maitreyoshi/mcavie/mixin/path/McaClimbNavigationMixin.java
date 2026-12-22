package com.maitreyoshi.mcavie.mixin.path;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.conczin.mca.entity.ai.navigation.ClimbTraversal", remap = false)
public abstract class McaClimbNavigationMixin {
    @Inject(method = {"hasPathContext", "ownsMovement", "isDescendingScaffolding"}, at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimb(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "followPath", at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimbFollow(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = {"tick", "holdPosition"}, at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimbMotion(CallbackInfo ci) {
        ci.cancel();
    }
}
