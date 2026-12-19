package com.maitreyoshi.mcavie.path;

import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.village.School;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import java.util.HashMap;
import java.util.Map;

public final class DoorKeeper {
    private static final int INTERVAL = 10;
    private static final int HOLD_TICKS = 60;
    private static final Map<GlobalPos, Long> HELD = new HashMap<>();

    private DoorKeeper() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(DoorKeeper::tick);
        dev.architectury.event.events.common.LifecycleEvent.SERVER_STOPPING.register(server -> {
            HELD.keySet().forEach(door -> {
                ServerLevel world = server.getLevel(door.dimension());
                if (world != null) {
                    close(world, door.pos());
                }
            });
            HELD.clear();
        });
    }

    public static void hold(ServerLevel world, VillagerEntityMCA villager, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!isDoor(state)) {
            return;
        }
        keep(world, villager, pos, state);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState other = world.getBlockState(pos.relative(side));
            if (isDoor(other) && side.getAxis() != state.getValue(DoorBlock.FACING).getAxis()
                    && other.getValue(DoorBlock.FACING) == state.getValue(DoorBlock.FACING) && other.getValue(DoorBlock.HINGE) != state.getValue(DoorBlock.HINGE)) {
                keep(world, villager, pos.relative(side), other);
            }
        }
    }

    public static void takeOver(ServerLevel world, VillagerEntityMCA villager) {
        villager.getBrain().getMemoryInternal(MemoryModuleType.DOORS_TO_CLOSE).ifPresent(doors -> doors.removeIf(door -> {
            if (door.dimension() != world.dimension() || !isDoor(world.getBlockState(door.pos()))) {
                return false;
            }
            HELD.put(lower(world.dimension(), door.pos(), world.getBlockState(door.pos())), world.getGameTime() + HOLD_TICKS);
            return true;
        }));
    }

    private static void keep(ServerLevel world, VillagerEntityMCA villager, BlockPos pos, BlockState state) {
        if (!state.getValue(DoorBlock.OPEN)) {
            ((DoorBlock) state.getBlock()).setOpen(villager, world, state, pos, true);
        }
        HELD.put(lower(world.dimension(), pos, state), world.getGameTime() + HOLD_TICKS);
    }

    private static GlobalPos lower(ResourceKey<Level> world, BlockPos pos, BlockState state) {
        return GlobalPos.of(world, state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable());
    }

    private static boolean isDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand();
    }

    private static void tick(ServerLevel world) {
        long now = world.getGameTime();
        if (now % INTERVAL != 0 || HELD.isEmpty()) {
            return;
        }
        HELD.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey().pos();
            if (entry.getKey().dimension() != world.dimension() || now < entry.getValue()) {
                return false;
            }
            if (world.hasChunkAt(pos) && !world.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.4, 0, 0.4), DoorKeeper::isPassing).isEmpty()) {
                return false;
            }
            close(world, pos);
            return true;
        });
    }

    private static boolean isPassing(LivingEntity entity) {
        School.Attendance attendance = entity instanceof VillagerEntityMCA villager ? School.attendance(villager) : null;
        return entity.isAlive() && (attendance == null || !attendance.arrived);
    }

    private static void close(ServerLevel world, BlockPos pos) {
        if (!world.hasChunkAt(pos)) {
            return;
        }
        BlockState state = world.getBlockState(pos);
        if (isDoor(state) && state.getValue(DoorBlock.OPEN) && !state.getValue(DoorBlock.POWERED)) {
            ((DoorBlock) state.getBlock()).setOpen(null, world, state, pos, false);
        }
    }
}
