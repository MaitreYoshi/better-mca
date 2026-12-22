package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.aging.client.AgingClient;
import net.conczin.mca.client.resources.VillagerAppearance;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VillagerAppearance.class, remap = false)
public abstract class HairLayerMixin {
    @Inject(method = "staticHairColor", at = @At("RETURN"), cancellable = true)
    private static void mcavie$greyHair(VillagerLike<?> appearance, CallbackInfoReturnable<Integer> cir) {
        if (!(appearance instanceof VillagerEntityMCA villager) || villager.getHairDye() != 0xFF000000) {
            return;
        }
        float amount = AgingClient.greyAmount(villager);
        if (amount <= 0) {
            return;
        }
        int c = cir.getReturnValue();
        float[] grey = AgingClient.greyHair(new float[]{(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f}, amount);
        cir.setReturnValue(c & 0xFF000000 | Math.round(grey[0] * 255) << 16 | Math.round(grey[1] * 255) << 8 | Math.round(grey[2] * 255));
    }
}
