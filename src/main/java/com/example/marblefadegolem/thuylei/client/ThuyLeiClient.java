package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side setup for Thuy Lei's fight. */
public class ThuyLeiClient {
    public static void register(IEventBus modEventBus) {
        SunGlare.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(SkyCinema::tick);
        NeoForge.EVENT_BUS.addListener(SkyCinema::draw);
        NeoForge.EVENT_BUS.addListener(SkyCinema::distance);
        NeoForge.EVENT_BUS.addListener(BoundOverlay::draw);
        NeoForge.EVENT_BUS.addListener(CorruptOverlay::draw);
        TruePotentialClient.register(modEventBus);
        // Last, so that a player another mod decides not to draw is never left turned
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, VictimAnimation::before);
        NeoForge.EVENT_BUS.addListener(VictimAnimation::after);
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI.get(), ThuyLeiRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_ILLUSION.get(), ThuyLeiRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_DRAGON.get(), ThuyLeiDragonRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_SNARE.get(), ThuyLeiSnareRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_WYRM.get(), ThuyLeiWyrmRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_BOLT.get(), ThuyLeiBoltRenderer::new);
            event.registerEntityRenderer(ThuyLeiRegistry.THUY_LEI_BLIGHT.get(), ThuyLeiBlightRenderer::new);
        });
    }
}
