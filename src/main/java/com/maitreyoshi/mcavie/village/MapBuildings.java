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

/**
 * Bâtiments dessinés sur la carte du plan : les rectangles collés du joueur deviennent la forme exacte du bâtiment ({@link BuildingShape}).
 * Le serveur compte les blocs dans cette forme (lits, établis...), propose les types possibles et remplace les bâtiments détectés qu'elle recouvre.
 */
public final class MapBuildings {
    public static final int MAX_RECTS = 16;
    public static final int MAX_EXTENT = 128;

    /** Rectangle en coordonnées monde, bornes incluses. */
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

    /** Résultat renvoyé au client : message (clé de traduction), type détecté, types possibles. */
    public record Result(boolean ok, boolean committed, String message, String detected, List<String> types) {
        static Result fail(String message) {
            return new Result(false, false, message, "", List.of());
        }
    }

    private MapBuildings() {
    }

    public static Result draw(ServerPlayer player, int villageId, List<Rect> rects, boolean commit, String type, int layer) {
        ServerLevel world = player.serverLevel();
        VillageManager manager = VillageManager.get(world);
        Optional<Village> village = manager.getOrEmpty(villageId);
        if (village.isEmpty() || rects.isEmpty() || rects.size() > MAX_RECTS) {
            return Result.fail("msg.mca_vie.map.invalid");
        }
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Rect r : rects) {
            minX = Math.min(minX, r.x0);
            minZ = Math.min(minZ, r.z0);
            maxX = Math.max(maxX, r.x1);
            maxZ = Math.max(maxZ, r.z1);
        }
        if (maxX - minX >= MAX_EXTENT || maxZ - minZ >= MAX_EXTENT) {
            return Result.fail("msg.mca_vie.map.too_big");
        }
        int reach = village.get().getBox().getMaxBlockCount() + Village.MERGE_MARGIN;
        int cx = (minX + maxX) / 2 - village.get().getCenter().getX();
        int cz = (minZ + maxZ) / 2 - village.get().getCenter().getZ();
        if (Math.abs(cx) > reach || Math.abs(cz) > reach) {
            return Result.fail("msg.mca_vie.map.far");
        }
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                if (!world.hasChunk(x, z)) {
                    return Result.fail("msg.mca_vie.map.unloaded");
                }
            }
        }

        List<int[]> parts = new ArrayList<>();
        for (Rect r : rects) {
            parts.add(new int[]{r.x0, r.z0, r.x1, r.z1});
        }
        if (!connected(parts)) {
            return Result.fail("msg.mca_vie.map.invalid");
        }
        int[] shape = BuildingShape.flatten(parts);
        Building candidate = new Building(new BlockPos((minX + maxX) / 2, world.getMaxBuildHeight(), (minZ + maxZ) / 2), false);
        BuildingShape.set(candidate, shape);
        BuildingShape.setLayer(candidate, layer);
        Building.validationResult scanned = ((BuildingShape.Holder) candidate).mcavie$scanShape(world);
        if (scanned != Building.validationResult.SUCCESS) {
            return Result.fail(scanned == Building.validationResult.TOO_SMALL ? "msg.mca_vie.map.no_inside"
                    : "blueprint.scan." + scanned.name().toLowerCase(java.util.Locale.ENGLISH));
        }
        String detected = candidate.getType();
        List<String> types = validTypes(candidate, detected);
        if (!commit) {
            return new Result(true, false, "", detected, types);
        }
        if (!chosenValid(type, types)) {
            return Result.fail("msg.mca_vie.force.missing");
        }
        // le dessin remplace les bâtiments détectés dont le centre ou la source tombe dedans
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
        com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor ids = (com.maitreyoshi.mcavie.mixin.village.VillageManagerAccessor) manager;
        int id = ids.mcavie$getLastBuildingId();
        ids.mcavie$setLastBuildingId(id + 1);
        candidate.setId(id);
        // pas de structure MCA derrière un dessin : un numéro à lui évite qu'un retrait emporte les autres dessins
        candidate.setStructureId(id);
        apply(candidate, type);
        village.get().getBuildings().put(id, candidate);
        for (int old : replaced) {
            remove(manager, village.get(), old, true);
        }
        village.get().calculateDimensions();
        village.get().markDirty();
        manager.setDirty();
        TerrainMap.forget(world, villageId);
        return new Result(true, true, "blueprint.scan.success", detected, types);
    }

    /** Retire un bâtiment ou change son type depuis la carte. Renvoie la clé du message à afficher. */
    public static String edit(ServerPlayer player, int villageId, int buildingId, boolean remove, String type) {
        VillageManager manager = VillageManager.get(player.serverLevel());
        Optional<Village> village = manager.getOrEmpty(villageId);
        Optional<Building> building = village.flatMap(v -> v.getBuilding(buildingId));
        if (building.isEmpty()) {
            return "blueprint.noBuilding";
        }
        if (remove) {
            remove(manager, village.get(), buildingId, false);
            manager.setDirty();
            return "msg.mca_vie.map.removed";
        }
        Building b = building.get();
        if (b.getBuildingType().grouped()) {
            return "msg.mca_vie.force.missing";
        }
        if (!apply(b, type)) {
            return "msg.mca_vie.force.missing";
        }
        manager.setDirty();
        return "msg.mca_vie.map.retyped";
    }

    /** Retire une pièce ; avec elle toute sa structure MCA si elle en est la pièce principale ou si un dessin la remplace. */
    private static void remove(VillageManager manager, Village village, int id, boolean whole) {
        Building b = village.getBuilding(id).orElse(null);
        if (b == null) {
            return;
        }
        if (village.getStructure(b.getStructureId()).isPresent() && (whole || village.isMainRoom(b))) {
            manager.removeStructure(village, b.getStructureId());
        } else {
            village.removeBuilding(id);
        }
    }

    public static final String HOUSE = "house";
    public static final String BIG_HOUSE = "big_house";

    /** « Maison » couvre maison et grande maison : la bonne variante se choisit selon les blocs présents. */
    static boolean chosenValid(String chosen, List<String> valid) {
        return valid.contains(chosen) || HOUSE.equals(chosen) && valid.contains(BIG_HOUSE);
    }

    /** Donne au bâtiment le type choisi : type automatique de MCA s'il correspond (grande maison comprise), sinon type forcé si les blocs sont là. */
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
