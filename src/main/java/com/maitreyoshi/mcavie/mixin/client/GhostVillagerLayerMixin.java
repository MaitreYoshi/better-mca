package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.GhostRenderer;
import net.conczin.mca.client.render.layer.VillagerLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VillagerLayer.class, remap = false)
public abstract class GhostVillagerLayerMixin {
    @Inject(method = "isTranslucent", at = @At("HEAD"), cancellable = true)
    private void mcavie$ghost(CallbackInfoReturnable<Boolean> cir) {
        if (GhostRenderer.active) {
            cir.setReturnValue(true);
        }
    }
}
