package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.example.marblefadegolem.shared.client.CompassNeedles;
import com.example.marblefadegolem.shared.client.RelicDropRenderer;
import net.minecraft.client.particle.FlameParticle;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side setup for the twins' fight. */
public class GlacierClient {
    public static void register(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(BarrageDarkness::fog);
        NeoForge.EVENT_BUS.addListener(BarrageDarkness::colour);
        modEventBus.addListener(CrownFlame::register);
        AirStrikeClient.register(modEventBus);
        CompassNeedles.register(modEventBus, () -> GlacierRegistry.COMPASS_OF_KINGS.get());
        RelicDropRenderer.register(modEventBus);
        modEventBus.addListener((RegisterParticleProvidersEvent event) -> {
            event.registerSpriteSet(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), FlameParticle.Provider::new);
            event.registerSpriteSet(GlacierRegistry.CINDER_BLAST.get(), CinderBlastParticle.Provider::new);
        });
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(GlacierRegistry.GLACIER.get(), GolemBossRenderer::glacier);
            event.registerEntityRenderer(GlacierRegistry.EMBER.get(), GolemBossRenderer::ember);
            event.registerEntityRenderer(GlacierRegistry.CINDER_BOLT.get(), CinderBoltRenderer::new);
        });
    }
}
