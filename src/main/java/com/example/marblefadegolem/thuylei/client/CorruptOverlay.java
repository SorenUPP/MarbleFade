package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** The screen of whoever stands on the corrupted ground: a dark crimson frost that pulses and jitters like a glitch. */
final class CorruptOverlay {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");

    private CorruptOverlay() {
    }

    static void draw(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        var effect = player.getEffect(ThuyLeiRegistry.CORRUPTED);
        if (effect == null) {
            return;
        }
        float time = player.tickCount + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float fade = Math.min(1.0F, effect.getDuration() / 10.0F);
        float pulse = 0.55F + 0.25F * Mth.sin(time * 0.3F);
        // Every so often the picture slips sideways for a frame or two
        int slip = ((int) time * 2654435761L & 31) < 3 ? (int) (Mth.sin(time * 7.0F) * 6.0F) : 0;
        var graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        graphics.setColor(0.55F, 0.02F, 0.08F, pulse * fade);
        graphics.blit(TEXTURE, slip, 0, -90, 0.0F, 0.0F, width, height, width, height);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
