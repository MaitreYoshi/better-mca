package com.maitreyoshi.mcavie.size.client;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;

public final class ExtraordinarySizeClient {
    private ExtraordinarySizeClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ExtraordinarySize.SYNC, (client, handler, buf, responseSender) -> {
            boolean on = buf.readBoolean();
            client.execute(() -> {
                ExtraordinarySize.setActive(on);
                if (client.level != null) {
                    ExtraordinarySize.refresh(client.level.entitiesForRendering());
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ExtraordinarySize.setActive(false));
    }

    public static boolean canChange() {
        Minecraft client = Minecraft.getInstance();
        return client.player != null && (client.player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER) || client.hasSingleplayerServer());
    }

    public static void request(boolean on) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(on);
        ClientPlayNetworking.send(ExtraordinarySize.SET, buf);
    }
}
