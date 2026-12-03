package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.village.VillageNews;
import net.minecraft.network.chat.Component;

public final class VillageNewsClient {
    private VillageNewsClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VillageNews.PACKET, (client, handler, buf, responseSender) -> {
            int kind = buf.readVarInt();
            Component text = com.maitreyoshi.mcavie.compat.Nbt.readText(buf);
            client.execute(() -> client.gui.toastManager().addToast(new VillageNewsToast(kind, text)));
        });
    }
}
