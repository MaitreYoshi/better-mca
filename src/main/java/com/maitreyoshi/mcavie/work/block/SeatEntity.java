package com.maitreyoshi.mcavie.work.block;

import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class SeatEntity extends Entity {
    private static final double HIP = 0.30;

    @Nullable
    private BlockPos access;

    public SeatEntity(EntityType<? extends SeatEntity> type, Level world) {
        super(type, world);
        noPhysics = true;
        setNoGravity(true);
    }

    public static boolean sit(ServerLevel world, VillagerEntityMCA villager, BlockPos chair, BlockPos access, BlockPos lookAt) {
        if (!Chairs.isChair(world, chair) || !world.getEntitiesOfClass(SeatEntity.class, new net.minecraft.world.phys.AABB(chair), Entity::isVehicle).isEmpty()) {
            return false;
        }
        Direction front = Chairs.front(world, chair);
        double shift = front == null ? 0 : 0.12;
        float yaw = front != null ? front.toYRot()
                : (float) (Mth.atan2(lookAt.getZ() - chair.getZ(), lookAt.getX() - chair.getX()) * 180 / Math.PI) - 90;
        SeatEntity seat = new SeatEntity(WorkBlocks.SEAT, world);
        seat.access = access;
        seat.snapTo(chair.getX() + 0.5 + (front == null ? 0 : front.getStepX() * shift), chair.getY() + Chairs.height(world, chair),
                chair.getZ() + 0.5 + (front == null ? 0 : front.getStepZ() * shift), yaw, 0);
        if (!world.addFreshEntity(seat)) {
            return false;
        }
        if (!villager.startRiding(seat, true, true)) {
            seat.discard();
            return false;
        }
        return true;
    }

    public static void standUp(VillagerEntityMCA villager) {
        if (villager.getVehicle() instanceof SeatEntity seat) {
            villager.stopRiding();
            seat.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        boolean used = getFirstPassenger() instanceof VillagerEntityMCA villager
                && com.maitreyoshi.mcavie.village.School.attendance(villager) != null;
        if (!isVehicle() || !used && tickCount > 60 || tickCount % 20 == 0 && !Chairs.isChair(level(), blockPosition())) {
            ejectPassengers();
            discard();
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction positionUpdater) {
        if (!hasPassenger(passenger)) {
            return;
        }
        positionUpdater.accept(passenger, getX(), getY() - passenger.getBbHeight() * HIP, getZ());
        passenger.setYBodyRot(getYRot());
        float head = Mth.clamp(Mth.wrapDegrees(passenger.getYHeadRot() - getYRot()), -75, 75);
        passenger.setYHeadRot(getYRot() + head);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return access != null ? Vec3.atBottomCenterOf(access) : Vec3.atBottomCenterOf(blockPosition().above());
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        access = input.getLong("access").map(BlockPos::of).orElse(null);
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        if (access != null) {
            output.putLong("access", access.asLong());
        }
    }
}
