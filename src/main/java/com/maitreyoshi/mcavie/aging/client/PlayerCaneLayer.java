package com.maitreyoshi.mcavie.aging.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Canne des joueurs âgés (apparence MCA), comme celle des villageois. */
public class PlayerCaneLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final ItemStackRenderState item = new ItemStackRenderState();
    private ItemStack cane;

    public PlayerCaneLayer(RenderLayerParent<AvatarRenderState, PlayerModel> context) {
        super(context);
    }

    @Override
    public void submit(PoseStack matrices, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        Player player = AgingClient.player(state);
        VillagerEntityMCA look = AgingClient.look(player);
        HumanoidArm arm = look == null ? null : AgingClient.playerCaneArm(player, look);
        if (state.isInvisible || arm == null) {
            return;
        }
        Minecraft.getInstance().getItemModelResolver().updateForLiving(item, cane(), ItemDisplayContext.NONE, player);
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
