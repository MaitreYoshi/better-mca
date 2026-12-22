package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class PlanZones {
    public static final int EXTEND_RANGE = 128;
    private static final int FOUND_HALF = 24;
    private static final long LIFETIME = 24000;
    private static final Map<UUID, Zone> ZONES = new HashMap<>();

    private record Zone(ServerLevel world, int villageId, long until) {
    }

    private PlanZones() {
    }

    public static Optional<Village> zone(ServerPlayer player) {
        Zone zone = ZONES.get(player.getUUID());
        if (zone == null) {
            return Optional.empty();
        }
        ServerLevel world = player.serverLevel();
        Optional<Village> village = zone.world != world || world.getGameTime() > zone.until ? Optional.empty()
                : VillageManager.get(world).getOrEmpty(zone.villageId).filter(v -> distance(v, player.blockPosition()) <= EXTEND_RANGE);
        if (village.isEmpty()) {
            ZONES.remove(player.getUUID());
        }
        return village;
    }

    public static Optional<Village> around(ServerPlayer player) {
        return zone(player).or(() -> VillageManager.get(player.serverLevel()).findNearestVillage(player.blockPosition(), Village.MERGE_MARGIN));
    }

    public static boolean extending(ServerPlayer player, Village village) {
        return !village.isWithinBorder(player) || zone(player).filter(v -> v.getId() == village.getId()).isPresent();
    }

    public static int distance(Village village, BlockPos pos) {
        BoundingBox box = village.getBox();
        int dx = Math.max(0, Math.max(box.minX() - pos.getX(), pos.getX() - box.maxX()));
        int dz = Math.max(0, Math.max(box.minZ() - pos.getZ(), pos.getZ() - box.maxZ()));
        return (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
    }

    public static Optional<Village> nearest(ServerPlayer player) {
        BlockPos pos = player.blockPosition();
        Village best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Village village : VillageManager.get(player.serverLevel())) {
            int d = distance(village, pos);
            if (d < bestDistance) {
                best = village;
                bestDistance = d;
            }
        }
        return bestDistance <= EXTEND_RANGE ? Optional.ofNullable(best) : Optional.empty();
    }

    public static boolean canFound(ServerLevel world, BlockPos pos) {
        return VillageManager.get(world).findNearestVillage(pos, Village.MERGE_MARGIN + FOUND_HALF).isEmpty();
    }

    public static void sendNearby(ServerPlayer player) {
        Optional<Village> village = nearest(player);
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(village.isPresent());
        buf.writeUtf(village.map(Village::getName).orElse(""));
        buf.writeVarInt(village.map(v -> distance(v, player.blockPosition())).orElse(0));
        buf.writeVarInt(EXTEND_RANGE);
        buf.writeBoolean(canFound(player.serverLevel(), player.blockPosition()));
        ServerPlayNetworking.send(player, VillageNetwork.PLAN_NEARBY, buf);
    }

    public static void open(ServerPlayer player, boolean extend) {
        ServerLevel world = player.serverLevel();
        if (extend) {
            nearest(player).ifPresentOrElse(v -> ZONES.put(player.getUUID(), new Zone(world, v.getId(), world.getGameTime() + LIFETIME)),
                    () -> player.displayClientMessage(Component.translatable("gui.better_mca.plan.extend.none", EXTEND_RANGE), true));
        } else if (canFound(world, player.blockPosition())) {
            ZONES.remove(player.getUUID());
            Village village = found(world, player.blockPosition());
            player.displayClientMessage(Component.translatable("msg.better_mca.plan.founded", village.getName()), true);
        } else {
            player.displayClientMessage(Component.translatable("gui.better_mca.plan.found.near"), true);
        }
        new GetVillageRequest().handleServer(player);
    }

    private static Village found(ServerLevel world, BlockPos pos) {
        VillageManager manager = VillageManager.get(world);
        VillageManagerAccessor access = (VillageManagerAccessor) manager;
        int id = access.mcavie$getLastVillageId();
        while (manager.getOrEmpty(id).isPresent()) {
            id++;
        }
        access.mcavie$setLastVillageId(id + 1);
        Village village = new Village(id, world);
        VillageState.of(village).founded = new int[]{pos.getX() - FOUND_HALF, pos.getY() - 8, pos.getZ() - FOUND_HALF,
                pos.getX() + FOUND_HALF, pos.getY() + 8, pos.getZ() + FOUND_HALF};
        village.calculateDimensions();
        access.mcavie$getVillages().put(id, village);
        manager.setDirty();
        return village;
    }

    public static void forget(UUID player) {
        ZONES.remove(player);
    }

    public static void clear() {
        ZONES.clear();
    }
}
