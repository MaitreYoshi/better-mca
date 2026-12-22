package com.maitreyoshi.mcavie.mixin.path;

import net.conczin.mca.entity.ai.navigation.MCAWalkNodeEvaluator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MCAWalkNodeEvaluator.class, remap = false)
public abstract class McaClimbNodesMixin {
    @Inject(method = "addUpperFloorExits", at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaFloorExits(Node[] successors, int count, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(count);
    }

    @Inject(method = "addClimbableNode", at = @At("HEAD"), cancellable = true)
    private void mcavie$noMcaClimbNodes(Node[] successors, int count, Node node, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(count);
    }
}
