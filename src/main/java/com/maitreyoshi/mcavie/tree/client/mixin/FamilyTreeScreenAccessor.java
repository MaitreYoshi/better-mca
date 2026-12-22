package com.maitreyoshi.mcavie.tree.client.mixin;

import com.maitreyoshi.mcavie.tree.client.FamilyTreeFocus;
import net.conczin.mca.client.gui.FamilyTreeScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = FamilyTreeScreen.class, remap = false)
public abstract class FamilyTreeScreenAccessor implements FamilyTreeFocus {
    @Unique
    private UUID mcavie$focus;

    @Inject(method = "<init>(Ljava/util/UUID;)V", at = @At("TAIL"))
    private void mcavie$keepFocus(UUID entityId, CallbackInfo ci) {
        mcavie$focus = entityId;
    }

    @Override
    public UUID mcavie$getFocusedEntityId() {
        return mcavie$focus;
    }
}
