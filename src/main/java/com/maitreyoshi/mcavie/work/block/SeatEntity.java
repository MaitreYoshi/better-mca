package com.maitreyoshi.mcavie.work.block;

import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class SeatEntity extends Entity {
    private static final double HIP = 0.30;

    @Nullable
    private BlockPos access;

    public SeatEntity(EntityType<? extends SeatEntity> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    public static boolean sit(ServerWorld world, VillagerEntityMCA villager, BlockPos chair, BlockPos access, BlockPos lookAt) {
        if (!Chairs.isChair(world, chair) || !world.getEntitiesByClass(SeatEntity.class, new net.minecraft.util.math.Box(chair), Entity::hasPassengers).isEmpty()) {
            return false;
        }
        Direction front = Chairs.front(world, chair);
        double shift = front == null ? 0 : 0.12;
        float yaw = front != null ? front.asRotation()
                : (float) (MathHelper.atan2(lookAt.getZ() - chair.getZ(), lookAt.getX() - chair.getX()) * 180 / Math.PI) - 90;
        SeatEntity seat = new SeatEntity(WorkBlocks.SEAT, world);
        seat.access = access;
        seat.refreshPositionAndAngles(chair.getX() + 0.5 + (front == null ? 0 : front.getOffsetX() * shift), chair.getY() + Chairs.height(world, chair),
                chair.getZ() + 0.5 + (front == null ? 0 : front.getOffsetZ() * shift), yaw, 0);
        if (!world.spawnEntity(seat)) {
            return false;
        }
        if (!villager.startRiding(seat, true)) {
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
        if (getWorld().isClient) {
            return;
        }
        boolean used = getFirstPassenger() instanceof VillagerEntityMCA villager
                && com.maitreyoshi.mcavie.village.School.attendance(villager) != null;
        if (!hasPassengers() || !used && age > 60 || age % 20 == 0 && !Chairs.isChair(getWorld(), getBlockPos())) {
            removeAllPassengers();
            discard();
        }
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater positionUpdater) {
        if (!hasPassenger(passenger)) {
            return;
        }
        positionUpdater.accept(passenger, getX(), getY() - passenger.getHeight() * HIP, getZ());
        passenger.setBodyYaw(getYaw());
        float head = MathHelper.clamp(MathHelper.wrapDegrees(passenger.getHeadYaw() - getYaw()), -75, 75);
        passenger.setHeadYaw(getYaw() + head);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return access != null ? Vec3d.ofBottomCenter(access) : Vec3d.ofBottomCenter(getBlockPos().up());
    }

    @Override
    protected void initDataTracker() {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        access = nbt.contains("access") ? BlockPos.fromLong(nbt.getLong("access")) : null;
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        if (access != null) {
            nbt.putLong("access", access.asLong());
        }
    }
}
