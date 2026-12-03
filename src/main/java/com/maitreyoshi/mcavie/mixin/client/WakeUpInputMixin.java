package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.life.client.RebirthClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Pendant le réveil, le joueur ne bouge pas encore.
@Mixin(KeyboardInput.class)
public abstract class WakeUpInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void mcavie$frozen(CallbackInfo ci) {
        if (RebirthClient.active()) {
            keyPresses = new Input(false, false, false, false, false, false, false);
            moveVector = Vec2.ZERO;
        }
    }
}
