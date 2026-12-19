package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.client.renderer.item.CompassItemPropertyFunction;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.LodestoneTracker;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client side setup for Rodovia's fight. */
public class RodoviaClient {
    public static void register(IEventBus modEventBus) {
        // The Feather Compass's needle turns to the tower it was last used to find, and spins until then
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> ItemProperties.register(
                RodoviaRegistry.FEATHER_COMPASS.get(), ResourceLocation.withDefaultNamespace("angle"),
                new CompassItemPropertyFunction((level, stack, entity) -> {
                    LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
                    return tracker == null ? null : tracker.target().orElse(null);
                }))));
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
