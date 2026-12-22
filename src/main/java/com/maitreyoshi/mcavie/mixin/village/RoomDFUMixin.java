package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.DrawnStructures;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.conczin.mca.server.world.data.RoomDFU", remap = false)
public abstract class RoomDFUMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private static void mcavie$drawnRooms(CompoundTag villageTag, CallbackInfoReturnable<?> cir) {
        if (villageTag != null && villageTag.contains("reputation")) {
            DrawnStructures.strip(villageTag);
        }
    }
}
