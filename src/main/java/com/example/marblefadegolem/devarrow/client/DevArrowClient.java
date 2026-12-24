package com.example.marblefadegolem.devarrow.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.devarrow.DevArrow;
import com.example.marblefadegolem.devarrow.DevArrowRegistry;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws the dev arrow in flight and stuck in the ground. */
public class DevArrowClient {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/dev_arrow.png");

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(DevArrowRegistry.DEV_ARROW_ENTITY.get(), Renderer::new));
    }

    private static class Renderer extends ArrowRenderer<DevArrow> {
        Renderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(DevArrow arrow) {
            return TEXTURE;
        }
    }
}
