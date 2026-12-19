package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.spiderqueen.registry.SpiderQueenRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side setup for the Spider Queen's fight. */
public class SpiderQueenClient {
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(SpiderQueenRegistry.SPIDER_QUEEN.get(), SpiderQueenRenderer::new);
            event.registerEntityRenderer(SpiderQueenRegistry.SPIDERLING.get(),
                    context -> new SpiderlingRenderer(context, "cave_spiderling", 0.5F));
            event.registerEntityRenderer(SpiderQueenRegistry.ARMORED_SPIDERLING.get(),
                    context -> new SpiderlingRenderer(context, "armored_spiderling", 1.5F));
            event.registerEntityRenderer(SpiderQueenRegistry.WEB_SHOT.get(), WebShotRenderer::new);
            event.registerEntityRenderer(SpiderQueenRegistry.WEB_WRAP.get(), WebWrapRenderer::new);
        });
    }
}
