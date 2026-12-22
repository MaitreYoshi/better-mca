package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.mixin.village.StructureAccessor;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.FloorGeometry;
import net.conczin.mca.server.world.data.Structure;
import net.conczin.mca.server.world.data.StructureFloor;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class DrawnStructures {
    public static final String PENDING = "pendingDrawn";
    private static final String SHAPE = "better_mca_shape";
    private static final int FLOOR = 0;

    private DrawnStructures() {
    }

    public static boolean isDrawn(Village village, int structureId) {
        return village.getBuildings().values().stream().anyMatch(b -> b.getStructureId() == structureId && BuildingShape.of(b) != null);
    }

    private static List<FloorGeometry.Cell> cells(Building room) {
        int ceiling = Math.max(room.getFloorY() + 1, room.getPos1().getY());
        List<FloorGeometry.Cell> cells = new ArrayList<>();
        for (BlockPos feet : room.getFloorCells()) {
            cells.add(new FloorGeometry.Cell(feet, Math.max(feet.getY() + 1, ceiling)));
        }
        return cells;
    }

    public static void register(Village village, Building room) {
        room.setStructureId(room.getId());
        room.setFloorId(FLOOR);
        FloorGeometry geometry = new FloorGeometry(cells(room), Map.of());
        Structure structure = new Structure(room.getId(), room.getSourceBlock(), List.of(new StructureFloor(FLOOR, 0, room.getFloorY(), geometry)));
        village.registerStructure(structure, room);
    }

    public static void sync(Village village, Building room) {
        Structure structure = village.getStructures().get(room.getStructureId());
        if (structure == null) {
            return;
        }
        Map<Integer, StructureFloor> floors = ((StructureAccessor) (Object) structure).mcavie$floors();
        StructureFloor old = floors.get(room.getFloorId());
        int number = old == null ? 0 : old.floorNumber();
        floors.put(room.getFloorId(), new StructureFloor(room.getFloorId(), number, room.getFloorY(), new FloorGeometry(cells(room), Map.of())));
        ((StructureAccessor) (Object) structure).mcavie$recomputeBounds();
    }

    private static final long SCAN_COOLDOWN = 4800L;

    public static Village rescanAt(VillageManager manager, ServerLevel world, BlockPos pos, boolean enforce) {
        Optional<Village> village = manager.findNearestVillage(pos, 64);
        if (village.isEmpty()) {
            return null;
        }
        List<Building> drawn = new ArrayList<>();
        for (Building b : village.get().getBuildings().values()) {
            if (BuildingShape.of(b) != null && b.containsPos(pos)) {
                drawn.add(b);
            }
        }
        if (drawn.isEmpty()) {
            return null;
        }
        rescan(manager, world, village.get(), drawn, enforce);
        return village.get();
    }

    public static void rescan(VillageManager manager, ServerLevel world, Village village, List<Building> drawn, boolean enforce) {
        boolean changed = false;
        for (Building b : drawn) {
            BuildingShape.Holder h = (BuildingShape.Holder) b;
            if (!enforce && world.getGameTime() - h.mcavie$getLastScan() <= SCAN_COOLDOWN) {
                continue;
            }
            changed = true;
            if (h.mcavie$scanShape(world) == Building.validationResult.SUCCESS) {
                sync(village, b);
            } else {
                manager.removeStructure(village, b.getStructureId());
            }
        }
        if (changed) {
            village.calculateDimensions();
            village.markDirty();
            manager.setDirty();
        }
    }

    public static void strip(CompoundTag villageTag) {
        if (!villageTag.getList("buildings").isPresent()) {
            return;
        }
        boolean current = villageTag.contains("buildingDataVersion");
        Map<Integer, Structure> structures = current ? structures(villageTag) : Map.of();
        ListTag buildings = villageTag.getListOrEmpty("buildings");
        ListTag kept = new ListTag();
        ListTag moved = new ListTag();
        Set<Integer> dropped = new HashSet<>();
        for (Tag t : buildings) {
            CompoundTag room = (CompoundTag) t;
            boolean drawn = room.getIntArray(SHAPE).isPresent();
            if (drawn && (!current || !valid(room, structures))) {
                moved.add(room);
                if (current && room.getIntOr("structureId", 0) == room.getIntOr("id", 0)) {
                    dropped.add(room.getIntOr("id", 0));
                }
            } else {
                kept.add(room);
            }
        }
        if (moved.isEmpty()) {
            return;
        }
        villageTag.put("buildings", kept);
        if (!dropped.isEmpty()) {
            villageTag.put("structures", without(villageTag.getListOrEmpty("structures"), "id", dropped));
            villageTag.put("logicalBuildings", without(villageTag.getListOrEmpty("logicalBuildings"), "id", dropped));
        }
        CompoundTag state = villageTag.getCompoundOrEmpty(VillageState.NBT_KEY);
        ListTag pending = state.getListOrEmpty(PENDING);
        pending.addAll(moved);
        state.put(PENDING, pending);
        villageTag.put(VillageState.NBT_KEY, state);
        MCAVie.LOGGER.info("Village {} : {} bâtiment(s) dessiné(s) à convertir en structures MCA", villageTag.getIntOr("id", 0), moved.size());
    }

    private static Map<Integer, Structure> structures(CompoundTag villageTag) {
        Map<Integer, Structure> out = new HashMap<>();
        for (Tag t : villageTag.getListOrEmpty("structures")) {
            try {
                Structure s = new Structure((CompoundTag) t);
                out.put(s.getId(), s);
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    private static boolean valid(CompoundTag roomTag, Map<Integer, Structure> structures) {
        try {
            Building room = new Building(roomTag);
            Structure s = structures.get(room.getStructureId());
            StructureFloor floor = s == null ? null : s.getFloor(room.getFloorId()).orElse(null);
            if (floor == null || room.getFloorCells().isEmpty()) {
                return false;
            }
            Set<BlockPos> feet = new HashSet<>();
            floor.geometry().cells().forEach(c -> feet.add(c.feet()));
            return feet.containsAll(room.getFloorCells());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static ListTag without(ListTag list, String key, Set<Integer> ids) {
        ListTag out = new ListTag();
        for (Tag t : list) {
            if (!ids.contains(((CompoundTag) t).getInt(key))) {
                out.add(t);
            }
        }
        return out;
    }

    public static boolean convertedOnLoad;

    public static void restore(Village village, VillageState state) {
        if (state.pendingDrawn.isEmpty()) {
            return;
        }
        ListTag still = new ListTag();
        int done = 0;
        for (Tag t : state.pendingDrawn) {
            CompoundTag tag = (CompoundTag) t;
            try {
                convert(village, tag);
                done++;
            } catch (RuntimeException e) {
                still.add(tag);
                MCAVie.LOGGER.error("Village {} : bâtiment dessiné {} non converti, gardé pour le prochain chargement", village.getId(), tag.getIntOr("id", 0), e);
            }
        }
        state.pendingDrawn = still;
        if (done > 0) {
            village.calculateDimensions();
            convertedOnLoad = true;
            MCAVie.LOGGER.info("Village {} : {} bâtiment(s) dessiné(s) convertis en structures MCA", village.getId(), done);
        }
    }

    private static void convert(Village village, CompoundTag old) {
        int id = old.getIntOr("id", 0);
        if (village.getBuilding(id).isPresent() || village.getStructures().containsKey(id)) {
            throw new IllegalStateException("numéro " + id + " déjà pris");
        }
        int[] shape = old.getIntArray(SHAPE).orElse(new int[0]);
        List<long[]> columns = BuildingShape.cells(shape);
        if (columns.isEmpty()) {
            throw new IllegalStateException("forme vide");
        }
        int anchor = anchorY(old);
        Set<BlockPos> cells = new HashSet<>();
        for (long[] c : columns) {
            cells.add(new BlockPos((int) c[0], anchor, (int) c[1]));
        }
        CompoundTag tag = old.copy();
        tag.remove("size");
        tag.remove("floorRegions");
        tag.remove("inheritanceEnabled");
        tag.remove("ownsFloor");
        tag.putInt("structureId", id);
        tag.putInt("floorId", FLOOR);
        tag.putBoolean("contributesToMain", true);
        tag.putLongArray("floorCellPositions", cells.stream().mapToLong(BlockPos::asLong).sorted().toArray());
        Building room = new Building(tag);
        room.setId(id);
        register(village, room);
        if (old.contains("inheritanceEnabled") && !old.getBooleanOr("inheritanceEnabled", false)) {
            village.setBuildingInheritanceEnabled(room, false);
        }
    }

    private static int anchorY(CompoundTag old) {
        if (old.getLongArray("floorCellPositions").isPresent()) {
            long[] packed = old.getLongArray("floorCellPositions").orElse(new long[0]);
            if (packed.length > 0) {
                int y = Integer.MAX_VALUE;
                for (long p : packed) {
                    y = Math.min(y, BlockPos.of(p).getY());
                }
                return y;
            }
        }
        ListTag regions = old.getListOrEmpty("floorRegions");
        if (!regions.isEmpty() && regions.getCompoundOrEmpty(0).contains("anchorY")) {
            return regions.getCompoundOrEmpty(0).getIntOr("anchorY", 0);
        }
        return old.getIntOr("pos0Y", 0) + 1;
    }

    public static Set<Integer> drawnStructureIds(Village village) {
        Set<Integer> ids = new HashSet<>();
        for (Building b : village.getBuildings().values()) {
            if (BuildingShape.of(b) != null) {
                ids.add(b.getStructureId());
            }
        }
        return ids;
    }
}
