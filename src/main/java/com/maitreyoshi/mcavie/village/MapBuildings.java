package com.maitreyoshi.mcavie.village;

import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class MapBuildings {
    public static final int MAX_RECTS = 16;
    public static final int MAX_EXTENT = 128;

    public record Rect(int x0, int z0, int x1, int z1) {
        public Rect {
            int ax = Math.min(x0, x1), bx = Math.max(x0, x1), az = Math.min(z0, z1), bz = Math.max(z0, z1);
            x0 = ax;
            x1 = bx;
            z0 = az;
            z1 = bz;
        }

        boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    public record Result(boolean ok, boolean committed, String message, String detected, List<String> types) {
        static Result fail(String message) {
            return new Result(false, false, message, "", List.of());
        }
    }

    private MapBuildings() {
    }

    public static Result draw(ServerPlayer player, int villageId, List<Rect> rects, boolean commit, String type, int layer) {
        ServerLevel world = player.level();
        VillageManager manager = VillageManager.get(world);
        Optional<Village> village = manager.getOrEmpty(villageId);
        if (village.isEmpty()) {
            return Result.fail("msg.better_mca.map.village_gone");
        }
        if (rects.isEmpty() || rects.size() > MAX_RECTS) {
            return Result.fail("msg.better_mca.map.invalid");
        }
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Rect r : rects) {
            minX = Math.min(minX, r.x0);
            minZ = Math.min(minZ, r.z0);
            maxX = Math.max(maxX, r.x1);
            maxZ = Math.max(maxZ, r.z1);
        }
        if (maxX - minX >= MAX_EXTENT || maxZ - minZ >= MAX_EXTENT) {
            return Result.fail("msg.better_mca.map.too_big");
        }
        int reach = village.get().getBox().getMaxBlockCount() + (PlanZones.extending(player, village.get()) ? PlanZones.EXTEND_RANGE : Village.MERGE_MARGIN);
        int cx = (minX + maxX) / 2 - village.get().getCenter().getX();
        int cz = (minZ + maxZ) / 2 - village.get().getCenter().getZ();
        if (Math.abs(cx) > reach || Math.abs(cz) > reach) {
            return Result.fail("msg.better_mca.map.far");
        }
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                if (!world.hasChunk(x, z)) {
                    return Result.fail("msg.better_mca.map.unloaded");
                }
            }
        }

        List<int[]> parts = new ArrayList<>();
        for (Rect r : rects) {
            parts.add(new int[]{r.x0, r.z0, r.x1, r.z1});
        }
        if (!connected(parts)) {
            return Result.fail("msg.better_mca.map.invalid");
        }
        int[] shape = BuildingShape.flatten(parts);
        Building candidate = new Building(new BlockPos((minX + maxX) / 2, world.getMaxY(), (minZ + maxZ) / 2));
        BuildingShape.set(candidate, shape);
        BuildingShape.setLayer(candidate, layer);
        Building.validationResult scanned = ((BuildingShape.Holder) candidate).mcavie$scanShape(world);
        if (scanned != Building.validationResult.SUCCESS) {
            return Result.fail(scanned == Building.validationResult.TOO_SMALL ? "msg.better_mca.map.no_inside"
                    : scanned == Building.validationResult.INVALID_TYPE ? "msg.better_mca.map.no_type"
                    : "blueprint.scan." + scanned.name().toLowerCase(java.util.Locale.ENGLISH));
        }
        for (Village other : manager) {
            if (other.getId() != villageId && other.getBuildings().values().stream().anyMatch(b -> !b.getBuildingType().grouped()
                    && BuildingShape.contains(shape, b.getCenter().getX(), b.getCenter().getZ()))) {
                return Result.fail("msg.better_mca.map.other_village");
            }
        }
        String detected = candidate.getType();
        List<String> types = validTypes(candidate, detected);
        if (!commit) {
            return new Result(true, false, "", detected, types);
        }
        if (!chosenValid(type, types)) {
            return Result.fail("msg.better_mca.force.missing");
        }
        List<Integer> replaced = new ArrayList<>();
        for (Building b : village.get().getBuildings().values()) {
            if (b.getBuildingType().grouped()) {
                continue;
            }
            BlockPos c = b.getCenter();
            BlockPos src = b.getSourceBlock();
            if (BuildingShape.contains(shape, c.getX(), c.getZ()) || BuildingShape.contains(shape, src.getX(), src.getZ())) {
                replaced.add(b.getId());
            }
        }
        for (int id : replaced) {
            village.get().removeRoom(id);
        }
        com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor ids = (com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor) manager;
        int id = ids.mcavie$getLastBuildingId();
        ids.mcavie$setLastBuildingId(id + 1);
        candidate.setId(id);
        apply(candidate, type);
        DrawnStructures.register(village.get(), candidate);
        for (int old : replaced) {
            remove(manager, village.get(), old, true);
        }
        village.get().calculateDimensions();
        village.get().markDirty();
        manager.setDirty();
        TerrainMap.forget(world, villageId);
        return new Result(true, true, "blueprint.scan.success", detected, types);
    }

    public static String edit(ServerPlayer player, int villageId, int buildingId, boolean remove, String type) {
        VillageManager manager = VillageManager.get(player.level());
        Optional<Village> village = manager.getOrEmpty(villageId);
        Optional<Building> building = village.flatMap(v -> v.getBuilding(buildingId));
        if (building.isEmpty()) {
            return village.isEmpty() ? "msg.better_mca.map.village_gone" : "msg.better_mca.map.building_gone";
        }
        if (remove) {
            village.get().removeRoom(buildingId);
            manager.setDirty();
            return "msg.better_mca.map.removed";
        }
        Building b = building.get();
        if (b.getBuildingType().grouped()) {
            return "msg.better_mca.force.missing";
        }
        if (!apply(b, type)) {
            return "msg.better_mca.force.missing";
        }
        manager.setDirty();
        return "msg.better_mca.map.retyped";
    }

    private static void remove(VillageManager manager, Village village, int id, boolean whole) {
        Building b = village.getBuilding(id).orElse(null);
        if (b == null) {
            return;
        }
        if (village.getStructure(b.getStructureId()).isPresent() && (whole || village.isMainRoom(b) || BuildingShape.of(b) != null)) {
            manager.removeStructure(village, b.getStructureId());
        } else {
            village.removeRoom(id);
        }
    }

    public static final String HOUSE = "house";
    public static final String BIG_HOUSE = "big_house";

    static boolean chosenValid(String chosen, List<String> valid) {
        return valid.contains(chosen) || HOUSE.equals(chosen) && valid.contains(BIG_HOUSE);
    }

    static boolean apply(Building b, String chosen) {
        String previous = b.getType();
        boolean previousForced = b.isTypeForced();
        b.setTypeForced(false);
        b.determineType();
        String auto = b.getType();
        if (chosen.equals(auto) || HOUSE.equals(chosen) && BIG_HOUSE.equals(auto)) {
            return true;
        }
        String target = chosen;
        BuildingType big = BuildingTypes.getInstance().getServerBuildingTypes().get(BIG_HOUSE);
        if (HOUSE.equals(chosen) && big != null && Prestige.hasRequiredBlocks(big, b)) {
            target = BIG_HOUSE;
        }
        BuildingType bt = BuildingTypes.getInstance().getServerBuildingTypes().get(target);
        if (bt == null || bt.grouped() || !Prestige.hasRequiredBlocks(bt, b)) {
            b.setType(previous);
            b.setTypeForced(previousForced);
            return false;
        }
        b.setTypeForced(true);
        b.setType(target);
        return true;
    }

    static List<String> validTypes(Building building, String detected) {
        List<BuildingType> types = new ArrayList<>(BuildingTypes.getInstance().getServerBuildingTypes().values());
        types.sort(Comparator.comparingInt(BuildingType::priority).reversed());
        List<String> out = new ArrayList<>();
        out.add(detected);
        for (BuildingType bt : types) {
            if (!bt.grouped() && !bt.name().equals(detected) && !bt.name().equals("blocked") && Prestige.hasRequiredBlocks(bt, building)) {
                out.add(bt.name());
            }
        }
        return out;
    }

    private static boolean connected(List<int[]> parts) {
        List<int[]> reached = new ArrayList<>();
        List<int[]> left = new ArrayList<>(parts);
        reached.add(left.remove(0));
        boolean grew = true;
        while (grew && !left.isEmpty()) {
            grew = false;
            for (int i = 0; i < left.size(); i++) {
                if (BuildingShape.joinsAny(reached, left.get(i))) {
                    reached.add(left.remove(i));
                    grew = true;
                    break;
                }
            }
        }
        return left.isEmpty();
    }
}
