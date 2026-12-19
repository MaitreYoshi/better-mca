package com.maitreyoshi.mcavie.work.tasks;

import com.google.common.collect.ImmutableMap;
import com.maitreyoshi.mcavie.path.DoorKeeper;
import com.maitreyoshi.mcavie.village.School;
import com.maitreyoshi.mcavie.work.WorkGesture;
import com.maitreyoshi.mcavie.work.WorkManager;
import com.maitreyoshi.mcavie.work.WorkStatus;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.task.MultiTickTask;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.List;

public class TeachClassTask extends MultiTickTask<VillagerEntityMCA> {
    static final int STEP = 10;

    private int ticks;
    private final ClassWalk walk = new ClassWalk();
    private BlockPos stroll;
    private long strollUntil;

    public TeachClassTask() {
        super(ImmutableMap.of(), 1200);
    }

    @Override
    protected boolean shouldRun(ServerWorld world, VillagerEntityMCA villager) {
        return WorkManager.isWorking(villager) && School.isTeaching(villager) && !DepositTask.shouldDeposit(world, villager);
    }

    @Override
    protected boolean shouldKeepRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        return shouldRun(world, villager);
    }

    @Override
    protected void run(ServerWorld world, VillagerEntityMCA villager, long time) {
        ticks = 0;
    }

    @Override
    protected void keepRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        School.Room room = School.lesson(villager);
        if (room == null) {
            return;
        }
        DoorKeeper.takeOver(world, villager);
        if (ticks++ % STEP != 0) {
            return;
        }
        boolean classTime = School.isClassTime(world);
        if (!walk.step(world, villager, classTime ? room.teacher() : stroll(world, villager, room),
                School.inRoom(villager.getUuid(), villager.getBlockPos()))) {
            WorkManager.setStatus(villager, WorkStatus.TRAVELING);
            WorkManager.setGesture(villager, WorkGesture.NONE);
            return;
        }
        if (!classTime) {
            AbstractJobTask.arrive(villager, WorkGesture.NONE);
            return;
        }
        AbstractJobTask.arrive(villager, WorkGesture.TEACH);
        List<VillagerEntityMCA> pupils = School.pupils(world, villager.getUuid());
        if (pupils.isEmpty()) {
            villager.lookAt(room.seats().get(0).stand().up());
            return;
        }
        if (ticks % 60 == 1) {
            villager.lookAt(pupils.get(villager.getRandom().nextInt(pupils.size())).getBlockPos().up());
            villager.swingHand(Hand.MAIN_HAND);
            world.spawnParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getBodyY(1.0), villager.getZ(), 8, 0.3, 0.3, 0.3, 0.3);
            world.playSound(null, villager.getBlockPos(), SoundEvents.ITEM_BOOK_PAGE_TURN, SoundCategory.NEUTRAL, 0.6F, 1.0F);
        }
        for (VillagerEntityMCA pupil : pupils) {
            School.attend(world, villager, pupil, STEP);
        }
    }

    private BlockPos stroll(ServerWorld world, VillagerEntityMCA villager, School.Room room) {
        if (stroll == null || world.getTime() >= strollUntil || !room.cells().contains(stroll)) {
            boolean desk = room.cells().isEmpty() || villager.getRandom().nextInt(3) == 0;
            stroll = desk ? room.teacher() : room.cells().get(villager.getRandom().nextInt(room.cells().size()));
            strollUntil = world.getTime() + 300 + villager.getRandom().nextInt(300);
        }
        return stroll;
    }

    @Override
    protected void finishRunning(ServerWorld world, VillagerEntityMCA villager, long time) {
        WorkManager.setGesture(villager, WorkGesture.NONE);
        villager.getBrain().forget(MemoryModuleType.WALK_TARGET);
        villager.getBrain().forget(MemoryModuleType.LOOK_TARGET);
    }
}
