package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import com.example.marblefadegolem.shared.client.CompassNeedles;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side setup for Rodovia's fight. */
public class RodoviaClient {
    public static void register(IEventBus modEventBus) {
        CompassNeedles.register(modEventBus, () -> RodoviaRegistry.FEATHER_COMPASS.get());
        NeoForge.EVENT_BUS.addListener(SoarDarkness::fog);
        NeoForge.EVENT_BUS.addListener(SoarDarkness::colour);
        modEventBus.addListener((RegisterParticleProvidersEvent event) -> {
            event.registerSpriteSet(RodoviaRegistry.BLOOD_SPLASH.get(), BloodParticles::splash);
            event.registerSpriteSet(RodoviaRegistry.BLOOD_RING.get(), BloodParticles::ring);
            event.registerSpriteSet(RodoviaRegistry.BLOOD_DROP.get(), BloodParticles::drop);
        });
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
