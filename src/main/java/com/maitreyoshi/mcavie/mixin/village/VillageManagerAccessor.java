package com.maitreyoshi.mcavie.mixin.village;

import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(value = VillageManager.class, remap = false)
public interface VillageManagerAccessor {
    @Accessor("villages")
    Map<Integer, Village> mcavie$getVillages();

    @Accessor("lastVillageId")
    int mcavie$getLastVillageId();

    @Accessor("lastVillageId")
    void mcavie$setLastVillageId(int id);

    @Accessor("lastBuildingId")
    int mcavie$getLastBuildingId();

    @Accessor("lastBuildingId")
    void mcavie$setLastBuildingId(int id);
}
