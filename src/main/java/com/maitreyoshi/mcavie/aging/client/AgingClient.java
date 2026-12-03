package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.aging.AgeHolder;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import net.conczin.mca.client.model.VillagerEntityBaseModelMCA;
import net.conczin.mca.client.render.VillagerEntityMCARenderer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.model.ModelPart;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class AgingClient {
    private AgingClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Aging.AGE, (client, handler, buf, responseSender) -> {
            int id = buf.readVarInt();
            int years = buf.readVarInt();
            client.execute(() -> {
                if (client.world != null && client.world.getEntityById(id) instanceof AgeHolder holder) {
                    holder.mcavie$setAgeYears(years);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Aging.CONFIG, (client, handler, buf, responseSender) -> {
            String json = buf.readString(1 << 16);
            client.execute(() -> AgingConfig.applyRemote(json));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AgingConfig.load());
    }

    public static void addLayers(net.minecraft.client.render.entity.EntityRenderer<?> renderer, net.minecraft.client.render.item.HeldItemRenderer heldItemRenderer) {
        if (renderer instanceof VillagerEntityMCARenderer villagerRenderer) {
            com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker features = (com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker) villagerRenderer;
            features.mcavie$addFeature(new AgingLayer(villagerRenderer));
            features.mcavie$addFeature(new CaneLayer(villagerRenderer, heldItemRenderer));
        }
    }

    @SuppressWarnings("unchecked")
    public static void addPlayerLayers(net.minecraft.client.render.entity.EntityRenderer<?> renderer, net.minecraft.client.render.item.HeldItemRenderer heldItemRenderer) {
        if (renderer instanceof net.minecraft.client.render.entity.PlayerEntityRenderer player) {
            ((com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker) player).mcavie$addFeature(new PlayerAgingLayer(player));
            ((com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker) player).mcavie$addFeature(new PlayerCaneLayer(player, heldItemRenderer));
        }
    }

    public static float hash(UUID uuid, int salt) {
        long h = uuid.getMostSignificantBits() * 0x9E3779B97F4A7C15L + uuid.getLeastSignificantBits() + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return ((h >>> 40) & 0xFFFF) / (float) 0x10000;
    }

    public static float greyAmount(VillagerEntityMCA villager) {
        AgingConfig config = AgingConfig.get();
        if (!config.greyHair) {
            return 0;
        }
        return config.greyStrength * AgingConfig.progress(Aging.years(villager), config.greyStartAge, config.whiteAge);
    }

    public static float[] greyHair(float[] color, float amount) {
        float[] grey = {0.58f, 0.58f, 0.57f};
        float[] white = {0.93f, 0.93f, 0.91f};
        float[] result = new float[3];
        for (int i = 0; i < 3; i++) {
            result[i] = amount <= 0.6f
                    ? MathHelper.lerp(amount / 0.6f, color[i], grey[i])
                    : MathHelper.lerp((amount - 0.6f) / 0.4f, grey[i], white[i]);
        }
        return result;
    }

    public static float stoopAmount(VillagerEntityMCA villager) {
        AgingConfig config = AgingConfig.get();
        int years = Aging.years(villager);
        if (!config.stoop || years < config.stoopStartAge) {
            return 0;
        }
        return 0.4f + 0.6f * AgingConfig.progress(years, config.stoopStartAge, config.stoopFullAge);
    }

    @Nullable
    public static Arm caneArm(VillagerEntityMCA villager) {
        AgingConfig config = AgingConfig.get();
        if (!config.cane || Aging.years(villager) < config.caneAge
                || villager.isSleeping() || villager.hasVehicle() || villager.isSwimming() || villager.isBaby()) {
            return null;
        }
        Arm main = villager.getMainArm();
        if (villager.getMainHandStack().isEmpty()) {
            return main;
        }
        return villager.getOffHandStack().isEmpty() ? main.getOpposite() : null;
    }

    /** Dos voûté et bras de la canne d'un joueur âgé (apparence MCA). */
    public static void posePlayer(net.minecraft.client.render.entity.model.PlayerEntityModel<?> model, net.minecraft.entity.player.PlayerEntity player) {
        if (!(net.conczin.mca.client.model.CommonVillagerModel.getVillager(player) instanceof VillagerEntityMCA look) || Aging.years(look) < 0) {
            return;
        }
        float stoop = stoopAmount(look);
        boolean free = !player.isSleeping() && !player.hasVehicle() && !player.isInSneakingPose()
                && !player.isSwimming() && !player.isFallFlying();
        float angle = free ? stoop * AgingConfig.get().stoopDegrees * MathHelper.RADIANS_PER_DEGREE : 0;
        if (angle > 0) {
            float sin = MathHelper.sin(angle);
            float cos = MathHelper.cos(angle);
            model.head.pivotZ = -4 * sin;
            model.body.pitch += angle;
            model.head.pivotY += 2 * sin;
            model.rightArm.pivotZ += 2 * sin;
            model.leftArm.pivotZ += 2 * sin;
            model.rightLeg.pivotZ += 12 * sin;
            model.leftLeg.pivotZ += 12 * sin;
            model.rightLeg.pivotY -= 12 * (1 - cos);
            model.leftLeg.pivotY -= 12 * (1 - cos);
        }
        AgingConfig config = AgingConfig.get();
        if (free && config.cane && Aging.years(look) >= config.caneAge) {
            Arm main = player.getMainArm();
            Arm cane = player.getMainHandStack().isEmpty() ? main : player.getOffHandStack().isEmpty() ? main.getOpposite() : null;
            if (cane != null && (cane != main || model.handSwingProgress <= 0)) {
                net.minecraft.client.model.ModelPart arm = cane == Arm.LEFT ? model.leftArm : model.rightArm;
                arm.pitch = -0.15f;
                arm.yaw = 0;
                arm.roll = 0;
            }
        }
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftPants.copyTransform(model.leftLeg);
        model.rightPants.copyTransform(model.rightLeg);
    }

    public static void pose(VillagerEntityBaseModelMCA<?> model, VillagerEntityMCA villager) {
        float stoop = stoopAmount(villager);
        boolean free = !villager.isSleeping() && !villager.hasVehicle() && !villager.isInSneakingPose()
                && !villager.isSwimming() && !villager.isFallFlying();
        float angle = free ? stoop * AgingConfig.get().stoopDegrees * MathHelper.RADIANS_PER_DEGREE
                + com.maitreyoshi.mcavie.work.client.WorkPoses.lean(villager) : 0;
        float sin = MathHelper.sin(angle);
        float cos = MathHelper.cos(angle);
        model.head.pivotZ = -4 * sin;
        if (angle > 0) {
            model.body.pitch += angle;
            model.head.pivotY += 2 * sin;
            model.rightArm.pivotZ += 2 * sin;
            model.leftArm.pivotZ += 2 * sin;
            model.rightLeg.pivotZ += 12 * sin;
            model.leftLeg.pivotZ += 12 * sin;
            model.rightLeg.pivotY -= 12 * (1 - cos);
            model.leftLeg.pivotY -= 12 * (1 - cos);
            for (ModelPart part : model.getBreastParts()) {
                float y = part.pivotY;
                float z = part.pivotZ;
                part.pivotY = y * cos - z * sin;
                part.pivotZ = y * sin + z * cos;
                part.pitch += angle;
            }
        }
        model.hat.copyTransform(model.head);

        Arm caneArm = free ? caneArm(villager) : null;
        if (caneArm != null && (caneArm != villager.getMainArm() || model.handSwingProgress <= 0)) {
            ModelPart arm = caneArm == Arm.LEFT ? model.leftArm : model.rightArm;
            arm.pitch = -0.15f;
            arm.yaw = 0;
            arm.roll = 0;
        }
    }

    public static float shrink(VillagerEntityMCA villager) {
        return 1 - AgingConfig.get().shrinkMax * stoopAmount(villager);
    }
}
