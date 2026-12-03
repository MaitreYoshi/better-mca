package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.BuildingShape;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Un bâtiment dessiné sur la carte possède sa zone : MCA ne lance plus son inondation dedans (elle recréerait une autre forme). */
@Mixin(value = VillageManager.class, remap = false)
public abstract class VillageManagerMixin {
    @Shadow
    @Final
    private ServerLevel world;

    @Inject(method = "processBuilding(Lnet/minecraft/core/BlockPos;ZZLjava/lang/String;)Lnet/conczin/mca/server/world/data/Building$validationResult;", at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$drawnBuildings(BlockPos pos, boolean enforce, boolean strictScan, String forcedType, CallbackInfoReturnable<Building.validationResult> cir) {
        Optional<Village> village = ((VillageManager) (Object) this).findNearestVillage(pos, Village.MERGE_MARGIN);
        if (village.isEmpty()) {
            return;
        }
        Identifier blockId = BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock());
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (bt.grouped() && bt.matchesBlock(blockId)) {
                return;
            }
        }
        List<Building> drawn = new ArrayList<>();
        for (Building b : village.get().getBuildings().values()) {
            if (BuildingShape.of(b) != null && b.containsPos(pos)) {
                drawn.add(b);
            }
        }
        if (drawn.isEmpty()) {
            return;
        }
        for (Building b : drawn) {
            if (forcedType != null) {
                b.setTypeForced(true);
                b.setType(forcedType);
            }
            if ((enforce || forcedType != null || world.getGameTime() - b.getLastScan() > Building.SCAN_COOLDOWN) && b.validateBuilding(world, java.util.Set.of()) != Building.validationResult.SUCCESS) {
                village.get().removeBuilding(b.getId());
            }
        }
        ((VillageManager) (Object) this).setDirty();
        cir.setReturnValue(Building.validationResult.SUCCESS);
    }
}
