package com.maitreyoshi.mcavie.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(targets = "net.conczin.mca.network.NbtDataMessage$Data", remap = false)
public abstract class NbtDataMessageMixin {
    @ModifyConstant(method = "readObject", constant = @Constant(longValue = 2097152L))
    private long mcavie$sizeLimit(long limit) {
        return 64L * 1024 * 1024;
    }
}
