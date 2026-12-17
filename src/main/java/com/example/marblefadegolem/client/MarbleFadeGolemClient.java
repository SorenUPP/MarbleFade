package com.example.marblefadegolem.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.registry.ModEntities;
import net.minecraft.client.particle.FlameParticle;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Only loaded on the client, so client-only classes (screens, keybinds) are safe here. */
@Mod(value = MarbleFadeGolem.MODID, dist = Dist.CLIENT)
public class MarbleFadeGolemClient {
    /**
     * Register client-side listeners here.
     */
    public MarbleFadeGolemClient(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(SlamShake::shake);
        NeoForge.EVENT_BUS.addListener(BarrageDarkness::fog);
        NeoForge.EVENT_BUS.addListener(BarrageDarkness::colour);
        NeoForge.EVENT_BUS.addListener(BossBars::render);
        NeoForge.EVENT_BUS.addListener(BossBars::startFrame);
        modEventBus.addListener(CrownFlame::register);
        modEventBus.addListener((RegisterParticleProvidersEvent event) -> {
            event.registerSpriteSet(ModEntities.CINDERBLIGHT_PARTICLE.get(), FlameParticle.Provider::new);
            event.registerSpriteSet(ModEntities.CINDER_BLAST.get(), CinderBlastParticle.Provider::new);
        });
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(ModEntities.GLACIER.get(), GolemBossRenderer::glacier);
            event.registerEntityRenderer(ModEntities.EMBER.get(), GolemBossRenderer::ember);
            event.registerEntityRenderer(ModEntities.CINDER_BOLT.get(), CinderBoltRenderer::new);
            event.registerEntityRenderer(ModEntities.CHAINED_GOLEM.get(), ChainedGolemRenderer::new);
        });
    }
}
