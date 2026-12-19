package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.entity.PlayerDimensions;
import net.conczin.mca.server.world.data.PlayerSaveData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = PlayerSaveData.class, remap = false)
public interface PlayerSaveDataSizeAccessor {
    @Accessor("dimensionsScale")
    void mcavie$setDimensionsScale(PlayerDimensions.Scale scale);
}
