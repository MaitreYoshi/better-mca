package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.mixin.village.VillageAccessor;
import com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.conczin.mca.util.BlockBoxExtended;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;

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

    private record Zone(ServerWorld world, Village village, boolean pending, long until) {
    }

    private PlanZones() {
    }

    public static Optional<Village> zone(ServerPlayerEntity player) {
        Zone zone = ZONES.get(player.getUuid());
        if (zone == null) {
            return Optional.empty();
        }
        ServerWorld world = player.getServerWorld();
        if (zone.world != world || world.getTime() > zone.until
                || (!zone.pending && VillageManager.get(world).getOrEmpty(zone.village.getId()).isEmpty())) {
            ZONES.remove(player.getUuid());
            return Optional.empty();
        }
        return Optional.of(zone.village);
    }

    public static Optional<Village> resolve(ServerPlayerEntity player, int villageId) {
        Optional<Village> village = VillageManager.get(player.getServerWorld()).getOrEmpty(villageId);
        return village.isPresent() ? village : zone(player).filter(v -> v.getId() == villageId);
    }

    public static boolean isPending(ServerPlayerEntity player, Village village) {
        Zone zone = ZONES.get(player.getUuid());
        return zone != null && zone.pending && zone.village == village;
    }

    public static boolean extending(ServerPlayerEntity player, Village village) {
        Zone zone = ZONES.get(player.getUuid());
        return zone != null && !zone.pending && zone.village.getId() == village.getId();
    }

    public static int distance(Village village, BlockPos pos) {
        BlockBox box = village.getBox();
        int dx = Math.max(0, Math.max(box.getMinX() - pos.getX(), pos.getX() - box.getMaxX()));
        int dz = Math.max(0, Math.max(box.getMinZ() - pos.getZ(), pos.getZ() - box.getMaxZ()));
        return (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
    }

    public static Optional<Village> nearest(ServerPlayerEntity player) {
        BlockPos pos = player.getBlockPos();
        Village best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Village village : VillageManager.get(player.getServerWorld())) {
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

    public static boolean canFound(ServerWorld world, BlockPos pos) {
        return VillageManager.get(world).findNearestVillage(pos, Village.MERGE_MARGIN).isEmpty();
    }

    public static void sendNearby(ServerPlayerEntity player) {
        Optional<Village> village = nearest(player);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(village.isPresent());
        buf.writeString(village.map(Village::getName).orElse(""));
        buf.writeVarInt(village.map(v -> distance(v, player.getBlockPos())).orElse(0));
        buf.writeVarInt(EXTEND_RANGE);
        buf.writeBoolean(canFound(player.getServerWorld(), player.getBlockPos()));
        ServerPlayNetworking.send(player, VillageNetwork.PLAN_NEARBY, buf);
    }

    public static void open(ServerPlayerEntity player, boolean extend) {
        ServerWorld world = player.getServerWorld();
        long until = world.getTime() + LIFETIME;
        if (extend) {
            nearest(player).ifPresent(v -> ZONES.put(player.getUuid(), new Zone(world, v, false, until)));
        } else if (canFound(world, player.getBlockPos())) {
            BlockPos pos = player.getBlockPos();
            Village village = new Village(nextId--, world);
            ((VillageAccessor) village).mcavie$setBox(new BlockBoxExtended(pos.getX() - FOUND_HALF, pos.getY() - 8, pos.getZ() - FOUND_HALF,
                    pos.getX() + FOUND_HALF, pos.getY() + 8, pos.getZ() + FOUND_HALF));
            ZONES.put(player.getUuid(), new Zone(world, village, true, until));
        }
        new GetVillageRequest().receive(player);
    }

    public static Village found(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        VillageManager manager = VillageManager.get(world);
        VillageManagerAccessor access = (VillageManagerAccessor) manager;
        int id = access.mcavie$getLastVillageId() + 1;
        while (manager.getOrEmpty(id).isPresent()) {
            id++;
        }
        access.mcavie$setLastVillageId(id);
        Village village = new Village(id, world);
        access.mcavie$getVillages().put(id, village);
        manager.markDirty();
        ZONES.put(player.getUuid(), new Zone(world, village, false, world.getTime() + LIFETIME));
        return village;
    }

    public static void forget(UUID player) {
        ZONES.remove(player);
    }

    public static void clear() {
        ZONES.clear();
    }
}
