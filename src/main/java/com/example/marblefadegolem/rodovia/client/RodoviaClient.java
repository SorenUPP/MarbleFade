package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side setup for Rodovia's fight. */
public class RodoviaClient {
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(RodoviaRegistry.SERAPH.get(), SeraphRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_HALO.get(), SeraphHaloRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_SPEAR.get(), SeraphSpearRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_SIGIL.get(), SeraphSigilRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_CAGE.get(), SeraphCageRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_BEAM.get(), SeraphBeamRenderer::new);
            event.registerEntityRenderer(RodoviaRegistry.SERAPH_BLOOD.get(), SeraphBloodRenderer::new);
        });
    }
}
