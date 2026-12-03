package com.maitreyoshi.mcavie.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.function.BiConsumer;

public final class Buffers {
    private final MultiBufferSource source;
    private final PoseStack matrices;

    public Buffers(MultiBufferSource source, PoseStack matrices) {
        this.source = source;
        this.matrices = matrices;
    }

    public MultiBufferSource source() {
        return source;
    }

    public PoseStack matrices() {
        return matrices;
    }

    public void draw(RenderType type, BiConsumer<VertexConsumer, Matrix4f> drawer) {
        drawer.accept(source.getBuffer(type), matrices.last().pose());
    }

    public void text(FormattedCharSequence line, float x, float y, int color, boolean shadow, Font.DisplayMode mode, int background, int light) {
        Minecraft.getInstance().font.drawInBatch(line, x, y, opaque(color), shadow, matrices.last().pose(), source, mode, background, light);
    }

    public void outlined(FormattedCharSequence line, float x, float y, int color, int outline, int light) {
        Minecraft.getInstance().font.drawInBatch8xOutline(line, x, y, opaque(color), opaque(outline), matrices.last().pose(), source, light);
    }

    public static int opaque(int color) {
        return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
    }

    public static int light(net.minecraft.world.level.BlockAndTintGetter world, net.minecraft.core.BlockPos pos) {
        return LevelRenderer.getLightColor(world, pos);
    }
}
