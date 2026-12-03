package com.maitreyoshi.mcavie.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

public abstract class SimpleBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    @Override
    public void render(T entity, float partialTicks, PoseStack matrices, MultiBufferSource source, int light, int overlay) {
        render(entity, partialTicks, matrices, new Buffers(source, matrices), light, overlay);
    }

    protected abstract void render(T entity, float tickDelta, PoseStack matrices, Buffers consumers, int light, int overlay);
}
