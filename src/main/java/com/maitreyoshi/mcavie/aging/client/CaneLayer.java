package com.maitreyoshi.mcavie.aging.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class CaneLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final ItemStackRenderState item = new ItemStackRenderState();
    private ItemStack cane;

    public CaneLayer(RenderLayerParent<AvatarRenderState, PlayerModel> context) {
        super(context);
    }

    @Override
    public void submit(PoseStack matrices, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible) {
            return;
        }
        Entity entity = AgingClient.entity(state);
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
        Minecraft.getInstance().getItemModelResolver().updateForLiving(item, cane(), ItemDisplayContext.NONE, (LivingEntity) entity);
        matrices.pushPose();
        getParentModel().translateToHand(state, arm, matrices);
        matrices.translate((arm == HumanoidArm.LEFT ? 1 : -1) / 16f, 15 / 16f, -1 / 32f);
        matrices.mulPose(Axis.ZP.rotationDegrees(45));
        matrices.scale(0.9f, 0.9f, 0.9f);
        item.submit(matrices, collector, light, LivingEntityRenderer.getOverlayCoords(state, 0.0F), state.outlineColor);
        matrices.popPose();
    }

    private ItemStack cane() {
        if (cane == null) {
            cane = new ItemStack(Items.STICK);
        }
        return cane;
    }
}
