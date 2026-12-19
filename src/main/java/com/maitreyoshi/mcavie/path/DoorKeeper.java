package com.maitreyoshi.mcavie.path;

import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.village.School;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;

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
                ServerWorld world = server.getWorld(door.getDimension());
                if (world != null) {
                    close(world, door.getPos());
                }
            });
            HELD.clear();
        });
    }

    public static void hold(ServerWorld world, VillagerEntityMCA villager, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!isDoor(state)) {
            return;
        }
        keep(world, villager, pos, state);
        for (Direction side : Direction.Type.HORIZONTAL) {
            BlockState other = world.getBlockState(pos.offset(side));
            if (isDoor(other) && side.getAxis() != state.get(DoorBlock.FACING).getAxis()
                    && other.get(DoorBlock.FACING) == state.get(DoorBlock.FACING) && other.get(DoorBlock.HINGE) != state.get(DoorBlock.HINGE)) {
                keep(world, villager, pos.offset(side), other);
            }
        }
    }

    public static void takeOver(ServerWorld world, VillagerEntityMCA villager) {
        villager.getBrain().getOptionalMemory(MemoryModuleType.DOORS_TO_CLOSE).ifPresent(doors -> doors.removeIf(door -> {
            if (door.getDimension() != world.getRegistryKey() || !isDoor(world.getBlockState(door.getPos()))) {
                return false;
            }
            HELD.put(lower(world.getRegistryKey(), door.getPos(), world.getBlockState(door.getPos())), world.getTime() + HOLD_TICKS);
            return true;
        }));
    }

    private static void keep(ServerWorld world, VillagerEntityMCA villager, BlockPos pos, BlockState state) {
        if (!state.get(DoorBlock.OPEN)) {
            ((DoorBlock) state.getBlock()).setOpen(villager, world, state, pos, true);
        }
        HELD.put(lower(world.getRegistryKey(), pos, state), world.getTime() + HOLD_TICKS);
    }

    private static GlobalPos lower(RegistryKey<World> world, BlockPos pos, BlockState state) {
        return GlobalPos.create(world, state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos.toImmutable());
    }

    private static boolean isDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock door && door.getBlockSetType().canOpenByHand();
    }

    private static void tick(ServerWorld world) {
        long now = world.getTime();
        if (now % INTERVAL != 0 || HELD.isEmpty()) {
            return;
        }
        HELD.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey().getPos();
            if (entry.getKey().getDimension() != world.getRegistryKey() || now < entry.getValue()) {
                return false;
            }
            if (world.isChunkLoaded(pos) && !world.getEntitiesByClass(LivingEntity.class, new Box(pos).expand(0.4, 0, 0.4), DoorKeeper::isPassing).isEmpty()) {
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

    private static void close(ServerWorld world, BlockPos pos) {
        if (!world.isChunkLoaded(pos)) {
            return;
        }
        BlockState state = world.getBlockState(pos);
        if (isDoor(state) && state.get(DoorBlock.OPEN) && !state.get(DoorBlock.POWERED)) {
            ((DoorBlock) state.getBlock()).setOpen(null, world, state, pos, false);
        }
    }
}
