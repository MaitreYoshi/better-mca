package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.BuildingQuality;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * MCA 1.21.1 moved the room scan's "air" traversal test from Building.validateBuilding into
 * StructureConnector.isPassageCell (used by BuildingRoomScanner.roomPassageDecision). Blocks that
 * BuildingQuality.isPassable accepts (air, climbables, stairs, trapdoors) count as air there.
 */
@Mixin(targets = "net.conczin.mca.server.world.data.StructureConnector", remap = false)
public abstract class StructureConnectorMixin {
    @Redirect(method = "isPassageCell", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z", remap = true))
    private static boolean mcavie$passable(BlockState state) {
        return BuildingQuality.isPassable(state);
    }
}
