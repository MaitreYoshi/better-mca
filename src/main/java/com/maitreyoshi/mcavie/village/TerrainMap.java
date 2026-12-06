package com.maitreyoshi.mcavie.village;

import net.conczin.mca.server.world.data.Village;
import net.minecraft.block.AbstractPlantPartBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CactusBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.SugarCaneBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TerrainMap {
    public static final int MIN_SIZE = 128;
    public static final int MAX_SIZE = 384;
    public static final int SURFACE = Integer.MIN_VALUE;
    public static final int BRIGHTNESS = 3;
    public static final int BUILT = 4;
    public static final int CUT = 8;
    public static final int WATER = 16;
    private static final long CACHE_TICKS = 100;
    private static final long PLAYER_COOLDOWN = 6;
    private static final int LAYER_DEPTH = 16;

    public record Data(int villageId, int originX, int originZ, int size, int layer, int[] palette, int[] pixels, byte[] flags) {
    }

    private record Cached(long time, Data data) {
    }

    private static final Map<String, Cached> CACHE = new HashMap<>();
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();

    private TerrainMap() {
    }

    public static int sizeFor(Village village) {
        int extent = Math.max(village.getBox().getBlockCountX(), village.getBox().getBlockCountZ()) + 96;
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, (extent + 15) / 16 * 16));
    }

    public static Data request(ServerWorld world, UUID player, Village village, int layer) {
        long now = world.getTime();
        Long last = LAST_REQUEST.get(player);
        if (last != null && now - last >= 0 && now - last < PLAYER_COOLDOWN) {
            return null;
        }
        LAST_REQUEST.put(player, now);
        if (layer != SURFACE) {
            layer = Math.max(world.getBottomY() + 1, Math.min(world.getTopY() - 1, layer));
        }
        int size = sizeFor(village);
        net.minecraft.server.network.ServerPlayerEntity viewer = world.getServer().getPlayerManager().getPlayer(player);
        if (viewer != null && PlanZones.extending(viewer, village)) {
            Vec3i c = village.getCenter();
            int reach = Math.max(Math.abs(viewer.getBlockX() - c.getX()), Math.abs(viewer.getBlockZ() - c.getZ()));
            size = Math.max(size, Math.min(MAX_SIZE, (2 * reach + 64 + 15) / 16 * 16));
        }
        String key = prefix(world, village.getId()) + layer + "/" + size;
        Cached cached = CACHE.get(key);
        if (cached != null && now - cached.time >= 0 && now - cached.time < CACHE_TICKS) {
            return cached.data;
        }
        if (CACHE.size() > 64) {
            CACHE.clear();
        }
        Vec3i center = village.getCenter();
        int originX = center.getX() - size / 2;
        int originZ = center.getZ() - size / 2;
        Data data = sample(world, village.getId(), originX, originZ, size, layer);
        CACHE.put(key, new Cached(now, data));
        return data;
    }

    private static String prefix(ServerWorld world, int villageId) {
        return world.getRegistryKey().getValue() + "#" + villageId + "@";
    }

    public static void forget(ServerWorld world, int villageId) {
        String prefix = prefix(world, villageId);
        CACHE.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void clear() {
        CACHE.clear();
        LAST_REQUEST.clear();
    }

    public static boolean isNatural(BlockState state) {
        Block block = state.getBlock();
        return !state.getFluidState().isEmpty() || state.isIn(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || state.isIn(BlockTags.DIRT)
                || state.isIn(BlockTags.SAND) || state.isIn(BlockTags.BASE_STONE_OVERWORLD) || state.isIn(BlockTags.BASE_STONE_NETHER)
                || state.isIn(BlockTags.LEAVES) || state.isIn(BlockTags.ICE) || state.isIn(BlockTags.SNOW) || state.isIn(BlockTags.REPLACEABLE_BY_TREES)
                || block instanceof PlantBlock || block instanceof AbstractPlantPartBlock || block instanceof CactusBlock || block instanceof SugarCaneBlock
                || block == Blocks.DIRT_PATH || block == Blocks.FARMLAND || block == Blocks.SNOW || block == Blocks.BEDROCK || block == Blocks.CLAY;
    }

    static Data sample(ServerWorld world, int villageId, int originX, int originZ, int size, int layer) {
        int[] pixels = new int[size * size];
        byte[] flags = new byte[size * size];
        Map<Integer, Integer> paletteIndex = new HashMap<>();
        java.util.List<Integer> palette = new java.util.ArrayList<>();
        palette.add(0);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int[] previous = new int[size];
        int bottom = world.getBottomY();
        for (int row = -1; row < size; row++) {
            int z = originZ + row;
            for (int col = 0; col < size; col++) {
                int x = originX + col;
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    previous[col] = Integer.MIN_VALUE;
                    continue;
                }
                int surface = world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                BlockState shown = null;
                int flag = 0;
                int y;
                if (layer != SURFACE && layer < surface - 1) {
                    y = layer;
                    BlockState at = world.getBlockState(pos.set(x, layer, z));
                    if (at.getFluidState().isEmpty() && at.blocksMovement()) {
                        shown = at;
                        flag = CUT | 1;
                    } else {
                        for (int d = 0; d <= LAYER_DEPTH && layer - d > bottom; d++) {
                            BlockState state = world.getBlockState(pos.set(x, layer - d, z));
                            if (!state.getFluidState().isEmpty()) {
                                shown = state;
                                flag = WATER | (d <= 2 ? 2 : d <= 5 ? 1 : 0);
                                break;
                            }
                            if (state.getMapColor(world, pos) != MapColor.CLEAR) {
                                shown = state;
                                y = layer - d;
                                flag = d <= 1 ? 2 : d <= 4 ? 1 : 0;
                                break;
                            }
                        }
                    }
                } else {
                    y = surface;
                    int depth = 0;
                    for (int i = 0; i < 24 && y > bottom; i++) {
                        BlockState state = world.getBlockState(pos.set(x, y - 1, z));
                        if (!state.getFluidState().isEmpty()) {
                            int w = y;
                            while (w > bottom && depth < 10 && !world.getBlockState(pos.set(x, w - 1, z)).getFluidState().isEmpty()) {
                                w--;
                                depth++;
                            }
                            shown = state;
                            flag = WATER | (depth <= 2 ? 2 : depth <= 5 ? 1 : 0);
                            break;
                        }
                        if (state.getMapColor(world, pos) != MapColor.CLEAR) {
                            shown = state;
                            int north = previous[col];
                            flag = north == Integer.MIN_VALUE || north == y ? 1 : y > north ? 2 : 0;
                            break;
                        }
                        y--;
                    }
                }
                if (row >= 0 && shown != null) {
                    int i = row * size + col;
                    if (!isNatural(shown)) {
                        flag |= BUILT;
                    }
                    int raw = Block.getRawIdFromState(shown);
                    Integer index = paletteIndex.get(raw);
                    if (index == null) {
                        index = palette.size();
                        palette.add(raw);
                        paletteIndex.put(raw, index);
                    }
                    pixels[i] = index;
                    flags[i] = (byte) flag;
                }
                previous[col] = y;
            }
        }
        return new Data(villageId, originX, originZ, size, layer, palette.stream().mapToInt(Integer::intValue).toArray(), pixels, flags);
    }
}
