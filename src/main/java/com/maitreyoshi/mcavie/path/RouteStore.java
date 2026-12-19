package com.maitreyoshi.mcavie.path;

import com.maitreyoshi.mcavie.compat.Nbt;
import com.maitreyoshi.mcavie.compat.Saved;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RouteStore extends SavedData {
    private static final String DATA_ID = "better_mca_routes";
    private final Map<UUID, Route> routes = new HashMap<>();

    record Route(long bed, List<BlockPos> points) {
    }

    static RouteStore get(ServerLevel world) {
        return Saved.get(world.getServer().overworld(), RouteStore::fromNbt, RouteStore::new, RouteStore::save, DATA_ID);
    }

    List<BlockPos> get(UUID villager, BlockPos bed) {
        Route route = routes.get(villager);
        if (route == null) {
            return null;
        }
        if (route.bed() != bed.asLong()) {
            routes.remove(villager);
            setDirty();
            return null;
        }
        return route.points();
    }

    void put(UUID villager, BlockPos bed, List<BlockPos> points) {
        routes.put(villager, new Route(bed.asLong(), List.copyOf(points)));
        setDirty();
    }

    void remove(UUID villager) {
        if (routes.remove(villager) != null) {
            setDirty();
        }
    }

    private static RouteStore fromNbt(CompoundTag nbt) {
        RouteStore store = new RouteStore();
        ListTag list = nbt.getListOrEmpty("routes");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompoundOrEmpty(i);
            UUID villager = Nbt.getUUID(c, "villager");
            if (villager == null) {
                continue;
            }
            List<BlockPos> points = new ArrayList<>();
            for (long p : c.getLongArray("points").orElse(new long[0])) {
                points.add(BlockPos.of(p));
            }
            store.routes.put(villager, new Route(c.getLongOr("bed", 0L), points));
        }
        return store;
    }

    private CompoundTag save(CompoundTag nbt) {
        ListTag list = new ListTag();
        routes.forEach((villager, route) -> {
            CompoundTag c = new CompoundTag();
            Nbt.putUUID(c, "villager", villager);
            c.putLong("bed", route.bed());
            c.putLongArray("points", route.points().stream().mapToLong(BlockPos::asLong).toArray());
            list.add(c);
        });
        nbt.put("routes", list);
        return nbt;
    }
}
