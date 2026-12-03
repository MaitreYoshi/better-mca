package com.maitreyoshi.mcavie.client;

import net.minecraft.entity.Entity;

public interface InteractScreenHolder {
    Entity mcavie$getVillagerEntity();

    default int mcavie$iconOffset() {
        return 0;
    }
}
