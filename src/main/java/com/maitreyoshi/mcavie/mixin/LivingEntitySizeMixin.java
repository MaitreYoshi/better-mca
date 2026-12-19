package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.size.ExtraSizeHolder;
import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.conczin.mca.entity.VillagerLike;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySizeMixin {
    @Unique
    private boolean mcavie$sizeApplied;

    @Inject(method = "tick", at = @At("HEAD"))
    private void mcavie$applyExtraSize(CallbackInfo ci) {
        if (!((Object) this instanceof VillagerLike<?>)) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        boolean on = ExtraordinarySize.active();
        if (!self.level().isClientSide() && this instanceof ExtraSizeHolder holder && holder.mcavie$syncExtraSize(on, self.getRandom())) {
            self.refreshDimensions();
        }
        if (on != mcavie$sizeApplied || (on && self.tickCount % 20 == 0)) {
            mcavie$sizeApplied = on;
            self.refreshDimensions();
        }
    }
}
