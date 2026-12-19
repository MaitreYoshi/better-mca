package com.maitreyoshi.mcavie.path;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

final class PathSearch {
    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 1, -1};
    private static final double WEIGHT = 1.6;

    private static final class Node implements Comparable<Node> {
        final int x;
        final int y;
        final int z;
        final Node parent;
        final double g;
        final double f;

        Node(int x, int y, int z, Node parent, double g, double f) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.parent = parent;
            this.g = g;
            this.f = f;
        }

        @Override
        public int compareTo(Node o) {
            return Double.compare(f, o.f);
        }
    }

    private final ServerLevel world;
    private final BlockPos target;
    private static final long SLICE_NANOS = 2_000_000L;
    private final LongOpenHashSet goals = new LongOpenHashSet();
    private final PriorityQueue<Node> open = new PriorityQueue<>();
    private final Long2DoubleOpenHashMap bestG = new Long2DoubleOpenHashMap();
    private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final int budget;
    private final boolean exact;
    private int expanded;
    private BlockPos startPos;
    private Node closest;
    private double closestH = Double.MAX_VALUE;
    private List<BlockPos> result;
    private boolean finished;

    PathSearch(ServerLevel world, BlockPos start, BlockPos bed, int budget) {
        this(world, start, bed, budget, false);
    }

    PathSearch(ServerLevel world, BlockPos start, BlockPos bed, int budget, boolean exact) {
        this.world = world;
        this.target = bed;
        this.budget = budget;
        this.exact = exact;
        bestG.defaultReturnValue(Double.MAX_VALUE);
        if (exact) {
            goals.add(bed.asLong());
        } else {
            goals(bed);
        }
        BlockPos from = start;
        for (int i = 0; i < 3 && !support(from.getX(), from.getY() - 1, from.getZ()); i++) {
            from = from.below();
        }
        if (!support(from.getX(), from.getY() - 1, from.getZ())) {
            from = start;
        }
        if (!passable(from.getX(), from.getY(), from.getZ()) && support(from.getX(), from.getY(), from.getZ())
                && passable(from.getX(), from.getY() + 1, from.getZ()) && passable(from.getX(), from.getY() + 2, from.getZ())) {
            from = from.above();
        }
        startPos = from;
        open.add(new Node(from.getX(), from.getY(), from.getZ(), null, 0, 0));
        bestG.put(from.asLong(), 0.0);
    }

    private int minY() {
        return world.getMinBuildHeight();
    }

    private int maxY() {
        return world.getMinBuildHeight() + world.getHeight();
    }

    private void goals(BlockPos bed) {
        List<BlockPos> beds = new ArrayList<>();
        beds.add(bed);
        BlockState state = world.getBlockState(bed);
        if (state.getBlock() instanceof BedBlock && state.hasProperty(BedBlock.PART) && state.hasProperty(BedBlock.FACING)) {
            Direction facing = state.getValue(BedBlock.FACING);
            beds.add(state.getValue(BedBlock.PART) == BedPart.HEAD ? bed.relative(facing.getOpposite()) : bed.relative(facing));
        }
        for (BlockPos b : beds) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos p = b.offset(dx, dy, dz);
                        if (!beds.contains(p) && !beds.contains(p.above()) && (dx != 0 || dz != 0)) {
                            goals.add(p.asLong());
                        }
                    }
                }
            }
        }
    }

    boolean finished() {
        return finished;
    }

    List<BlockPos> result() {
        return result;
    }

    String diagnostic() {
        StringBuilder sb = new StringBuilder("départ=").append(startPos).append(" debout=")
                .append(startPos != null && support(startPos.getX(), startPos.getY() - 1, startPos.getZ())).append(" buts=").append(goals.size());
        if (closest != null) {
            sb.append(" plusProche=").append(closest.x).append(',').append(closest.y).append(',').append(closest.z)
                    .append(" haut=").append(BuiltInRegistries.BLOCK.getKey(state(closest.x, closest.y + 1, closest.z).getBlock()))
                    .append(" bas=").append(BuiltInRegistries.BLOCK.getKey(state(closest.x, closest.y - 1, closest.z).getBlock()));
        }
        if (startPos != null) {
            sb.append(" voisinsDépart=").append(around(startPos.getX(), startPos.getY(), startPos.getZ()));
        }
        if (closest != null) {
            sb.append(" voisinsProche=").append(around(closest.x, closest.y, closest.z));
        }
        return sb.toString();
    }

    private String around(int x, int y, int z) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            for (int dy = 0; dy <= 1; dy++) {
                if (dy > 0) {
                    sb.append('/');
                }
                sb.append(BuiltInRegistries.BLOCK.getKey(state(x + DX[i], y + dy, z + DZ[i]).getBlock()).getPath());
            }
        }
        return sb.append(']').toString();
    }

    int expanded() {
        return expanded;
    }

    boolean step(int count) {
        long deadline = System.nanoTime() + SLICE_NANOS;
        for (int n = 0; n < count && !finished; n++) {
            if ((n & 15) == 15 && System.nanoTime() > deadline) {
                break;
            }
            Node node = open.poll();
            if (node == null || expanded >= budget) {
                finished = true;
                return true;
            }
            long key = BlockPos.asLong(node.x, node.y, node.z);
            if (bestG.get(key) < node.g) {
                continue;
            }
            expanded++;
            double h = Math.abs(node.x - target.getX()) + Math.abs(node.z - target.getZ()) + 2.0 * Math.abs(node.y - target.getY());
            if (h < closestH) {
                closestH = h;
                closest = node;
            }
            if (goals.contains(key)) {
                result = path(node);
                finished = true;
                return true;
            }
            expand(node);
        }
        return finished;
    }

    private void expand(Node node) {
        int x = node.x;
        int y = node.y;
        int z = node.z;
        boolean headroom = passable(x, y + 2, z);
        for (int i = 0; i < 4; i++) {
            int nx = x + DX[i];
            int nz = z + DZ[i];
            if (passable(nx, y, nz) && passable(nx, y + 1, nz)) {
                if (support(nx, y - 1, nz)) {
                    add(node, nx, y, nz, 1);
                } else {
                    for (int k = 1; k <= 3; k++) {
                        if (!passable(nx, y - k, nz)) {
                            break;
                        }
                        if (support(nx, y - k - 1, nz)) {
                            add(node, nx, y - k, nz, 1 + 0.5 * k);
                            break;
                        }
                    }
                }
            } else if (headroom && support(nx, y, nz) && passable(nx, y + 1, nz) && passable(nx, y + 2, nz)) {
                add(node, nx, y + 1, nz, 1.5);
            }
            if (shaft(nx, y, nz) && passable(nx, y + 1, nz)) {
                add(node, nx, y, nz, 1.5);
            } else if (shaft(nx, y - 1, nz) && passable(nx, y, nz) && passable(nx, y + 1, nz)) {
                add(node, nx, y - 1, nz, 1.5);
            }
        }
        if (shaft(x, y, z) && passable(x, y + 1, z) && passable(x, y + 2, z)) {
            add(node, x, y + 1, z, 1.5);
        }
        if (shaft(x, y - 1, z)) {
            add(node, x, y - 1, z, 1.5);
        }
    }

    private boolean climbable(int x, int y, int z) {
        return loaded(x, z) && y >= minY() && y < maxY() && state(x, y, z).is(BlockTags.CLIMBABLE);
    }

    private boolean trapdoor(BlockState state) {
        return state.is(BlockTags.TRAPDOORS) && (state.is(BlockTags.WOODEN_TRAPDOORS) || state.hasProperty(TrapDoorBlock.OPEN) && state.getValue(TrapDoorBlock.OPEN));
    }

    private boolean shaft(int x, int y, int z) {
        if (y < minY() || y >= maxY() || !loaded(x, z)) {
            return false;
        }
        BlockState state = state(x, y, z);
        if (state.is(BlockTags.CLIMBABLE)) {
            return true;
        }
        return trapdoor(state) && (climbable(x, y - 1, z) || climbable(x, y + 1, z));
    }

    private void add(Node parent, int x, int y, int z, double cost) {
        long key = BlockPos.asLong(x, y, z);
        double g = parent.g + cost;
        if (bestG.get(key) <= g) {
            return;
        }
        bestG.put(key, g);
        double h = Math.abs(x - target.getX()) + Math.abs(z - target.getZ()) + Math.abs(y - target.getY());
        open.add(new Node(x, y, z, parent, g, g + WEIGHT * h));
    }

    private List<BlockPos> path(Node end) {
        List<BlockPos> cells = new ArrayList<>();
        for (Node n = end; n != null; n = n.parent) {
            cells.add(new BlockPos(n.x, n.y, n.z));
        }
        Collections.reverse(cells);
        List<BlockPos> points = new ArrayList<>();
        int last = 0;
        int lastDirection = 0;
        for (int i = 1; i < cells.size(); i++) {
            BlockPos p = cells.get(i);
            int direction = Integer.signum(p.getY() - cells.get(i - 1).getY());
            boolean door = world.getBlockState(p).getBlock() instanceof DoorBlock;
            boolean turn = direction != lastDirection && i - last >= 2;
            BlockPos before = cells.get(i - 1);
            boolean inShaft = shaft(p.getX(), p.getY(), p.getZ());
            boolean wasShaft = shaft(before.getX(), before.getY(), before.getZ());
            boolean ladder = (inShaft != wasShaft) || (inShaft && state(p.getX(), p.getY(), p.getZ()).is(BlockTags.TRAPDOORS));
            if (ladder) {
                BlockPos entry = inShaft ? before : p;
                if (!points.isEmpty() && !points.get(points.size() - 1).equals(entry) && !wasShaft && i - 1 > last) {
                    points.add(entry.immutable());
                }
            }
            boolean afterDoor = exact && world.getBlockState(before).getBlock() instanceof DoorBlock;
            if (exact && door && i - 1 > last) {
                points.add(before);
            }
            if (i == cells.size() - 1 || i - last >= 6 || door || afterDoor || turn || ladder) {
                points.add(p);
                last = i;
            }
            lastDirection = direction;
        }
        return points;
    }

    private LevelChunk chunk(int x, int z) {
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        LevelChunk c = chunks.get(key);
        if (c == null && !chunks.containsKey(key)) {
            c = world.getChunkSource().getChunkNow(x >> 4, z >> 4);
            chunks.put(key, c);
        }
        return c;
    }

    private boolean loaded(int x, int z) {
        return chunk(x, z) != null;
    }

    private BlockState state(int x, int y, int z) {
        LevelChunk c = chunk(x, z);
        return c == null ? Blocks.AIR.defaultBlockState() : c.getBlockState(cursor.set(x, y, z));
    }

    private boolean passable(int x, int y, int z) {
        if (y < minY() || y >= maxY() || !loaded(x, z)) {
            return false;
        }
        BlockState state = state(x, y, z);
        if (state.getBlock() instanceof DoorBlock door) {
            return door.type().canOpenByHand();
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        Object block = state.getBlock();
        if (block instanceof BaseFireBlock || block instanceof CactusBlock || block instanceof SweetBerryBushBlock) {
            return false;
        }
        if (state.is(BlockTags.CLIMBABLE) || trapdoor(state)) {
            return true;
        }
        VoxelShape shape = state.getCollisionShape(world, cursor);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.6;
    }

    private boolean support(int x, int y, int z) {
        if (y < minY() || y >= maxY() || !loaded(x, z)) {
            return false;
        }
        BlockState state = state(x, y, z);
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof MagmaBlock || state.getBlock() instanceof CactusBlock
                || !state.getFluidState().isEmpty()) {
            return false;
        }
        VoxelShape shape = state.getCollisionShape(world, cursor);
        if (shape.isEmpty()) {
            return false;
        }
        double top = shape.max(Direction.Axis.Y);
        return top >= 0.5 && top <= 1.01;
    }
}
