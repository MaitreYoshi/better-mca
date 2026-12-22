package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public final class VillageNetwork {
    public static final ResourceLocation WITHDRAW = MCAVie.id("treasury_withdraw");
    public static final ResourceLocation CONFIG = MCAVie.id("village_config");
    public static final ResourceLocation DECREE = MCAVie.id("village_decree");
    public static final ResourceLocation DEPOSIT = MCAVie.id("treasury_deposit");
    public static final ResourceLocation NATURE = MCAVie.id("tax_nature");
    public static final ResourceLocation ORDER = MCAVie.id("market_order");
    public static final ResourceLocation COLLECT = MCAVie.id("market_collect");
    public static final ResourceLocation JUDGE = MCAVie.id("justice_judge");
    public static final ResourceLocation MAP_REQUEST = MCAVie.id("plan_map_request");
    public static final ResourceLocation MAP_DATA = MCAVie.id("plan_map_data");
    public static final ResourceLocation MAP_DRAW = MCAVie.id("plan_map_draw");
    public static final ResourceLocation MAP_DRAW_RESULT = MCAVie.id("plan_map_draw_result");
    public static final ResourceLocation MAP_EDIT = MCAVie.id("plan_map_edit");
    public static final ResourceLocation PLAN_NEARBY = MCAVie.id("plan_nearby");
    public static final ResourceLocation PLAN_ZONE = MCAVie.id("plan_zone");

    private VillageNetwork() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(WITHDRAW, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            int amount = buf.readInt();
            server.execute(() -> {
                VillageEconomy.withdraw(player, villageId, amount);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(DEPOSIT, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            int amount = buf.readInt();
            server.execute(() -> {
                VillageEconomy.deposit(player, villageId, amount);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(NATURE, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            int direction = buf.readInt();
            server.execute(() -> {
                VillageEconomy.changeNature(player, villageId, direction);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ORDER, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            String item = buf.readUtf(128);
            int lots = buf.readInt();
            server.execute(() -> {
                VillageMarket.order(player, villageId, item, lots);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(COLLECT, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            server.execute(() -> {
                VillageMarket.collect(player, villageId);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(JUDGE, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            java.util.UUID suspect = buf.readUUID();
            int verdict = buf.readInt();
            server.execute(() -> {
                VillageJustice.judge(player, villageId, suspect, verdict);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(DECREE, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            Decree decree = Decree.byIndex(buf.readInt());
            if (decree == null) {
                return;
            }
            server.execute(() -> {
                VillageDecrees.launch(player, villageId, decree);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MAP_REQUEST, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            int layer = buf.isReadable() ? buf.readInt() : TerrainMap.SURFACE;
            server.execute(() -> {
                if (!VillageConfig.get().terrainMap) {
                    return;
                }
                net.conczin.mca.server.world.data.VillageManager.get(player.serverLevel()).getOrEmpty(villageId).ifPresent(village -> {
                    TerrainMap.Data data = TerrainMap.request(player.serverLevel(), player.getUUID(), village, layer);
                    if (data == null) {
                        return;
                    }
                    FriendlyByteBuf out = PacketByteBufs.create();
                    out.writeInt(data.villageId());
                    out.writeInt(data.originX());
                    out.writeInt(data.originZ());
                    out.writeVarInt(data.size());
                    out.writeInt(data.layer());
                    out.writeVarInt(data.palette().length);
                    for (int raw : data.palette()) {
                        out.writeVarInt(raw);
                    }
                    for (int index : data.pixels()) {
                        out.writeVarInt(index);
                    }
                    out.writeByteArray(data.flags());
                    ServerPlayNetworking.send(player, MAP_DATA, out);
                });
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MAP_DRAW, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            boolean commit = buf.readBoolean();
            String type = buf.readUtf(64);
            int count = buf.readVarInt();
            if (count < 1 || count > MapBuildings.MAX_RECTS) {
                return;
            }
            java.util.List<MapBuildings.Rect> rects = new java.util.ArrayList<>();
            for (int i = 0; i < count; i++) {
                rects.add(new MapBuildings.Rect(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()));
            }
            int layer = buf.isReadable() ? buf.readInt() : TerrainMap.SURFACE;
            server.execute(() -> {
                MapBuildings.Result result = MapBuildings.draw(player, villageId, rects, commit, type, layer);
                FriendlyByteBuf out = PacketByteBufs.create();
                out.writeBoolean(result.ok());
                out.writeBoolean(result.committed());
                out.writeUtf(result.message());
                out.writeUtf(result.detected());
                out.writeVarInt(result.types().size());
                result.types().forEach(out::writeUtf);
                ServerPlayNetworking.send(player, MAP_DRAW_RESULT, out);
                if (result.committed()) {
                    new GetVillageRequest().handleServer(player);
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MAP_EDIT, (server, player, handler, buf, responseSender) -> {
            int villageId = buf.readInt();
            int buildingId = buf.readInt();
            boolean remove = buf.readBoolean();
            String type = buf.readUtf(64);
            server.execute(() -> {
                String message = MapBuildings.edit(player, villageId, buildingId, remove, type);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(message), true);
                TerrainMap.forget(player.serverLevel(), villageId);
                new GetVillageRequest().handleServer(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(PLAN_ZONE, (server, player, handler, buf, responseSender) -> {
            boolean extend = buf.readBoolean();
            server.execute(() -> PlanZones.open(player, extend));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PlanZones.forget(handler.player.getUUID()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeUtf(VillageConfig.get().toJson(), 1 << 20);
            sender.sendPacket(CONFIG, buf);
        });
    }
}
