package com.maitreyoshi.mcavie.path;

import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.mixin.path.PathNodeMakerAccessor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNode;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;


public final class LadderPaths {
    private static final int CLOSE_DELAY = 40;
    private static final Map<ServerWorld, Map<BlockPos, Opened>> OPENED = new WeakHashMap<>();

    private record Opened(BlockState original, long time) {
    }

    private LadderPaths() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(LadderPaths::closeTrapdoors);
        dev.architectury.event.events.common.LifecycleEvent.SERVER_STOPPING.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                Map<BlockPos, Opened> opened = OPENED.remove(world);
                if (opened != null) {
                    opened.forEach((p, o) -> {
                        if (world.isChunkLoaded(p)) {
                            restore(world, p, o);
                        }
                    });
                }
            }
        });
    }

    private static boolean climbable(BlockView world, BlockPos pos) {
        return world.getBlockState(pos).isIn(BlockTags.CLIMBABLE);
    }

    private static boolean trapdoor(BlockState state) {
        return state.isIn(BlockTags.TRAPDOORS) && (state.isIn(BlockTags.WOODEN_TRAPDOORS) || state.contains(TrapdoorBlock.OPEN) && state.get(TrapdoorBlock.OPEN));
    }

    private static boolean shaft(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isIn(BlockTags.CLIMBABLE)) return true;
        return trapdoor(state) && (climbable(world, pos.down()) || climbable(world, pos.up()));
    }

    private static boolean passable(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isIn(BlockTags.CLIMBABLE) || trapdoor(state)
                || (state.getCollisionShape(world, pos).isEmpty() && state.getFluidState().isEmpty());
    }

    private static boolean bodyFits(BlockView world, BlockPos feet, int height) {
        for (int i = 0; i < height; i++) {
            if (!passable(world, feet.up(i))) return false;
        }
        return true;
    }

    public static int addSuccessors(PathNodeMakerAccessor maker, PathNode[] successors, PathNode node, int count) {
        BlockView world = maker.mcavie$world();
        MobEntity entity = maker.mcavie$entity();
        if (world == null || entity == null) return count;
        int height = Math.max(1, MathHelper.ceil(entity.getHeight()));
        BlockPos pos = node.getBlockPos();

        if (shaft(world, pos)) {
            BlockPos up = pos.up();
            if (bodyFits(world, up, height)) count = add(maker, successors, count, up);
            BlockPos down = pos.down();
            if (shaft(world, down)) count = add(maker, successors, count, down);
        }
        if (shaft(world, pos.down())) {
            count = add(maker, successors, count, pos.down());
        }
        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos side = pos.offset(dir);
            if (shaft(world, side) && bodyFits(world, side, height)) {
                count = add(maker, successors, count, side);
            } else if (shaft(world, side.down()) && bodyFits(world, side, height)) {
                count = add(maker, successors, count, side.down());
            }
        }
        return count;
    }

    private static int add(PathNodeMakerAccessor maker, PathNode[] successors, int count, BlockPos pos) {
        if (count >= successors.length) return count;
        PathNode n = maker.mcavie$getNode(pos.getX(), pos.getY(), pos.getZ());
        if (n == null || n.visited) return count;
        for (int i = 0; i < count; i++) {
            if (successors[i] == n) return count;
        }
        n.type = PathNodeType.WALKABLE;
        n.penalty = Math.max(n.penalty, 0.0f);
        successors[count] = n;
        return count + 1;
    }

    public static boolean inShaft(MobEntity entity) {
        return entity.isClimbing() || shaft(entity.getWorld(), entity.getBlockPos());
    }

    public static void followLadder(MobEntity entity, Path path) {
        if (entity.getWorld() instanceof ServerWorld world) {
            openTrapdoors(world, entity, path);
        }
        int bx = MathHelper.floor(entity.getX());
        int bz = MathHelper.floor(entity.getZ());
        boolean onShaft = inShaft(entity) || shaft(entity.getWorld(), entity.getBlockPos().down());
        if (!onShaft) return;
        double y = entity.getY();
        Vec3i node = path.getCurrentNodePos();
        for (int guard = 0; guard < 16 && path.getCurrentNodeIndex() + 1 < path.getLength(); guard++) {
            if (node.getX() != bx || node.getZ() != bz) break;
            Vec3i next = path.getNodePos(path.getCurrentNodeIndex() + 1);
            boolean nextInColumn = next.getX() == bx && next.getZ() == bz;
            boolean passed;
            if (nextInColumn && next.getY() > node.getY()) passed = y >= node.getY() - 0.05;
            else if (nextInColumn && next.getY() < node.getY()) passed = y <= node.getY() + 0.05;
            else passed = Math.abs(y - node.getY()) <= 0.1;
            if (!passed) break;
            path.next();
            node = path.getCurrentNodePos();
        }
        boolean inColumn = node.getX() == bx && node.getZ() == bz;
        Vec3d v = entity.getVelocity();
        if (inColumn && node.getY() > y + 0.05) {
            entity.setVelocity(v.x, Math.max(v.y, 0.2), v.z);
        } else if (inColumn && node.getY() < y - 0.05) {
            if (entity.isClimbing()) {
                descend(entity, v);
            } else {
                BlockState below = entity.getWorld().getBlockState(entity.getBlockPos().down());
                if (below.isIn(BlockTags.CLIMBABLE) && below.contains(LadderBlock.FACING)) {
                    Direction f = below.get(LadderBlock.FACING);
                    entity.setPosition(entity.getX() + f.getOffsetX() * 0.05, y, entity.getZ() + f.getOffsetZ() * 0.05);
                }
            }
        }
    }

    public static void holdColumn(MobEntity entity, Path path, double speed) {
        World world = entity.getWorld();
        Vec3i node = path.getCurrentNodePos();
        BlockPos nodePos = new BlockPos(node);
        int bx = MathHelper.floor(entity.getX());
        int bz = MathHelper.floor(entity.getZ());
        boolean inColumn = node.getX() == bx && node.getZ() == bz;
        boolean adjacent = Math.abs(node.getX() - bx) <= 1 && Math.abs(node.getZ() - bz) <= 1;
        Direction ladderFacing = ladderFacing(world, nodePos);
        boolean shaftNode = shaft(world, nodePos) && ladderFacing != null;
        boolean inShaft = inShaft(entity);
        double y = entity.getY();
        double cx;
        double cz;
        Direction offset;
        if (shaftNode && (inColumn || adjacent)) {
            cx = node.getX() + 0.5;
            cz = node.getZ() + 0.5;
            offset = ladderFacing;
        } else if (inShaft && adjacent && Math.abs(node.getY() - y) > 0.05) {
            cx = bx + 0.5;
            cz = bz + 0.5;
            offset = ladderFacing(world, entity.getBlockPos());
        } else if (inShaft && adjacent && !inColumn) {
            entity.getMoveControl().moveTo(entity.getX(), y, entity.getZ(), speed);
            Vec3d v = entity.getVelocity();
            double vx = MathHelper.clamp(node.getX() + 0.5 - entity.getX(), -0.15, 0.15);
            double vz = MathHelper.clamp(node.getZ() + 0.5 - entity.getZ(), -0.15, 0.15);
            entity.horizontalCollision = false;
            entity.setVelocity(vx, v.y, vz);
            return;
        } else {
            return;
        }
        if (offset != null) {
            cx += offset.getOffsetX() * 0.08;
            cz += offset.getOffsetZ() * 0.08;
        }
        double dy = node.getY() - y;
        if (!inShaft || Math.abs(dy) <= 0.05) {
            entity.getMoveControl().moveTo(cx, node.getY(), cz, speed);
            return;
        }
        entity.getMoveControl().moveTo(entity.getX(), y, entity.getZ(), speed);
        Vec3d v = entity.getVelocity();
        double vx = MathHelper.clamp((cx - entity.getX()) * 0.5, -0.1, 0.1);
        double vz = MathHelper.clamp((cz - entity.getZ()) * 0.5, -0.1, 0.1);
        if (dy > 0) {
            entity.setVelocity(vx, Math.max(v.y, 0.2), vz);
        } else {
            entity.horizontalCollision = false;
            entity.setVelocity(vx, entity.isClimbing() ? Math.min(v.y, -0.15) : v.y, vz);
        }
    }

    private static Direction ladderFacing(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!state.isIn(BlockTags.CLIMBABLE)) state = world.getBlockState(pos.down());
        return state.contains(LadderBlock.FACING) && state.isIn(BlockTags.CLIMBABLE) ? state.get(LadderBlock.FACING) : null;
    }

    private static void descend(MobEntity entity, Vec3d v) {
        entity.horizontalCollision = false;
        entity.setVelocity(v.x, Math.min(v.y, -0.15), v.z);
    }

    private static void openTrapdoors(ServerWorld world, MobEntity entity, Path path) {
        int index = path.getCurrentNodeIndex();
        for (int i = index; i < Math.min(index + 2, path.getLength()); i++) {
            BlockPos p = path.getNodePos(i);
            BlockState state = world.getBlockState(p);
            if (!state.isIn(BlockTags.WOODEN_TRAPDOORS) || !shaft(world, p) || !p.isWithinDistance(entity.getPos(), 2.5)) continue;
            Direction ladder = ladderFacing(world, p);
            BlockState wanted = state.with(TrapdoorBlock.OPEN, true);
            if (ladder != null) wanted = wanted.with(TrapdoorBlock.FACING, ladder);
            Map<BlockPos, Opened> opened = OPENED.computeIfAbsent(world, w -> new HashMap<>());
            Opened previous = opened.get(p);
            if (state != wanted) {
                world.setBlockState(p, wanted, Block.NOTIFY_LISTENERS);
                if (!state.get(TrapdoorBlock.OPEN)) {
                    world.playSound(null, p, SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 1.0f, 1.0f);
                    world.emitGameEvent(entity, GameEvent.BLOCK_OPEN, p);
                }
            } else if (previous == null) {
                continue;
            }
            opened.put(p.toImmutable(), new Opened(previous != null ? previous.original() : state, world.getTime()));
        }
    }

    private static void closeTrapdoors(ServerWorld world) {
        Map<BlockPos, Opened> opened = OPENED.get(world);
        if (opened == null || opened.isEmpty()) return;
        long now = world.getTime();
        Iterator<Map.Entry<BlockPos, Opened>> it = opened.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Opened> e = it.next();
            if (now - e.getValue().time() < CLOSE_DELAY) continue;
            BlockPos p = e.getKey();
            if (!world.isChunkLoaded(p)) {
                it.remove();
                continue;
            }
            Box passage = new Box(p).expand(0.5, 2.0, 0.5);
            if (!world.getEntitiesByClass(LivingEntity.class, passage,
                    en -> en.isAlive() && en.getBlockX() == p.getX() && en.getBlockZ() == p.getZ()).isEmpty()) continue;
            restore(world, p, e.getValue());
            it.remove();
        }
    }

    private static void restore(ServerWorld world, BlockPos p, Opened opened) {
        BlockState state = world.getBlockState(p);
        BlockState original = opened.original();
        if (state.isIn(BlockTags.WOODEN_TRAPDOORS) && state.get(TrapdoorBlock.OPEN) && state.getBlock() == original.getBlock()) {
            world.setBlockState(p, original, Block.NOTIFY_LISTENERS);
            if (!original.get(TrapdoorBlock.OPEN)) {
                world.playSound(null, p, SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 1.0f, 1.0f);
                world.emitGameEvent(null, GameEvent.BLOCK_CLOSE, p);
            }
        }
    }
}
