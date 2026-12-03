package com.maitreyoshi.mcavie.client;

import net.minecraft.world.entity.Entity;

public interface InteractScreenHolder {
    Entity mcavie$getVillagerEntity();

    default int mcavie$iconOffset() {
        return 0;
    }
}
