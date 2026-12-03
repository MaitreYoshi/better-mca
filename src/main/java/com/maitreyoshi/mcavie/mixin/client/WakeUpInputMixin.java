package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Pendant le réveil, le joueur ne bouge pas encore.
@Mixin(KeyboardInput.class)
public abstract class WakeUpInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void mcavie$frozen(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (RebirthClient.active()) {
            Input input = (Input) (Object) this;
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }
}
