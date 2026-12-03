package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Mode génération : l'inventaire ne tombe pas, il suivra le joueur dans son nouveau corps.
@Mixin(PlayerEntity.class)
public abstract class RebirthKeepInventoryMixin {
    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void mcavie$keepForRebirth(CallbackInfo ci) {
        if (((PlayerEntity) (Object) this).getCommandTags().contains(Rebirth.TAG)) {
            ci.cancel();
        }
    }
}
