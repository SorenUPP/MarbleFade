package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side setup for Thuy Lei's fight. */
public class ThuyLeiClient {
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI.get(), ThuyLeiRenderer::new));
    }
}
