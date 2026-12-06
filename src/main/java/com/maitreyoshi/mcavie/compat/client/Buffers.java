package com.maitreyoshi.mcavie.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.function.BiConsumer;

public final class Buffers {
    private final SubmitNodeCollector collector;
    private final PoseStack matrices;

    public Buffers(SubmitNodeCollector collector, PoseStack matrices) {
        this.collector = collector;
        this.matrices = matrices;
    }

    public SubmitNodeCollector collector() {
        return collector;
    }

    public PoseStack matrices() {
        return matrices;
    }

    public void draw(RenderType type, BiConsumer<VertexConsumer, Matrix4f> drawer) {
        collector.submitCustomGeometry(matrices, type, (pose, buffer) -> drawer.accept(buffer, pose.pose()));
    }

    public void text(FormattedCharSequence line, float x, float y, int color, boolean shadow, Font.DisplayMode mode, int background, int light) {
        collector.submitText(matrices, x, y, line, shadow, mode, light, opaque(color), background, 0);
    }

    public void outlined(FormattedCharSequence line, float x, float y, int color, int outline, int light) {
        collector.submitText(matrices, x, y, line, false, Font.DisplayMode.NORMAL, light, opaque(color), 0, opaque(outline));
    }

    public static int opaque(int color) {
        return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
    }

    public static int light(net.minecraft.world.level.BlockAndLightGetter world, net.minecraft.core.BlockPos pos) {
        return net.minecraft.util.LightCoordsUtil.pack(world.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos),
                world.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos));
    }
}
