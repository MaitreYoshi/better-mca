package com.maitreyoshi.mcavie.forge;

import com.maitreyoshi.mcavie.client.MCAVieClient;
import com.maitreyoshi.mcavie.life.TombstoneBlocks;
import com.maitreyoshi.mcavie.life.client.GhostRenderer;
import com.maitreyoshi.mcavie.life.client.RebirthClient;
import com.maitreyoshi.mcavie.phone.PhoneServer;
import com.maitreyoshi.mcavie.phone.client.CameraMode;
import com.maitreyoshi.mcavie.phone.client.PhotoFrameRenderer;
import com.maitreyoshi.mcavie.work.block.WorkBlocks;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

final class MCAVieForgeClient {
    private MCAVieForgeClient() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(MCAVieClient::init));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(PhoneServer.PHOTO_FRAME, PhotoFrameRenderer::new);
            event.registerEntityRenderer(TombstoneBlocks.GHOST, GhostRenderer::new);
            event.registerEntityRenderer(WorkBlocks.SEAT, EmptyEntityRenderer::new);
        });
        MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Pre event) -> {
            if (RebirthClient.active()) {
                RebirthClient.render(event.getGuiGraphics(), event.getPartialTick());
                event.setCanceled(true);
            } else if (CameraMode.active()) {
                CameraMode.render(event.getGuiGraphics(), event.getPartialTick());
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) ->
                RebirthClient.renderChapter(event.getGuiGraphics(), event.getPartialTick()));
    }
}
