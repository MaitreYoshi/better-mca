package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.village.VillageNetwork;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class PlanMapClient {
    private PlanMapClient() {
    }

    public static final class MapTexture {
        final int villageId;
        final int originX;
        final int originZ;
        final int size;
        private NativeImageBackedTexture texture;
        Identifier id;

        final int layer;

        MapTexture(int villageId, int originX, int originZ, int size, int layer, int[] palette, int[] pixels, byte[] flags) {
            this.villageId = villageId;
            this.originX = originX;
            this.originZ = originZ;
            this.size = size;
            this.layer = layer;
            BlockState[] states = new BlockState[palette.length];
            for (int i = 1; i < palette.length; i++) {
                states[i] = Block.STATE_IDS.get(palette[i]);
            }
            int[] colors = BlockMapColors.render(size, states, pixels, flags);
            texture = new NativeImageBackedTexture(size, size, false);
            for (int i = 0; i < size * size; i++) {
                texture.getImage().setColor(i % size, i / size, colors[i]);
            }
            texture.upload();
            id = MinecraftClient.getInstance().getTextureManager().registerDynamicTexture("better_mca_plan_map", texture);
        }

        void close() {
            if (id != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
                id = null;
                texture = null;
            }
        }
    }

    private static MapTexture cached;

    static MapTexture takeCached(int villageId, int layer) {
        if (cached == null || cached.villageId != villageId || cached.layer != layer) {
            return null;
        }
        MapTexture map = cached;
        cached = null;
        return map;
    }

    static void keepCached(MapTexture map) {
        if (cached != null && cached != map) {
            cached.close();
        }
        cached = map;
    }

    public static void clearCache() {
        if (cached != null) {
            cached.close();
            cached = null;
        }
    }

    public static void register() {
        com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(PlanMapClient::clearCache));
        ClientPlayNetworking.registerGlobalReceiver(VillageNetwork.PLAN_NEARBY, (client, handler, buf, sender) -> {
            boolean found = buf.readBoolean();
            String name = buf.readString();
            int distance = buf.readVarInt();
            int range = buf.readVarInt();
            boolean canFound = buf.readBoolean();
            client.execute(() -> PlanScreen.setNearby(found, name, distance, range, canFound));
        });
        ClientPlayNetworking.registerGlobalReceiver(VillageNetwork.MAP_DATA, (client, handler, buf, sender) -> {
            int villageId = buf.readInt();
            int originX = buf.readInt();
            int originZ = buf.readInt();
            int size = buf.readVarInt();
            int layer = buf.readInt();
            if (size <= 0 || size > 1024) {
                return;
            }
            int count = buf.readVarInt();
            if (count <= 0 || count > 1 << 16) {
                return;
            }
            int[] palette = new int[count];
            for (int i = 0; i < count; i++) {
                palette[i] = buf.readVarInt();
            }
            int[] pixels = new int[size * size];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = buf.readVarInt();
            }
            byte[] flags = buf.readByteArray(size * size);
            if (flags.length != pixels.length) {
                return;
            }
            client.execute(() -> {
                if (client.currentScreen instanceof PlanScreen screen) {
                    screen.receiveMap(new MapTexture(villageId, originX, originZ, size, layer, palette, pixels, flags));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(VillageNetwork.MAP_DRAW_RESULT, (client, handler, buf, sender) -> {
            boolean ok = buf.readBoolean();
            boolean committed = buf.readBoolean();
            String message = buf.readString();
            String detected = buf.readString();
            int count = Math.min(buf.readVarInt(), 64);
            List<String> types = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                types.add(buf.readString());
            }
            client.execute(() -> {
                if (client.currentScreen instanceof PlanScreen screen) {
                    screen.receiveDraw(ok, committed, message, detected, types);
                }
            });
        });
    }
}
