package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.size.ExtraSizeHolder;
import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.entity.ai.Genetics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Genetics.class, remap = false)
public abstract class GeneticsSizeMixin {
    @Shadow
    @Final
    private VillagerLike<?> entity;

    @Shadow
    public abstract float getGene(Genetics.GeneType type);

    @Inject(method = "getVerticalScaleFactor", at = @At("RETURN"), cancellable = true)
    private void mcavie$extraordinaryHeight(CallbackInfoReturnable<Float> cir) {
        if (ExtraordinarySize.active()) {
            cir.setReturnValue(ExtraordinarySize.scale(getGene(Genetics.SIZE)));
        }
    }

    @Inject(method = "getHorizontalScaleFactor", at = @At("RETURN"), cancellable = true)
    private void mcavie$extraordinaryWidth(CallbackInfoReturnable<Float> cir) {
        if (ExtraordinarySize.active()) {
            cir.setReturnValue(ExtraordinarySize.scale(getGene(Genetics.WIDTH)));
        }
    }

    @Inject(method = "combine(Lnet/conczin/mca/entity/ai/Genetics;Lnet/conczin/mca/entity/ai/Genetics;)V", at = @At("TAIL"))
    private void mcavie$inheritExtraSize(Genetics mother, Genetics father, CallbackInfo ci) {
        if (ExtraordinarySize.active() && entity instanceof ExtraSizeHolder holder) {
            holder.mcavie$markBornExtraSized();
        }
    }
}
