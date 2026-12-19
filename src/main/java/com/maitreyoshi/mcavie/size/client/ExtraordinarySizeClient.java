package com.maitreyoshi.mcavie.size.client;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

public final class ExtraordinarySizeClient {
    private ExtraordinarySizeClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ExtraordinarySize.SYNC, (client, handler, buf, responseSender) -> {
            boolean on = buf.readBoolean();
            client.execute(() -> {
                ExtraordinarySize.setActive(on);
                if (client.world != null) {
                    ExtraordinarySize.refresh(client.world.getEntities());
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ExtraordinarySize.setActive(false));
    }

    public static boolean canChange() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && (client.player.hasPermissionLevel(2) || client.isIntegratedServerRunning());
    }

    public static void request(boolean on) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(on);
        ClientPlayNetworking.send(ExtraordinarySize.SET, buf);
    }
}
