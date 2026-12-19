package com.maitreyoshi.mcavie.path;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RouteStore extends PersistentState {
    private static final String DATA_ID = "better_mca_routes";
    private final Map<UUID, Route> routes = new HashMap<>();

    record Route(long bed, List<BlockPos> points) {
    }

    static RouteStore get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager().getOrCreate(RouteStore::fromNbt, RouteStore::new, DATA_ID);
    }

    List<BlockPos> get(UUID villager, BlockPos bed) {
        Route route = routes.get(villager);
        if (route == null) {
            return null;
        }
        if (route.bed() != bed.asLong()) {
            routes.remove(villager);
            markDirty();
            return null;
        }
        return route.points();
    }

    void put(UUID villager, BlockPos bed, List<BlockPos> points) {
        routes.put(villager, new Route(bed.asLong(), List.copyOf(points)));
        markDirty();
    }

    void remove(UUID villager) {
        if (routes.remove(villager) != null) {
            markDirty();
        }
    }

    private static RouteStore fromNbt(NbtCompound nbt) {
        RouteStore store = new RouteStore();
        NbtList list = nbt.getList("routes", 10);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound c = list.getCompound(i);
            List<BlockPos> points = new ArrayList<>();
            for (long p : c.getLongArray("points")) {
                points.add(BlockPos.fromLong(p));
            }
            store.routes.put(c.getUuid("villager"), new Route(c.getLong("bed"), points));
        }
        return store;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        routes.forEach((villager, route) -> {
            NbtCompound c = new NbtCompound();
            c.putUuid("villager", villager);
            c.putLong("bed", route.bed());
            c.putLongArray("points", route.points().stream().mapToLong(BlockPos::asLong).toArray());
            list.add(c);
        });
        nbt.put("routes", list);
        return nbt;
    }
}
