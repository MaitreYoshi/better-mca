package com.maitreyoshi.mcavie;

import com.maitreyoshi.mcavie.village.BedClaims;
import com.maitreyoshi.mcavie.village.BuildingShape;
import com.maitreyoshi.mcavie.village.MapBuildings;
import com.maitreyoshi.mcavie.village.PlanZones;
import com.maitreyoshi.mcavie.village.TerrainMap;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerFactory;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

final class DrawTest {
    private static final String NAME = "Bourg-Test";
    private static final Block[] EXTRA = {Blocks.BOOKSHELF, Blocks.LECTERN, Blocks.CRAFTING_TABLE, Blocks.BARREL, Blocks.SMITHING_TABLE,
            Blocks.ANVIL, Blocks.BREWING_STAND, Blocks.FURNACE, Blocks.CAULDRON, Blocks.COMPOSTER};

    private DrawTest() {
    }

    private static Path file(ServerLevel world) {
        return world.getServer().getWorldPath(LevelResource.ROOT).resolve("better_mca_drawtest.txt");
    }

    private static void say(CommandSourceStack src, boolean ok, String text) {
        String line = (ok ? "OK " : "ECHEC ") + text;
        MCAVie.LOGGER.info("[drawtest] {}", line);
        src.sendSuccess(() -> Component.literal(line), false);
    }

    static int build(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel world = player.level();
        BlockPos base = player.blockPosition();
        PlanZones.open(player, false);
        Optional<Village> village = VillageManager.get(world).findNearestVillage(base, 64);
        say(src, village.isPresent(), "village fondé");
        if (village.isEmpty()) {
            return 0;
        }
        village.get().setName(NAME);
        BlockPos a = base.offset(6, 0, -3);
        BlockPos b = base.offset(-13, 0, -3);
        BlockPos c = base.offset(-3, 0, 12);
        room(world, a, false);
        room(world, b, true);
        room(world, c, false);
        List<String> lines = new ArrayList<>();
        lines.add("village " + village.get().getId() + " " + NAME);
        int ida = draw(src, player, village.get(), a, false, TerrainMap.SURFACE, lines);
        draw(src, player, village.get(), b, true, b.getY() + 1, lines);
        VillageManager.get(world).reportBuilding(c.offset(1, 1, 5));
        VillagerEntityMCA v = VillagerFactory.newVillager(world).withPosition(Vec3.atBottomCenterOf(a.offset(3, 1, 3))).spawn(EntitySpawnReason.COMMAND);
        BlockPos head = a.offset(1, 1, 5);
        BedClaims.assign(world, v, player, head);
        lines.add("resident " + v.getUUID() + " " + head.getX() + " " + head.getY() + " " + head.getZ() + " " + ida);
        lines.add("detected " + c.getX() + " " + c.getY() + " " + c.getZ());
        try {
            Files.write(file(world), lines);
        } catch (IOException e) {
            say(src, false, "écriture " + e);
        }
        say(src, true, "attendus écrits : " + lines.size() + " lignes");
        return 1;
    }

    private static int draw(CommandSourceStack src, ServerPlayer player, Village village, BlockPos o, boolean force, int layer, List<String> lines) {
        List<MapBuildings.Rect> rects = List.of(new MapBuildings.Rect(o.getX(), o.getZ(), o.getX() + 6, o.getZ() + 6));
        MapBuildings.Result preview = MapBuildings.draw(player, village.getId(), rects, false, "", layer);
        say(src, preview.ok(), "aperçu " + preview.message() + " " + preview.types());
        if (!preview.ok()) {
            return -1;
        }
        String type = preview.detected();
        if (force) {
            type = preview.types().stream().filter(t -> !t.equals(preview.detected()) && !t.equals(MapBuildings.HOUSE) && !t.equals(MapBuildings.BIG_HOUSE))
                    .findFirst().orElse(preview.detected());
        }
        MapBuildings.Result done = MapBuildings.draw(player, village.getId(), rects, true, type, layer);
        say(src, done.committed(), "dessin " + type + " " + done.message());
        Building built = village.getBuildings().values().stream().filter(x -> BuildingShape.of(x) != null && x.containsPos(o.offset(3, 1, 3))).findFirst().orElse(null);
        say(src, built != null, "bâtiment dessiné présent");
        if (built == null) {
            return -1;
        }
        int[] s = BuildingShape.of(built);
        int l = built instanceof BuildingShape.Holder h ? h.mcavie$getLayer() : TerrainMap.SURFACE;
        lines.add("drawn " + built.getId() + " " + built.getType() + " " + built.isTypeForced() + " " + l + " " + o.getX() + " " + o.getY() + " " + o.getZ()
                + " " + String.join(",", Arrays.stream(s).mapToObj(Integer::toString).toList()));
        return built.getId();
    }

    static int fullScan(CommandSourceStack src) {
        ServerLevel world = src.getLevel();
        Optional<Village> village = VillageManager.get(world).findNearestVillage(BlockPos.containing(src.getPosition()), 64);
        if (village.isEmpty()) {
            say(src, false, "pas de village");
            return 0;
        }
        say(src, true, "analyse complète : " + VillageManager.get(world).fullScan(village.get()));
        return 1;
    }

