package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class RebirthKeepInventoryMixin {
    @Inject(method = "dropEquipment", at = @At("HEAD"), cancellable = true)
    private void mcavie$keepForRebirth(CallbackInfo ci) {
        if (((Player) (Object) this).entityTags().contains(Rebirth.TAG)) {
            ci.cancel();
        }
    }
}
