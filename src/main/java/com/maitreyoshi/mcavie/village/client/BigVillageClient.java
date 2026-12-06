package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.village.BigVillage;
import net.conczin.mca.network.s2c.GetVillageResponse;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

public final class BigVillageClient {
    private static final Map<Integer, byte[][]> PARTS = new HashMap<>();

    private BigVillageClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BigVillage.PART, (client, handler, buf, sender) -> {
            int id = buf.readInt();
            int index = buf.readInt();
            int count = buf.readInt();
            byte[] part = buf.readByteArray();
            client.execute(() -> {
                if (count <= 0 || count > 64 || index < 0 || index >= count) {
                    return;
                }
                PARTS.keySet().removeIf(other -> other != id);
                byte[][] parts = PARTS.computeIfAbsent(id, k -> new byte[count][]);
                if (parts.length != count) {
                    PARTS.remove(id);
                    return;
                }
                parts[index] = part;
                for (byte[] p : parts) {
                    if (p == null) {
                        return;
                    }
                }
                PARTS.remove(id);
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                for (byte[] p : parts) {
                    all.writeBytes(p);
                }
                try {
                    GetVillageResponse message = BigVillage.read(all.toByteArray());
                    if (client.player != null) {
                        message.handle(client.player);
                    }
                } catch (Exception e) {
                    MCAVie.LOGGER.error("Better MCA: village data could not be read", e);
                }
            });
        });
    }
}
