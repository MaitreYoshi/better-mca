package com.maitreyoshi.mcavie.mixin.village;

import net.conczin.mca.server.world.data.Structure;
import net.conczin.mca.server.world.data.StructureFloor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(value = Structure.class, remap = false)
public interface StructureAccessor {
    @Accessor("floors")
    Map<Integer, StructureFloor> mcavie$floors();

    @Invoker("recomputeBoundsFromFloors")
    void mcavie$recomputeBounds();
}
