package com.maitreyoshi.mcavie.work.tasks;

import com.google.common.collect.ImmutableMap;
import com.maitreyoshi.mcavie.path.DoorKeeper;
import com.maitreyoshi.mcavie.village.School;
import com.maitreyoshi.mcavie.work.block.SeatEntity;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.task.MultiTickTask;
import net.minecraft.server.world.ServerWorld;

public class AttendClassTask extends MultiTickTask<VillagerEntityMCA> {
    private int ticks;
    private final ClassWalk walk = new ClassWalk();

    public AttendClassTask() {
        super(ImmutableMap.of(), 1200);
    }

    @Override
    protected boolean shouldRun(ServerWorld world, VillagerEntityMCA villager) {
        return School.attendance(villager) != null;
    }

    @Override
    protected boolean shouldKeepRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        return School.attendance(villager) != null;
    }

    @Override
    protected void run(ServerWorld world, VillagerEntityMCA villager, long time) {
        ticks = 0;
    }

    @Override
    protected void keepRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        School.Attendance attendance = School.attendance(villager);
        if (attendance == null) {
            return;
        }
        DoorKeeper.takeOver(world, villager);
        if (ticks++ % TeachClassTask.STEP != 0) {
            return;
        }
        boolean seated = villager.getVehicle() instanceof SeatEntity;
        attendance.arrived = seated || walk.step(world, villager, attendance.seat.stand(), School.inRoom(attendance.teacher, villager.getBlockPos()));
        if (!attendance.arrived) {
            return;
        }
        if (!seated && attendance.seat.chair() != null) {
            SeatEntity.sit(world, villager, attendance.seat.chair(), attendance.seat.stand(), attendance.board);
        }
        villager.getBrain().forget(MemoryModuleType.WALK_TARGET);
        villager.getNavigation().stop();
        villager.lookAt(attendance.board.up());
    }

    @Override
    protected void finishRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        villager.getBrain().forget(MemoryModuleType.WALK_TARGET);
        villager.getBrain().forget(MemoryModuleType.LOOK_TARGET);
    }
}
