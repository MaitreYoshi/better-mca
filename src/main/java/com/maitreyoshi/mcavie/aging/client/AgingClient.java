package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.aging.AgeHolder;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import net.conczin.mca.client.model.VillagerEntityBaseModelMCA;
import net.conczin.mca.client.model.VillagerEntityModelMCA;
import net.conczin.mca.client.render.VillagerRenderState;
import net.conczin.mca.client.render.VillagerStateHolder;
import net.conczin.mca.client.render.VillagerVisuals;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.conczin.mca.client.render.VillagerEntityMCARenderer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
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
                if (client.level != null && client.level.getEntity(id) instanceof AgeHolder holder) {
                    holder.mcavie$setAgeYears(years);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Aging.CONFIG, (client, handler, buf, responseSender) -> {
            String json = buf.readUtf(1 << 16);
            client.execute(() -> AgingConfig.applyRemote(json));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AgingConfig.load());
    }

    @SuppressWarnings("unchecked")
    public static void addLayers(net.minecraft.client.renderer.entity.EntityRenderer<?, ?> renderer) {
        if (renderer instanceof VillagerEntityMCARenderer villagerRenderer) {
            com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker features = (com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker) villagerRenderer;
            RenderLayerParent<VillagerRenderState, VillagerEntityModelMCA> parent = (RenderLayerParent<VillagerRenderState, VillagerEntityModelMCA>) (Object) villagerRenderer;
            features.mcavie$addFeature(new AgingLayer(parent));
            features.mcavie$addFeature(new CaneLayer(parent));
        }
    }

    public static void addPlayerLayers(net.minecraft.client.renderer.entity.player.AvatarRenderer<?> renderer) {
        com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker features = (com.maitreyoshi.mcavie.mixin.compat.client.LivingEntityRendererInvoker) renderer;
        features.mcavie$addFeature(new PlayerAgingLayer(renderer));
        features.mcavie$addFeature(new PlayerCaneLayer(renderer));
    }

    /** Joueur affiché par cet état de rendu. */
    @Nullable
    public static net.minecraft.world.entity.player.Player player(Object state) {
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        return level != null && state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar
                && level.getEntity(avatar.id) instanceof net.minecraft.world.entity.player.Player player ? player : null;
    }

    /** Apparence MCA d'un joueur dont l'âge est connu. */
    @Nullable
    public static VillagerEntityMCA look(@Nullable net.minecraft.world.entity.player.Player player) {
        return player != null && net.conczin.mca.MCAClient.getPlayerData(player.getUUID()).orElse(null) instanceof VillagerEntityMCA look
                && Aging.years(look) >= 0 ? look : null;
    }

    @Nullable
    public static VillagerEntityMCA villager(Object state) {
        if (!(state instanceof VillagerStateHolder holder)) {
            return null;
        }
        VillagerVisuals visuals = holder.mca$getVisuals();
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (visuals == null || level == null) {
            return null;
        }
        return level.getEntity(visuals.entityId()) instanceof VillagerEntityMCA villager ? villager : null;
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
                    ? Mth.lerp(amount / 0.6f, color[i], grey[i])
                    : Mth.lerp((amount - 0.6f) / 0.4f, grey[i], white[i]);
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
    public static HumanoidArm caneArm(VillagerEntityMCA villager) {
        AgingConfig config = AgingConfig.get();
        if (!config.cane || Aging.years(villager) < config.caneAge
                || villager.isSleeping() || villager.isPassenger() || villager.isSwimming() || villager.isBaby()) {
            return null;
        }
        HumanoidArm main = villager.getMainArm();
        if (villager.getMainHandItem().isEmpty()) {
            return main;
        }
        return villager.getOffhandItem().isEmpty() ? main.getOpposite() : null;
    }

    /** Bras de la canne d'un joueur âgé, ou null. */
    @Nullable
    public static HumanoidArm playerCaneArm(net.minecraft.world.entity.player.Player player, VillagerEntityMCA look) {
        AgingConfig config = AgingConfig.get();
        if (!config.cane || Aging.years(look) < config.caneAge || player.isSleeping() || player.isPassenger()
                || player.isSwimming() || player.isFallFlying()) {
            return null;
        }
        HumanoidArm main = player.getMainArm();
        return player.getMainHandItem().isEmpty() ? main : player.getOffhandItem().isEmpty() ? main.getOpposite() : null;
    }

    /** Dos voûté et bras de la canne d'un joueur âgé (apparence MCA). */
    public static void posePlayer(net.minecraft.client.model.player.PlayerModel model, net.minecraft.client.renderer.entity.state.AvatarRenderState state) {
        net.minecraft.world.entity.player.Player player = player(state);
        VillagerEntityMCA look = look(player);
        if (look == null) {
            return;
        }
        boolean free = !player.isSleeping() && !player.isPassenger() && !player.isCrouching()
                && !player.isSwimming() && !player.isFallFlying();
        float angle = free ? stoopAmount(look) * AgingConfig.get().stoopDegrees * Mth.DEG_TO_RAD : 0;
        if (angle > 0) {
            float sin = Mth.sin(angle);
            float cos = Mth.cos(angle);
            model.head.z = -4 * sin;
            model.body.xRot += angle;
            model.head.y += 2 * sin;
            model.rightArm.z += 2 * sin;
            model.leftArm.z += 2 * sin;
            model.rightLeg.z += 12 * sin;
            model.leftLeg.z += 12 * sin;
            model.rightLeg.y -= 12 * (1 - cos);
            model.leftLeg.y -= 12 * (1 - cos);
        }
        HumanoidArm cane = free ? playerCaneArm(player, look) : null;
        if (cane != null && (cane != player.getMainArm() || state.attackTime <= 0)) {
            ModelPart arm = cane == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
            arm.xRot = -0.15f;
            arm.yRot = 0;
            arm.zRot = 0;
        }
    }

    public static void pose(VillagerEntityBaseModelMCA model, VillagerEntityMCA villager, float attackTime) {
        float stoop = stoopAmount(villager);
        boolean free = !villager.isSleeping() && !villager.isPassenger() && !villager.isCrouching()
                && !villager.isSwimming() && !villager.isFallFlying();
        float angle = free ? stoop * AgingConfig.get().stoopDegrees * Mth.DEG_TO_RAD
                + com.maitreyoshi.mcavie.work.client.WorkPoses.lean(villager) : 0;
        float sin = Mth.sin(angle);
        float cos = Mth.cos(angle);
        model.head.z = -4 * sin;
        if (angle > 0) {
            model.body.xRot += angle;
            model.head.y += 2 * sin;
            model.rightArm.z += 2 * sin;
            model.leftArm.z += 2 * sin;
            model.rightLeg.z += 12 * sin;
            model.leftLeg.z += 12 * sin;
            model.rightLeg.y -= 12 * (1 - cos);
            model.leftLeg.y -= 12 * (1 - cos);
            for (ModelPart part : model.getBreastParts()) {
                float y = part.y;
                float z = part.z;
                part.y = y * cos - z * sin;
                part.z = y * sin + z * cos;
                part.xRot += angle;
            }
        }

        HumanoidArm caneArm = free ? caneArm(villager) : null;
        if (caneArm != null && (caneArm != villager.getMainArm() || attackTime <= 0)) {
            ModelPart arm = caneArm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
            arm.xRot = -0.15f;
            arm.yRot = 0;
            arm.zRot = 0;
        }
    }

    public static float shrink(VillagerEntityMCA villager) {
        return 1 - AgingConfig.get().shrinkMax * stoopAmount(villager);
    }
}
