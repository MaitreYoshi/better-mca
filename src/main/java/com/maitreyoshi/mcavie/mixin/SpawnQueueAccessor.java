package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.server.SpawnQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(value = SpawnQueue.class, remap = false)
public interface SpawnQueueAccessor {
    @Accessor("ready")
    Map<?, ?> mcavie$ready();
}
