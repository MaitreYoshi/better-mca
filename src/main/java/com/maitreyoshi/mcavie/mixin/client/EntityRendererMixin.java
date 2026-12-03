package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.client.HappinessDisplay;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void mcavie$happinessBar(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
        if (!(entity instanceof VillagerEntityMCA) || state.nameTag == null || state.distanceToCameraSq > 4096) {
            return;
        }
        HappinessDisplay.Entry entry = HappinessDisplay.get(entity.getId());
        if (entry != null) {
            net.minecraft.network.chat.MutableComponent bar = net.minecraft.network.chat.Component.empty().append(HappinessDisplay.bar(entry.happiness()));
            if (state.distanceToCameraSq <= 36) {
                bar.append(net.minecraft.network.chat.Component.literal(" " + entry.happiness() + "%").withStyle(s -> s.withColor(HappinessDisplay.color(entry.happiness()))));
            }
            if (entry.sick()) {
                bar.append(net.minecraft.network.chat.Component.literal(" \u271A").withStyle(net.minecraft.ChatFormatting.RED));
            }
            state.scoreText = bar;
        }
    }
}
