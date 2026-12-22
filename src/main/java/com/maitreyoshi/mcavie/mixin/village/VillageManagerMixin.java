package com.maitreyoshi.mcavie.mixin.village;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.maitreyoshi.mcavie.village.BuildingShape;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Mixin(value = VillageManager.class, remap = false)
public abstract class VillageManagerMixin {
    @Shadow
    @Final
    private ServerWorld world;
    @Shadow
    @Final
    private java.util.Map<Integer, Village> villages;
    @Shadow
    private int lastVillageId;

    @ModifyExpressionValue(method = "<init>(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/nbt/NbtCompound;)V", remap = true,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;isEmpty()Z", ordinal = 0, remap = false))
    private boolean mcavie$keepFoundedOnLoad(boolean empty, @Local Village village) {
        return empty && VillageState.of(village).founded == null;
    }

    @Inject(method = "<init>(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/nbt/NbtCompound;)V", at = @At("TAIL"), remap = true)
    private void mcavie$freeVillageId(ServerWorld world, net.minecraft.nbt.NbtCompound nbt, CallbackInfo ci) {
        for (int id : villages.keySet()) {
            lastVillageId = Math.max(lastVillageId, id + 1);
        }
    }

    @ModifyExpressionValue(method = "processBuilding(Lnet/minecraft/util/math/BlockPos;ZZLjava/lang/String;)Lnet/conczin/mca/server/world/data/Building$validationResult;", remap = true,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;isEmpty()Z", ordinal = 0, remap = false))
    private boolean mcavie$keepFounded(boolean empty, @Local Village village) {
        return empty && VillageState.of(village).founded == null;
    }

    @Inject(method = "processBuilding(Lnet/minecraft/util/math/BlockPos;ZZ)Lnet/conczin/mca/server/world/data/Building$validationResult;", at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$drawnBuildings(BlockPos pos, boolean enforce, boolean strictScan, CallbackInfoReturnable<Building.validationResult> cir) {
        Optional<Village> village = ((VillageManager) (Object) this).findNearestVillage(pos, Village.MERGE_MARGIN);
        if (village.isEmpty()) {
            return;
        }
        Identifier blockId = Registries.BLOCK.getId(world.getBlockState(pos).getBlock());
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
            if ((enforce || world.getTime() - b.getLastScan() > Building.SCAN_COOLDOWN) && b.validateBuilding(world, java.util.Set.of()) != Building.validationResult.SUCCESS) {
                village.get().removeBuilding(b.getId());
            }
        }
        ((VillageManager) (Object) this).markDirty();
        cir.setReturnValue(Building.validationResult.SUCCESS);
    }
}
