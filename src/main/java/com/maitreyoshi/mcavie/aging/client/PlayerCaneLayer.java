package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import net.conczin.mca.client.model.CommonVillagerModel;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.ModelWithArms;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

/** Canne des joueurs âgés (apparence MCA), comme celle des villageois. */
public class PlayerCaneLayer extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final ItemStack CANE = new ItemStack(Items.STICK);

    private final HeldItemRenderer itemRenderer;

    public PlayerCaneLayer(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context, HeldItemRenderer itemRenderer) {
        super(context);
        this.itemRenderer = itemRenderer;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider provider, int light, AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (!(CommonVillagerModel.getVillager(player) instanceof VillagerEntityMCA look) || !((Object) getContextModel() instanceof ModelWithArms arms)) {
            return;
        }
        AgingConfig config = AgingConfig.get();
        if (!config.cane || Aging.years(look) < config.caneAge || player.isInvisible() || player.isSleeping()
                || player.hasVehicle() || player.isSwimming() || player.isFallFlying()) {
            return;
        }
        Arm main = player.getMainArm();
        Arm arm = player.getMainHandStack().isEmpty() ? main : player.getOffHandStack().isEmpty() ? main.getOpposite() : null;
        if (arm == null) {
            return;
        }
        matrices.push();
        arms.setArmAngle(arm, matrices);
        matrices.translate((arm == Arm.LEFT ? 1 : -1) / 16f, 15 / 16f, -1 / 32f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
        matrices.scale(0.9f, 0.9f, 0.9f);
        itemRenderer.renderItem(player, CANE, ModelTransformationMode.NONE, arm == Arm.LEFT, matrices, provider, light);
        matrices.pop();
    }
}
