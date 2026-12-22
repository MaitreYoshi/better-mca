package com.maitreyoshi.mcavie.mixin.village;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.maitreyoshi.mcavie.village.BuildingShape;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import com.maitreyoshi.mcavie.village.DrawnStructures;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.List;

@Mixin(value = VillageManager.class, remap = false)
public abstract class VillageManagerMixin {
    @Shadow
    @Final
    private ServerLevel world;
    @Shadow
    @Final
    private java.util.Map<Integer, Village> villages;
    @Shadow
    private int lastVillageId;

    @ModifyExpressionValue(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;)V", remap = true,
            at = @At(value = "INVOKE", target = "Lnet/conczin/mca/server/world/data/Village;hasRegisteredSites()Z", ordinal = 0, remap = false))
    private boolean mcavie$keepFoundedOnLoad(boolean sites, @Local Village village) {
        return sites || VillageState.of(village).founded != null;
    }

    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;)V", at = @At("TAIL"), remap = true)
    private void mcavie$freeVillageId(ServerLevel world, net.minecraft.nbt.CompoundTag nbt, CallbackInfo ci) {
        for (int id : villages.keySet()) {
            lastVillageId = Math.max(lastVillageId, id + 1);
        }
        if (com.maitreyoshi.mcavie.village.DrawnStructures.convertedOnLoad) {
            com.maitreyoshi.mcavie.village.DrawnStructures.convertedOnLoad = false;
            ((net.minecraft.world.level.saveddata.SavedData) (Object) this).setDirty();
        }
    }

    @WrapOperation(method = {"cleanupOrFinalizeVillage", "removeStructure"},
            at = @At(value = "INVOKE", target = "Lnet/conczin/mca/server/world/data/VillageManager;removeVillage(I)Z"))
    private boolean mcavie$keepFounded(VillageManager manager, int id, Operation<Boolean> original) {
        if (manager.getOrEmpty(id).filter(v -> VillageState.of(v).founded != null).isPresent()) {
            manager.getOrEmpty(id).ifPresent(Village::calculateDimensions);
            return false;
        }
        return original.call(manager, id);
    }

    @Inject(method = "processBuilding(Lnet/minecraft/core/BlockPos;)Lnet/conczin/mca/server/world/data/Building$validationResult;", at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$drawnBuildings(BlockPos pos, CallbackInfoReturnable<Building.validationResult> cir) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock());
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (bt.grouped() && bt.matchesBlock(blockId)) {
                return;
            }
        }
        if (DrawnStructures.rescanAt((VillageManager) (Object) this, world, pos, false) != null) {
            cir.setReturnValue(Building.validationResult.SUCCESS);
        }
    }

    @Inject(method = "fullScanFloorIds", at = @At("RETURN"), cancellable = true)
    private static void mcavie$skipDrawn(Village village, CallbackInfoReturnable<Map<Integer, List<Integer>>> cir) {
        if (village == null) {
            return;
        }
        java.util.Set<Integer> drawn = DrawnStructures.drawnStructureIds(village);
        if (drawn.isEmpty()) {
            return;
        }
        Map<Integer, List<Integer>> floors = new java.util.LinkedHashMap<>(cir.getReturnValue());
        floors.keySet().removeAll(drawn);
        cir.setReturnValue(java.util.Collections.unmodifiableMap(floors));
    }

    @Inject(method = "fullScan", at = @At("RETURN"))
    private void mcavie$fullScan(Village village, CallbackInfoReturnable<Building.validationResult> cir) {
        if (village != null) {
            DrawnStructures.rescan((VillageManager) (Object) this, world, village,
                    village.getBuildings().values().stream().filter(b -> BuildingShape.of(b) != null).toList(), true);
        }
    }
}
