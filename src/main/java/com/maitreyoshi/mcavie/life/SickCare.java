package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.work.WorkManager;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

import java.util.Comparator;
import java.util.List;

public final class SickCare {
    private static final int SEARCH_RADIUS = 128;
    private static final double ARRIVED_SQ = 9;
    private static final int SEARCH_EVERY = 3;

    private SickCare() {
    }

    public static void update(VillagerEntityMCA villager, int step) {
        if (step % SEARCH_EVERY != 0 || villager.isSleeping() || villager.isPassenger()
                || !(villager.level() instanceof ServerLevel world) || !villager.isAlive()) {
            return;
        }
        if (!Wellbeing.isSick(world, villager.getUUID()) || WorkManager.getJob(villager) == Job.DOCTOR) {
            return;
        }
        List<VillagerEntityMCA> doctors = world.getEntitiesOfClass(VillagerEntityMCA.class,
                villager.getBoundingBox().inflate(SEARCH_RADIUS),
                v -> v != villager && v.isAlive() && !v.isSleeping() && WorkManager.getJob(v) == Job.DOCTOR && WorkManager.isWorking(v));
        VillagerEntityMCA doctor = doctors.stream().min(Comparator.comparingDouble(villager::distanceToSqr)).orElse(null);
        if (doctor == null || villager.distanceToSqr(doctor) <= ARRIVED_SQ) {
            return;
        }
        BlockPos target = doctor.blockPosition();
        boolean already = villager.getBrain().getMemoryInternal(MemoryModuleType.WALK_TARGET)
                .map(w -> w.getTarget().currentBlockPosition().distSqr(target) <= 16).orElse(false);
        if (!already) {
            villager.moveTowards(target);
        }
    }
}
