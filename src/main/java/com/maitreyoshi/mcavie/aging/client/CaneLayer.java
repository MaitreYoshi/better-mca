package com.maitreyoshi.mcavie.aging.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class CaneLayer<T extends LivingEntity> extends RenderLayer<T, PlayerModel<T>> {
    private static ItemStack cane;

    private final ItemInHandRenderer itemRenderer;

    public CaneLayer(RenderLayerParent<T, PlayerModel<T>> context, ItemInHandRenderer itemRenderer) {
        super(context);
        this.itemRenderer = itemRenderer;
    }

    @Override
    public void render(PoseStack matrices, MultiBufferSource provider, int light, T entity, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        HumanoidArm arm = null;
        if (entity instanceof VillagerEntityMCA villager) {
            arm = AgingClient.caneArm(villager);
        } else if (entity instanceof Player player) {
            VillagerEntityMCA look = AgingClient.look(player);
            arm = look == null ? null : AgingClient.playerCaneArm(player, look);
        }
        if (arm == null) {
            return;
        }
        if (cane == null) {
            cane = new ItemStack(Items.STICK);
        }
        matrices.pushPose();
        getParentModel().translateToHand(arm, matrices);
        matrices.translate((arm == HumanoidArm.LEFT ? 1 : -1) / 16f, 15 / 16f, -1 / 32f);
        matrices.mulPose(Axis.ZP.rotationDegrees(45));
        matrices.scale(0.9f, 0.9f, 0.9f);
        itemRenderer.renderItem(entity, cane, ItemDisplayContext.NONE, arm == HumanoidArm.LEFT, matrices, provider, light);
        matrices.popPose();
    }
}
