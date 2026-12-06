package com.maitreyoshi.mcavie.mixin.path;

import net.conczin.mca.entity.ai.navigation.MCAGroundPathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MCAGroundPathNavigation.class, remap = false)
public abstract class McaClimbNavigationMixin {
    @Inject(method = "getClimbContext", at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimb(CallbackInfoReturnable<Object> cir) {
        cir.setReturnValue(null);
    }
}
