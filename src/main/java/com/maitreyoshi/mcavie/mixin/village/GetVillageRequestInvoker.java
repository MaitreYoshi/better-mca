package com.maitreyoshi.mcavie.mixin.village;

import net.conczin.mca.network.c2s.GetVillageRequest;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = GetVillageRequest.class, remap = false)
public interface GetVillageRequestInvoker {
    @Invoker("sendResponse")
    static void mcavie$sendResponse(ServerPlayer player) {
        throw new AssertionError();
    }
}
