package com.maitreyoshi.mcavie.neoforge;

import com.maitreyoshi.mcavie.client.MCAVieClient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

final class MCAVieNeoForgeClient {
    private MCAVieNeoForgeClient() {
    }

    static void init(IEventBus modBus) {
        java.util.List<Runnable> late = new java.util.ArrayList<>();
        MCAVieClient.AFTER_REGISTRIES = late::add;
        modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> late.forEach(Runnable::run)));
        MCAVieClient.init();
    }
}