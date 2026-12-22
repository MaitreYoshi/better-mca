package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.conczin.mca.Config;
import net.conczin.mca.entity.VillagerLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VillagerLike.class, remap = false)
public interface VillagerLikeSizeMixin {
    @Inject(method = "getPhysicalHorizontalScaleFactor", at = @At("RETURN"), cancellable = true)
    private void mcavie$uncapWidth(CallbackInfoReturnable<Float> cir) {
        VillagerLike<?> self = (VillagerLike<?>) this;
        if (ExtraordinarySize.active() && self.getGenetics() != null && !Config.getInstance().useSquidwardModels) {
            cir.setReturnValue(self.getVisualHorizontalScaleFactor());
        }
    }

    @Inject(method = "getPhysicalVerticalScaleFactor", at = @At("RETURN"), cancellable = true)
    private void mcavie$uncapHeight(CallbackInfoReturnable<Float> cir) {
        if (ExtraordinarySize.active()) {
            cir.setReturnValue(((VillagerLike<?>) this).getVisualVerticalScaleFactor());
        }
    }
}
