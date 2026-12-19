package com.maitreyoshi.mcavie.work.tasks;

import com.google.common.collect.ImmutableMap;
import com.maitreyoshi.mcavie.path.DoorKeeper;
import com.maitreyoshi.mcavie.village.School;
import com.maitreyoshi.mcavie.work.block.SeatEntity;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class AttendClassTask extends Behavior<VillagerEntityMCA> {
    private int ticks;
    private final ClassWalk walk = new ClassWalk();

    public AttendClassTask() {
        super(ImmutableMap.of(), 1200);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel world, VillagerEntityMCA villager) {
        return School.attendance(villager) != null;
    }

    @Override
    protected boolean canStillUse(ServerLevel world, VillagerEntityMCA villager, long time) {
        return School.attendance(villager) != null;
    }

    @Override
    protected void start(ServerLevel world, VillagerEntityMCA villager, long time) {
        ticks = 0;
    }

    @Override
    protected void tick(ServerLevel world, VillagerEntityMCA villager, long time) {
        School.Attendance attendance = School.attendance(villager);
        if (attendance == null) {
            return;
        }
        DoorKeeper.takeOver(world, villager);
        if (ticks++ % TeachClassTask.STEP != 0) {
            return;
        }
        boolean seated = villager.getVehicle() instanceof SeatEntity;
        attendance.arrived = seated || walk.step(world, villager, attendance.seat.stand(), School.inRoom(attendance.teacher, villager.blockPosition()));
        if (!attendance.arrived) {
            return;
        }
        if (!seated && attendance.seat.chair() != null) {
            SeatEntity.sit(world, villager, attendance.seat.chair(), attendance.seat.stand(), attendance.board);
        }
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getNavigation().stop();
        villager.lookAt(attendance.board.above());
    }

    @Override
    protected void stop(ServerLevel world, VillagerEntityMCA villager, long time) {
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }
}
