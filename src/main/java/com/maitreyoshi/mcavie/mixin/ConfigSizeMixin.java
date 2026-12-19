package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.conczin.mca.CommonConfig;
import net.conczin.mca.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Config.class, remap = false)
public abstract class ConfigSizeMixin {
    @Inject(method = "getServerConfig", at = @At("RETURN"), cancellable = true)
    private static void mcavie$scalePlayerHitbox(CallbackInfoReturnable<CommonConfig> cir) {
        if (ExtraordinarySize.active()) {
            cir.setReturnValue(ExtraordinarySize.withPlayerHitbox(cir.getReturnValue()));
        }
    }
}
