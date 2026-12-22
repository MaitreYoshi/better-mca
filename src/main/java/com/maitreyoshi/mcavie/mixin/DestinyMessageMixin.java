package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.network.c2s.DestinyMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DestinyMessage.class, remap = false)
public abstract class DestinyMessageMixin {
    @Shadow
    private static boolean tryTeleportToDestination(ServerPlayer player, ServerLevel targetLevel, String location, BlockPos rawPos) {
        throw new AssertionError();
    }

    @Inject(method = "tryTeleportToDestination", at = @At("HEAD"), cancellable = true)
    private static void mcavie$onServerThread(ServerPlayer player, ServerLevel targetLevel, String location, BlockPos rawPos, CallbackInfoReturnable<Boolean> cir) {
        MinecraftServer server = player.level().getServer();
        if (server != null && !server.isSameThread()) {
            server.execute(() -> {
                if (!player.isRemoved()) {
                    tryTeleportToDestination(player, targetLevel, location, rawPos);
                }
            });
            cir.setReturnValue(true);
        }
    }
}
