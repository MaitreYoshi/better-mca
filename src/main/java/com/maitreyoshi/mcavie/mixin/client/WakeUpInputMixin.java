package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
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
            input.movementForward = 0;
            input.movementSideways = 0;
            input.pressingForward = false;
            input.pressingBack = false;
            input.pressingLeft = false;
            input.pressingRight = false;
            input.jumping = false;
            input.sneaking = false;
        }
    }
}
