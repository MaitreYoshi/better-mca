package com.maitreyoshi.mcavie.aging.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Canne des joueurs âgés (apparence MCA), comme celle des villageois. */
public class PlayerCaneLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static ItemStack cane;
    private final ItemInHandRenderer itemRenderer;

    public PlayerCaneLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> context, ItemInHandRenderer itemRenderer) {
        super(context);
        this.itemRenderer = itemRenderer;
    }

    @Override
    public void render(PoseStack matrices, MultiBufferSource provider, int light, AbstractClientPlayer player, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        VillagerEntityMCA look = AgingClient.look(player);
        HumanoidArm arm = look == null || player.isInvisible() ? null : AgingClient.playerCaneArm(player, look);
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
        itemRenderer.renderItem(player, cane, ItemDisplayContext.NONE, arm == HumanoidArm.LEFT, matrices, provider, light);
        matrices.popPose();
    }
}
