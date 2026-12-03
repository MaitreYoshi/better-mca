package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.BuildingShape;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.BuildingScanResult;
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

    @Shadow
    private static BuildingScanResult failedRoom(Building.validationResult result, BlockPos pos, Village village) {
        throw new AssertionError();
    }

    /** Bloc signalé dans un bâtiment dessiné : on recompte sa forme au lieu de détecter une nouvelle structure. */
    @Inject(method = "processBuilding(Lnet/minecraft/core/BlockPos;)Lnet/conczin/mca/server/world/data/Building$validationResult;", at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$drawnBuildings(BlockPos pos, CallbackInfoReturnable<Building.validationResult> cir) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock());
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (bt.grouped() && bt.matchesBlock(blockId)) {
                return;
            }
        }
        if (mcavie$rescanDrawn(pos, false) != null) {
            cir.setReturnValue(Building.validationResult.SUCCESS);
        }
    }

    @Inject(method = "analyzeBuildingAddition(Lnet/minecraft/core/BlockPos;Z)Lnet/conczin/mca/server/world/data/BuildingScanResult;", at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$drawnAddition(BlockPos pos, boolean reportedSource, CallbackInfoReturnable<BuildingScanResult> cir) {
        Village village = mcavie$rescanDrawn(pos, true);
        if (village != null) {
            cir.setReturnValue(failedRoom(Building.validationResult.IDENTICAL, pos, village));
        }
    }

    /** La mise à jour complète de MCA ne parcourt que ses structures. */
    @Inject(method = "fullScan", at = @At("RETURN"))
    private void mcavie$fullScan(Village village, CallbackInfoReturnable<Building.validationResult> cir) {
        if (village != null) {
            mcavie$rescan(village, village.getBuildings().values().stream().filter(b -> BuildingShape.of(b) != null).toList(), true);
        }
    }

    /** Village du bâtiment dessiné qui contient ce point (recompté au besoin), sinon null. */
    @Unique
    private Village mcavie$rescanDrawn(BlockPos pos, boolean enforce) {
        Optional<Village> village = ((VillageManager) (Object) this).findNearestVillage(pos, 64);
        if (village.isEmpty()) {
            return null;
        }
        List<Building> drawn = new ArrayList<>();
        for (Building b : village.get().getBuildings().values()) {
            if (BuildingShape.of(b) != null && b.containsPos(pos)) {
                drawn.add(b);
            }
        }
        if (drawn.isEmpty()) {
            return null;
        }
        mcavie$rescan(village.get(), drawn, enforce);
        return village.get();
    }

    @Unique
    private void mcavie$rescan(Village village, List<Building> drawn, boolean enforce) {
        for (Building b : drawn) {
            if ((enforce || world.getGameTime() - b.getLastScan() > Building.SCAN_COOLDOWN)
                    && ((BuildingShape.Holder) b).mcavie$scanShape(world) != Building.validationResult.SUCCESS) {
                village.removeBuilding(b.getId());
            }
        }
        if (!drawn.isEmpty()) {
            village.calculateDimensions();
            ((VillageManager) (Object) this).setDirty();
        }
    }
}
