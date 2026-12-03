package com.maitreyoshi.mcavie.mixin.client;

import net.conczin.mca.DestinyManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = DestinyManager.class, remap = false)
public interface DestinyManagerAccessor {
    @Accessor("openDestiny")
    boolean mcavie$openDestiny();
}
