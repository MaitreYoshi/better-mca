package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.network.c2s.DestinyMessage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Destin MCA : la recherche du village tourne sur un autre fil, mais le téléport (tickets de chunk,
// point d'apparition) doit se faire sur le fil du serveur, sinon le monde peut se bloquer.
@Mixin(value = DestinyMessage.class, remap = false)
public abstract class DestinyMessageMixin {
    @Shadow
    private void handleBlockPos(ServerPlayerEntity player, BlockPos pos) {
    }

    @Inject(method = "handleBlockPos", at = @At("HEAD"), cancellable = true)
    private void mcavie$onServerThread(ServerPlayerEntity player, BlockPos pos, CallbackInfo ci) {
        MinecraftServer server = player.getServer();
        if (server != null && !server.isOnThread()) {
            server.execute(() -> {
                if (!player.isRemoved()) {
                    handleBlockPos(player, pos);
                }
            });
            ci.cancel();
        }
    }
}
