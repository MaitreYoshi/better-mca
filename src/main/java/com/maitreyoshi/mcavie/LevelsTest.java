package com.maitreyoshi.mcavie;

import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class LevelsTest {
    private LevelsTest() {
    }

    private static Path file(ServerLevel world) {
        return world.getServer().getWorldPath(LevelResource.ROOT).resolve("better_mca_levelstest.txt");
    }

    private static void say(CommandSourceStack src, String text) {
        MCAVie.LOGGER.info("[levelstest] {}", text);
        src.sendSuccess(() -> Component.literal(text), false);
    }

    static int build(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel world = player.serverLevel();
        BlockPos o = player.blockPosition().offset(12, -1, -4);
        int flags = Block.UPDATE_CLIENTS;
        for (int x = -2; x <= 10; x++) {
            for (int y = 0; y <= 10; y++) {
                for (int z = -2; z <= 10; z++) {
                    world.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), flags);
                }
            }
            for (int z = -2; z <= 10; z++) {
                world.setBlock(o.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), flags);
            }
        }
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState plank = Blocks.OAK_PLANKS.defaultBlockState();
        for (int x = 0; x <= 8; x++) {
            for (int y = 0; y <= 8; y++) {
                for (int z = 0; z <= 8; z++) {
                    boolean side = x == 0 || x == 8 || z == 0 || z == 8;
                    if (side || y == 0 || y == 8) {
                        world.setBlock(o.offset(x, y, z), wall, flags);
                    } else if (y == 4) {
                        world.setBlock(o.offset(x, y, z), plank, flags);
                    }
                }
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        world.setBlock(o.offset(4, 1, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), flags);
        world.setBlock(o.offset(4, 2, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), flags);
        BlockState ladderEast = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
        for (int y = 1; y <= 4; y++) {
            world.setBlock(o.offset(1, y, 1), ladderEast, flags);
        }
        BlockState ladderWest = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
        for (int y = 1; y <= 3; y++) {
            world.setBlock(o.offset(7, y, 1), ladderWest, flags);
        }
        world.setBlock(o.offset(7, 4, 1), Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, Direction.WEST).setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.OPEN, true), flags);
        BlockState stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
        for (int i = 0; i < 4; i++) {
            world.setBlock(o.offset(2 + i, 1 + i, 6), stair, flags);
        }
        for (int x = 2; x <= 4; x++) {
            world.setBlock(o.offset(x, 4, 6), Blocks.AIR.defaultBlockState(), flags);
        }
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        for (int y : new int[]{1, 5}) {
            world.setBlock(o.offset(6, y, 3), bed.setValue(BedBlock.PART, BedPart.FOOT), flags);
            world.setBlock(o.offset(6, y, 2), bed.setValue(BedBlock.PART, BedPart.HEAD), flags);
            world.setBlock(o.offset(3, y, 3), Blocks.TORCH.defaultBlockState(), flags);
        }
        VillageManager manager = VillageManager.get(world);
        manager.reportBuilding(o.offset(4, 1, 3));
        manager.reportBuilding(o.offset(4, 5, 3));
        try {
            Files.writeString(file(world), o.getX() + " " + o.getY() + " " + o.getZ());
        } catch (IOException e) {
            say(src, "écriture " + e);
        }
        say(src, "maison à deux niveaux construite en " + o.toShortString() + ", signalée à MCA");
        return 1;
    }

    static int check(CommandSourceStack src) {
        ServerLevel world = src.getLevel();
        BlockPos o;
        try {
            String[] p = Files.readString(file(world)).trim().split(" ");
            o = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (IOException | RuntimeException e) {
            say(src, "pas de maison de test " + e);
            return 0;
        }
        Optional<Village> village = VillageManager.get(world).findNearestVillage(o, 64);
        if (village.isEmpty()) {
            say(src, "aucun village près de la maison");
            return 0;
        }
        List<Building> found = village.get().getBuildings().values().stream().filter(b -> covers(b, o, 1) + covers(b, o, 5) > 0).toList();
        say(src, "bâtiments qui couvrent la maison : " + found.size());
        for (Building b : found) {
            say(src, "  bâtiment " + b.getId() + " " + b.getType() + " : niveau 1 " + covers(b, o, 1) + "/49 cases, niveau 2 " + covers(b, o, 5) + "/49"
                    + ", échelle " + b.containsPos(o.offset(1, 2, 1)) + ", haut échelle " + b.containsPos(o.offset(1, 5, 1))
                    + ", trappe " + b.containsPos(o.offset(7, 5, 1)) + ", escalier " + b.containsPos(o.offset(3, 3, 6))
                    + ", lit 1 " + b.containsPos(o.offset(6, 1, 2)) + ", lit 2 " + b.containsPos(o.offset(6, 5, 2)));
        }
        return 1;
    }

    private static int covers(Building b, BlockPos o, int y) {
        int n = 0;
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 7; z++) {
                if (b.containsPos(o.offset(x, y, z))) {
                    n++;
                }
            }
        }
        return n;
    }
}
