package com.maitreyoshi.mcavie.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.maitreyoshi.mcavie.aging.client.AgingClient;
import net.conczin.mca.client.render.VillagerVisuals;
import net.conczin.mca.client.render.layer.HairLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HairLayer.class, remap = false)
public abstract class HairLayerMixin {
    @WrapOperation(method = "renderFinal", at = @At(value = "INVOKE",
            target = "Lnet/conczin/mca/client/resources/VillagerAppearance;hairColor(Lnet/conczin/mca/client/render/VillagerVisuals;F)I"))
    private int mcavie$greyHair(VillagerVisuals visuals, float tickDelta, Operation<Integer> original, @Local(argsOnly = true) AvatarRenderState state) {
        int c = original.call(visuals, tickDelta);
        if (visuals.rainbowHair() || visuals.hairDye() != 0xFF000000) {
            return c;
        }
        VillagerEntityMCA villager = AgingClient.villager(state);
        float amount = villager == null ? 0 : AgingClient.greyAmount(villager);
        if (amount <= 0) {
            return c;
        }
        float[] grey = AgingClient.greyHair(new float[]{(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f}, amount);
        return c & 0xFF000000 | Math.round(grey[0] * 255) << 16 | Math.round(grey[1] * 255) << 8 | Math.round(grey[2] * 255);
    }
}
