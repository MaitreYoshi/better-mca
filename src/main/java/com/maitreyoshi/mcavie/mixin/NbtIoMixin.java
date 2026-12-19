package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.LegacyData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;

@Mixin(NbtIo.class)
public abstract class NbtIoMixin {
    @Inject(method = "read(Ljava/io/DataInput;Lnet/minecraft/nbt/NbtAccounter;)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private static void mcavie$renameOldMod(DataInput input, NbtAccounter tracker, CallbackInfoReturnable<CompoundTag> cir) {
        LegacyData.rename(cir.getReturnValue());
    }
}
