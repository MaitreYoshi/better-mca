package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.work.WorkManager;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.AgeState;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.Comparator;
import java.util.List;

public final class SickCare {
    private static final int SEARCH_RADIUS = 128;
    private static final double ARRIVED_SQ = 9;
    private static final int SEARCH_EVERY = 3;
    private static final double BABY_CARE_RANGE = 4;

    private SickCare() {
    }

    public static void update(VillagerEntityMCA villager, int step) {
        if (step % SEARCH_EVERY != 0 || villager.isSleeping() || villager.hasVehicle()
                || !(villager.getWorld() instanceof ServerWorld world) || !villager.isAlive()) {
            return;
        }
        if (!Wellbeing.isSick(world, villager.getUuid()) || WorkManager.getJob(villager) == Job.DOCTOR) {
            return;
        }
        if (villager.getAgeState() == AgeState.BABY) {
            boolean doctorHere = !world.getEntitiesByClass(VillagerEntityMCA.class, villager.getBoundingBox().expand(BABY_CARE_RANGE),
                    v -> v != villager && v.isAlive() && !v.isSleeping() && WorkManager.getJob(v) == Job.DOCTOR
                            && WorkManager.isWorking(v) && v.squaredDistanceTo(villager) <= BABY_CARE_RANGE * BABY_CARE_RANGE).isEmpty();
            if (doctorHere && Wellbeing.cure(villager)) {
                world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getBodyY(0.6), villager.getZ(), 12, 0.5, 0.6, 0.5, 0.05);
            }
            return;
        }
        List<VillagerEntityMCA> doctors = world.getEntitiesByClass(VillagerEntityMCA.class,
                villager.getBoundingBox().expand(SEARCH_RADIUS),
                v -> v != villager && v.isAlive() && !v.isSleeping() && WorkManager.getJob(v) == Job.DOCTOR && WorkManager.isWorking(v));
        VillagerEntityMCA doctor = doctors.stream().min(Comparator.comparingDouble(villager::squaredDistanceTo)).orElse(null);
        if (doctor == null || villager.squaredDistanceTo(doctor) <= ARRIVED_SQ) {
            return;
        }
        BlockPos target = doctor.getBlockPos();
        boolean already = villager.getBrain().getOptionalMemory(MemoryModuleType.WALK_TARGET)
                .map(w -> w.getLookTarget().getBlockPos().getSquaredDistance(target) <= 16).orElse(false);
        if (!already) {
            villager.moveTowards(target);
        }
    }
}
