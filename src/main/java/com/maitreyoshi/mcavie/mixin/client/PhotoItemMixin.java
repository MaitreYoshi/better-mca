package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.phone.PhotoItem;
import com.maitreyoshi.mcavie.phone.client.PhotoItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// L'objet photo (modèle builtin/entity) montre l'image prise.
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class PhotoItemMixin {
    @Inject(method = "renderByItem", at = @At("HEAD"), cancellable = true)
    private void mcavie$photo(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource consumers, int light, int overlay, CallbackInfo ci) {
        if (stack.getItem() instanceof PhotoItem) {
            PhotoItemRenderer.render(stack, matrices, consumers, light, overlay);
            ci.cancel();
        }
    }
}