    static int check(CommandSourceStack src) {
        ServerLevel world = src.getLevel();
        List<String> lines;
        try {
            lines = Files.readAllLines(file(world));
        } catch (IOException e) {
            say(src, false, "pas de fichier d'attendus " + e);
            return 0;
        }
        Village village = null;
        int drawnCount = 0;
        for (String line : lines) {
            String[] p = line.split(" ");
            switch (p[0]) {
                case "village" -> {
                    village = VillageManager.get(world).getOrEmpty(Integer.parseInt(p[1])).orElse(null);
                    say(src, village != null, "village " + p[1] + " présent");
                    if (village != null) {
                        say(src, village.getName().equals(p[2]), "nom du village " + village.getName());
                    }
                }
                case "drawn" -> {
                    if (village == null) {
                        continue;
                    }
                    drawnCount++;
                    int id = Integer.parseInt(p[1]);
                    int[] shape = Arrays.stream(p[8].split(",")).mapToInt(Integer::parseInt).toArray();
                    BlockPos o = new BlockPos(Integer.parseInt(p[5]), Integer.parseInt(p[6]), Integer.parseInt(p[7]));
                    Optional<Building> b = village.getBuilding(id);
                    say(src, b.isPresent(), "dessin " + id + " présent");
                    if (b.isEmpty()) {
                        continue;
                    }
                    Building x = b.get();
                    int layer = x instanceof BuildingShape.Holder h ? h.mcavie$getLayer() : TerrainMap.SURFACE;
                    say(src, Arrays.equals(BuildingShape.of(x), shape), "dessin " + id + " forme gardée");
                    say(src, x.getType().equals(p[2]) && x.isTypeForced() == Boolean.parseBoolean(p[3]),
                            "dessin " + id + " type " + x.getType() + (x.isTypeForced() ? " forcé" : "") + " (attendu " + p[2] + (Boolean.parseBoolean(p[3]) ? " forcé" : "") + ")");
                    say(src, layer == Integer.parseInt(p[4]), "dessin " + id + " couche " + layer + " (attendu " + p[4] + ")");
                    say(src, x.containsPos(o.offset(3, 1, 3)) && x.containsPos(o.offset(1, 1, 1)), "dessin " + id + " contient son intérieur");
                    say(src, village.getBuildingAt(o.offset(3, 1, 3)).map(Building::getId).orElse(-1) == id, "dessin " + id + " trouvé à sa position");
                    Building copy = new Building(x.save());
                    say(src, Arrays.equals(BuildingShape.of(copy), shape) && copy.getType().equals(x.getType()) && copy.isTypeForced() == x.isTypeForced(),
                            "dessin " + id + " relu depuis sa sauvegarde");
                }
                case "resident" -> {
                    UUID uuid = UUID.fromString(p[1]);
                    BlockPos bed = new BlockPos(Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4]));
                    say(src, uuid.equals(BedClaims.owner(world, bed)), "lit " + bed.toShortString() + " réservé au même habitant");
                    if (world.getEntity(uuid) instanceof VillagerEntityMCA v) {
                        Optional<GlobalPos> home = v.getBrain().getMemoryInternal(MemoryModuleType.HOME);
                        say(src, home.map(GlobalPos::pos).filter(bed::equals).isPresent(), "habitant " + v.getName().getString() + " garde son lit");
                    } else {
                        say(src, false, "habitant " + uuid + " chargé");
                    }
                }
                case "detected" -> {
                    if (village == null) {
                        continue;
                    }
                    BlockPos c = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                    Optional<Building> d = village.getBuildingAt(c.offset(3, 1, 3));
                    say(src, d.isPresent() && BuildingShape.of(d.get()) == null, "bâtiment détecté par MCA présent " + d.map(Building::getType).orElse("-"));
                }
                default -> {
                }
            }
        }
        say(src, drawnCount == 2, "dessins attendus : " + drawnCount);
        return 1;
    }

    private static void room(ServerLevel world, BlockPos o, boolean extra) {
        int flags = Block.UPDATE_CLIENTS;
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();
        for (int x = -1; x <= 7; x++) {
            for (int y = 0; y <= 8; y++) {
                for (int z = -1; z <= 7; z++) {
                    world.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), flags);
                }
            }
        }
        for (int x = 0; x <= 6; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 6; z++) {
                    if (x == 0 || x == 6 || z == 0 || z == 6 || y == 0 || y == 4) {
                        world.setBlock(o.offset(x, y, z), wall, flags);
                    }
                }
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        world.setBlock(o.offset(3, 1, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), flags);
        world.setBlock(o.offset(3, 2, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), flags);
        world.setBlock(o.offset(5, 3, 5), Blocks.TORCH.defaultBlockState(), flags);
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        world.setBlock(o.offset(1, 1, 4), bed.setValue(BedBlock.PART, BedPart.FOOT), flags);
        world.setBlock(o.offset(1, 1, 5), bed.setValue(BedBlock.PART, BedPart.HEAD), flags);
        if (extra) {
            for (int i = 0; i < EXTRA.length; i++) {
                world.setBlock(o.offset(i < 5 ? 5 : 3, 1, 1 + i % 5), EXTRA[i].defaultBlockState(), flags);
            }
        }
    }
}
