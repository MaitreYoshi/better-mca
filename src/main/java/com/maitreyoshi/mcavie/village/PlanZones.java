package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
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

    private record Zone(ServerWorld world, int villageId, long until) {
    }

    private PlanZones() {
    }

    public static Optional<Village> zone(ServerPlayerEntity player) {
        Zone zone = ZONES.get(player.getUuid());
        if (zone == null) {
            return Optional.empty();
        }
        ServerWorld world = player.getServerWorld();
        Optional<Village> village = zone.world != world || world.getTime() > zone.until ? Optional.empty()
                : VillageManager.get(world).getOrEmpty(zone.villageId).filter(v -> distance(v, player.getBlockPos()) <= EXTEND_RANGE);
        if (village.isEmpty()) {
            ZONES.remove(player.getUuid());
        }
        return village;
    }

    public static Optional<Village> around(ServerPlayerEntity player) {
        return zone(player).or(() -> VillageManager.get(player.getServerWorld()).findNearestVillage(player.getBlockPos(), Village.MERGE_MARGIN));
    }

    public static boolean extending(ServerPlayerEntity player, Village village) {
        return !village.isWithinBorder(player) || zone(player).filter(v -> v.getId() == village.getId()).isPresent();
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
            int d = distance(village, pos);
            if (d < bestDistance) {
                best = village;
                bestDistance = d;
            }
        }
        return bestDistance <= EXTEND_RANGE ? Optional.ofNullable(best) : Optional.empty();
    }

    public static boolean canFound(ServerWorld world, BlockPos pos) {
        return VillageManager.get(world).findNearestVillage(pos, Village.MERGE_MARGIN + FOUND_HALF).isEmpty();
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
        if (extend) {
            nearest(player).ifPresentOrElse(v -> ZONES.put(player.getUuid(), new Zone(world, v.getId(), world.getTime() + LIFETIME)),
                    () -> player.sendMessage(Text.translatable("gui.better_mca.plan.extend.none", EXTEND_RANGE), true));
        } else if (canFound(world, player.getBlockPos())) {
            ZONES.remove(player.getUuid());
            Village village = found(world, player.getBlockPos());
            player.sendMessage(Text.translatable("msg.better_mca.plan.founded", village.getName()), true);
        } else {
            player.sendMessage(Text.translatable("gui.better_mca.plan.found.near"), true);
        }
        new GetVillageRequest().receive(player);
    }

    private static Village found(ServerWorld world, BlockPos pos) {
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
        manager.markDirty();
        return village;
    }

    public static void forget(UUID player) {
        ZONES.remove(player);
    }

    public static void clear() {
        ZONES.clear();
    }
}
