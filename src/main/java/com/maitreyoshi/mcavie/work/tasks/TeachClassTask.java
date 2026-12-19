package com.maitreyoshi.mcavie.work.tasks;

import com.google.common.collect.ImmutableMap;
import com.maitreyoshi.mcavie.path.DoorKeeper;
import com.maitreyoshi.mcavie.village.School;
import com.maitreyoshi.mcavie.work.WorkGesture;
import com.maitreyoshi.mcavie.work.WorkManager;
import com.maitreyoshi.mcavie.work.WorkStatus;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import java.util.List;

public class TeachClassTask extends Behavior<VillagerEntityMCA> {
    static final int STEP = 10;

    private int ticks;
    private final ClassWalk walk = new ClassWalk();
    private BlockPos stroll;
    private long strollUntil;

    public TeachClassTask() {
        super(ImmutableMap.of(), 1200);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel world, VillagerEntityMCA villager) {
        return WorkManager.isWorking(villager) && School.isTeaching(villager) && !DepositTask.shouldDeposit(world, villager);
    }

    @Override
    protected boolean canStillUse(ServerLevel world, VillagerEntityMCA villager, long time) {
        return checkExtraStartConditions(world, villager);
    }

    @Override
    protected void start(ServerLevel world, VillagerEntityMCA villager, long time) {
        ticks = 0;
    }

    @Override
    protected void tick(ServerLevel world, VillagerEntityMCA villager, long time) {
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
                School.inRoom(villager.getUUID(), villager.blockPosition()))) {
            WorkManager.setStatus(villager, WorkStatus.TRAVELING);
            WorkManager.setGesture(villager, WorkGesture.NONE);
            return;
        }
        if (!classTime) {
            AbstractJobTask.arrive(villager, WorkGesture.NONE);
            return;
        }
        AbstractJobTask.arrive(villager, WorkGesture.TEACH);
        List<VillagerEntityMCA> pupils = School.pupils(world, villager.getUUID());
        if (pupils.isEmpty()) {
            villager.lookAt(room.seats().get(0).stand().above());
            return;
        }
        if (ticks % 60 == 1) {
            villager.lookAt(pupils.get(villager.getRandom().nextInt(pupils.size())).blockPosition().above());
            villager.swing(InteractionHand.MAIN_HAND);
            world.sendParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY(1.0), villager.getZ(), 8, 0.3, 0.3, 0.3, 0.3);
            world.playSound(null, villager.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.6F, 1.0F);
        }
        for (VillagerEntityMCA pupil : pupils) {
            School.attend(world, villager, pupil, STEP);
        }
    }

    private BlockPos stroll(ServerLevel world, VillagerEntityMCA villager, School.Room room) {
        if (stroll == null || world.getGameTime() >= strollUntil || !room.cells().contains(stroll)) {
            boolean desk = room.cells().isEmpty() || villager.getRandom().nextInt(3) == 0;
            stroll = desk ? room.teacher() : room.cells().get(villager.getRandom().nextInt(room.cells().size()));
            strollUntil = world.getGameTime() + 300 + villager.getRandom().nextInt(300);
        }
        return stroll;
    }

    @Override
    protected void stop(ServerLevel world, VillagerEntityMCA villager, long time) {
        WorkManager.setGesture(villager, WorkGesture.NONE);
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }
}
