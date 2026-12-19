package com.maitreyoshi.mcavie.work.tasks;

import com.maitreyoshi.mcavie.path.DoorKeeper;
import com.maitreyoshi.mcavie.path.HomeEntrance;
import com.maitreyoshi.mcavie.village.School;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

final class ClassWalk {
    private static final int GIVE_UP_TICKS = 2400;
    private static final int NEAR_TICKS = 200;
    private static final int STUCK_TICKS = 200;
    private static final double JOSTLED_SQ = 1.5 * 1.5;
    private static final double DOOR_REACH_SQ = 3.5 * 3.5;

    private BlockPos target;
    private int travel;
    private int near;
    private boolean settled;
    private List<BlockPos> route;
    private int index;
    private long since;
    private long nextSearch;

    boolean step(ServerWorld world, VillagerEntityMCA villager, BlockPos pos, boolean inRoom) {
        if (!pos.equals(target)) {
            target = pos;
            travel = 0;
            near = 0;
            settled = false;
            route = null;
            nextSearch = 0;
        }
        double distance = villager.squaredDistanceTo(Vec3d.ofBottomCenter(pos));
        settled &= inRoom && distance <= JOSTLED_SQ;
        if (settled || distance <= 0.5) {
            settled = inRoom;
            travel = 0;
            near = 0;
            route = null;
            return true;
        }
        if (distance > 9.0 || !inRoom) {
            near = 0;
        } else if (near >= NEAR_TICKS) {
            return true;
        } else {
            near += TeachClassTask.STEP;
        }
        if (inRoom) {
            route = null;
        }
        BlockPos next = inRoom ? pos : follow(world, villager, pos);
        int close = next.equals(pos) ? 0 : 1;
        WalkTarget current = villager.getBrain().getOptionalMemory(MemoryModuleType.WALK_TARGET).orElse(null);
        if (current == null || !current.getLookTarget().getBlockPos().equals(next)) {
            villager.getBrain().forget(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            villager.moveTowards(next, 0.5F, close);
        }
        travel += TeachClassTask.STEP;
        if (travel > GIVE_UP_TICKS) {
            travel = 0;
            route = null;
            School.giveUp(villager);
        }
        return false;
    }

    private BlockPos follow(ServerWorld world, VillagerEntityMCA villager, BlockPos pos) {
        long now = world.getTime();
        if (route == null) {
            if (now >= nextSearch && HomeEntrance.search(world, villager, pos, points -> {
                if (points != null && !points.isEmpty() && pos.equals(target)) {
                    route = points;
                    index = 0;
                    since = world.getTime();
                }
            })) {
                nextSearch = now + STUCK_TICKS;
            }
            return pos;
        }
        BlockPos at = villager.getBlockPos();
        while (index < route.size() - 1 && (isDoor(world, route.get(index)) || reached(at, route.get(index)))) {
            index++;
            since = now;
        }
        for (int i = Math.max(0, index - 2); i <= Math.min(route.size() - 1, index + 1); i++) {
            if (route.get(i).getSquaredDistance(villager.getPos()) <= DOOR_REACH_SQ) {
                DoorKeeper.hold(world, villager, route.get(i));
            }
        }
        BlockPos next = route.get(index);
        if (now - since > STUCK_TICKS) {
            route = null;
            nextSearch = 0;
        }
        return next;
    }

    private static boolean isDoor(ServerWorld world, BlockPos pos) {
        return world.getBlockState(pos).getBlock() instanceof net.minecraft.block.DoorBlock;
    }

    private static boolean reached(BlockPos at, BlockPos point) {
        int dx = at.getX() - point.getX();
        int dz = at.getZ() - point.getZ();
        return dx * dx + dz * dz <= 2 && Math.abs(at.getY() - point.getY()) <= 1;
    }
}
