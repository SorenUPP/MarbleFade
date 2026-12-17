package com.example.marblefadegolem.harrow.client;

import com.example.marblefadegolem.harrow.registry.HarrowRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side setup for Harrow's fight. */
public class HarrowClient {
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(HarrowRegistry.CHAINED_GOLEM.get(), ChainedGolemRenderer::new);
        });
    }
}
