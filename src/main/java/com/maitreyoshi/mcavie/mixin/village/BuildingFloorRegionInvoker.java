package com.maitreyoshi.mcavie.mixin.village;

import net.conczin.mca.server.world.data.BuildingFloorRegion;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;

@Mixin(value = BuildingFloorRegion.class, remap = false)
public interface BuildingFloorRegionInvoker {
    @Invoker("fromFootprint")
    static BuildingFloorRegion mcavie$fromFootprint(int anchorY, Collection<BlockPos> cells) {
        throw new AssertionError();
    }
}
