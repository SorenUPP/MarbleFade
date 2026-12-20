package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.PhaseShift;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** The frozen-screen frost of the game, tinted crimson, drawn over the screen of whoever Thuy Lei has bound. */
final class BoundOverlay {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");

    private BoundOverlay() {
    }

    static void draw(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        MobEffectInstance bind = player.getEffect(MobEffects.JUMP);
        if (bind == null || bind.getAmplifier() != PhaseShift.BIND_JUMP) {
            return;
        }
        // Holds fully, then fades as it lets go
        float fade = Math.min(1.0F, bind.getDuration() / 8.0F);
        var graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        graphics.setColor(1.0F, 0.12F, 0.14F, fade);
        graphics.blit(TEXTURE, 0, 0, -90, 0.0F, 0.0F, width, height, width, height);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
