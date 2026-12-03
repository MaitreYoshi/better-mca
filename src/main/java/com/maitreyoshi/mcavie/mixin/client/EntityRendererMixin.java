package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.client.HappinessDisplay;
import com.mojang.blaze3d.vertex.PoseStack;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Unique
    private static final float BAR_SCALE = 0.6f;

    @Unique
    private static float mcavie$barX = Float.NaN;

    @Shadow
    @Final
    protected EntityRenderDispatcher entityRenderDispatcher;

    @Shadow
    public abstract Font getFont();

    @Inject(method = "renderNameTag", at = @At("TAIL"))
    private void mcavie$drawHappinessBar(Entity entity, Component text, PoseStack poseStack, MultiBufferSource buffer, int light, float partialTick, CallbackInfo ci) {
        if (!(entity instanceof VillagerEntityMCA) || entityRenderDispatcher.distanceToSqr(entity) > 4096) {
            return;
        }
        HappinessDisplay.Entry entry = HappinessDisplay.get(entity.getId());
        if (entry == null) {
            return;
        }
        Vec3 attachment = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getViewYRot(partialTick));
        if (attachment == null) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(attachment.x, attachment.y + 0.5, attachment.z);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        poseStack.scale(0.025F, -0.025F, 0.025F);
        poseStack.translate(0.0F, 10.0F, 0.0F);
        poseStack.scale(BAR_SCALE, BAR_SCALE, 1.0F);

        Component bar = HappinessDisplay.bar(entry.happiness());
        Font font = getFont();
        if (Float.isNaN(mcavie$barX)) {
            mcavie$barX = -font.width(bar) / 2f;
        }
        float x = mcavie$barX;
        mcavie$draw(font, bar, x, poseStack, buffer, light);
        boolean close = entityRenderDispatcher.distanceToSqr(entity) <= 36;
        if (close || entry.sick()) {
            net.minecraft.network.chat.MutableComponent extra = Component.empty();
            if (close) {
                extra.append(Component.literal(" " + entry.happiness() + "%").withStyle(s -> s.withColor(HappinessDisplay.color(entry.happiness()))));
            }
            if (entry.sick()) {
                extra.append(Component.literal(" ✚").withStyle(net.minecraft.ChatFormatting.RED));
            }
            mcavie$draw(font, extra, -x, poseStack, buffer, light);
        }
        poseStack.popPose();
    }

    // en 1.21 le fond passe devant les lettres : le texte est redessiné juste devant lui
    @Unique
    private static void mcavie$draw(Font font, Component text, float x, PoseStack poseStack, MultiBufferSource buffer, int light) {
        font.drawInBatch(text, x, 0, 0xFFFFFFFF, false, poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0x40000000, light);
        poseStack.pushPose();
        poseStack.translate(0, 0, 0.3f);
        font.drawInBatch(text, x, 0, 0xFFFFFFFF, false, poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, light);
        poseStack.popPose();
    }
}
