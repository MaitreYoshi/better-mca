package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.village.VillageNews;
import net.minecraft.text.Text;

public final class VillageNewsClient {
    private VillageNewsClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VillageNews.PACKET, (client, handler, buf, responseSender) -> {
            int kind = buf.readVarInt();
            Text text = buf.readText();
            client.execute(() -> client.getToastManager().add(new VillageNewsToast(kind, text)));
        });
    }
}
