package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.mixin.village.VillageAccessor;
import com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.conczin.mca.util.BlockBoxExtended;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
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
    private static int nextId = -2;

    private record Zone(ServerLevel world, Village village, boolean pending, long until) {
    }

    private PlanZones() {
    }

    public static Optional<Village> zone(ServerPlayer player) {
        Zone zone = ZONES.get(player.getUUID());
        if (zone == null) {
            return Optional.empty();
        }
        ServerLevel world = player.serverLevel();
        if (zone.world != world || world.getGameTime() > zone.until
                || (!zone.pending && VillageManager.get(world).getOrEmpty(zone.village.getId()).isEmpty())) {
            ZONES.remove(player.getUUID());
            return Optional.empty();
        }
        return Optional.of(zone.village);
    }

    public static Optional<Village> resolve(ServerPlayer player, int villageId) {
        Optional<Village> village = VillageManager.get(player.serverLevel()).getOrEmpty(villageId);
        return village.isPresent() ? village : zone(player).filter(v -> v.getId() == villageId);
    }

    public static boolean isPending(ServerPlayer player, Village village) {
        Zone zone = ZONES.get(player.getUUID());
        return zone != null && zone.pending && zone.village == village;
    }

    public static boolean extending(ServerPlayer player, Village village) {
        Zone zone = ZONES.get(player.getUUID());
        return zone != null && !zone.pending && zone.village.getId() == village.getId();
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
            if (village.getBuildings().isEmpty()) {
                continue;
            }
            int d = distance(village, pos);
            if (d < bestDistance) {
                best = village;
                bestDistance = d;
            }
        }
        return bestDistance <= EXTEND_RANGE ? Optional.ofNullable(best) : Optional.empty();
    }

    public static boolean canFound(ServerLevel world, BlockPos pos) {
        return VillageManager.get(world).findNearestVillage(pos, Village.MERGE_MARGIN).isEmpty();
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
        long until = world.getGameTime() + LIFETIME;
        if (extend) {
            nearest(player).ifPresent(v -> ZONES.put(player.getUUID(), new Zone(world, v, false, until)));
        } else if (canFound(world, player.blockPosition())) {
            BlockPos pos = player.blockPosition();
            Village village = new Village(nextId--, world);
            ((VillageAccessor) village).mcavie$setBox(new BlockBoxExtended(pos.getX() - FOUND_HALF, pos.getY() - 8, pos.getZ() - FOUND_HALF,
                    pos.getX() + FOUND_HALF, pos.getY() + 8, pos.getZ() + FOUND_HALF));
            ZONES.put(player.getUUID(), new Zone(world, village, true, until));
        }
        new GetVillageRequest().handleServer(player);
    }

    public static Village found(ServerPlayer player) {
        ServerLevel world = player.serverLevel();
        VillageManager manager = VillageManager.get(world);
        VillageManagerAccessor access = (VillageManagerAccessor) manager;
        int id = access.mcavie$getLastVillageId() + 1;
        while (manager.getOrEmpty(id).isPresent()) {
            id++;
        }
        access.mcavie$setLastVillageId(id);
        Village village = new Village(id, world);
        access.mcavie$getVillages().put(id, village);
        manager.setDirty();
        ZONES.put(player.getUUID(), new Zone(world, village, false, world.getGameTime() + LIFETIME));
        return village;
    }

    public static void forget(UUID player) {
        ZONES.remove(player);
    }

    public static void clear() {
        ZONES.clear();
    }
}
