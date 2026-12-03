package com.maitreyoshi.mcavie.compat.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

public final class GuiEntity {
    private static int nextFakeId = -2_000_000;

    private GuiEntity() {
    }

    public static int fakeId() {
        return nextFakeId--;
    }

    /**
     * Tête de face (rotation du corps/tête figée à 180), rendu identique à InventoryScreen.drawEntity de 1.20.1 :
     * échelle appliquée à la matrice de position seulement, pieds en (centerX, feetY). Le rognage est à la charge de l'appelant.
     */
    public static void head(GuiGraphics context, LivingEntity entity, int centerX, int feetY, int scale) {
        float yBodyRot = entity.yBodyRot;
        float yRot = entity.getYRot();
        float xRot = entity.getXRot();
        float yHeadRot = entity.yHeadRot;
        float yHeadRotO = entity.yHeadRotO;
        entity.yBodyRot = 180;
        entity.setYRot(180);
        entity.setXRot(0);
        entity.yHeadRot = 180;
        entity.yHeadRotO = 180;
        try {
            drawEntity(context, centerX, feetY, scale, new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), entity);
        } finally {
            entity.yBodyRot = yBodyRot;
            entity.setYRot(yRot);
            entity.setXRot(xRot);
            entity.yHeadRot = yHeadRot;
            entity.yHeadRotO = yHeadRotO;
        }
    }

    /** Comme InventoryScreen.renderEntityInInventory (1.21.1) : l'échelle (s, s, -s) retourne aussi les normales, sinon les visages sont dans l'ombre. */
    private static void drawEntity(GuiGraphics context, int x, int y, int size, Quaternionf rotation, Quaternionf cameraRotation, LivingEntity entity) {
        PoseStack pose = context.pose();
        pose.pushPose();
        pose.translate((double) x, (double) y, 50.0);
        pose.scale((float) size, (float) size, (float) -size);
        pose.mulPose(rotation);
        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        if (cameraRotation != null) {
            dispatcher.overrideCameraOrientation(cameraRotation.conjugate(new Quaternionf()).rotateY((float) Math.PI));
        }
        dispatcher.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, pose, context.bufferSource(), 15728880));
        context.flush();
        dispatcher.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }
}
