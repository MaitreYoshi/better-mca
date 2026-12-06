package com.maitreyoshi.mcavie.mixin.path;

import net.conczin.mca.entity.ai.navigation.MCAWalkNodeEvaluator;
import net.minecraft.entity.ai.pathing.PathNode;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MCAWalkNodeEvaluator.class, remap = false)
public abstract class McaClimbNodesMixin {
    @Inject(method = {"addClimbableNode", "addUpperFloorExits"}, at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimbNodes(PathNode[] successors, int count, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(count);
    }
}
