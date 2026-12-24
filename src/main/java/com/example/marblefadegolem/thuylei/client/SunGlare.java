package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The glare of the wyrm's last fire over the whole view: reddening toward white as the fire grows as bright as the sun,
 * blinding white as it goes off, and fading as the smoke clears.
 */
final class SunGlare {
    /** How near the wyrm has to be for its fire to fill the view. */
    private static final double REACH = 500.0;
    /** How long the white of the blast takes to fade. */
    private static final float FADE = 45.0F;

    private SunGlare() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerBelow(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "sun_glare"), SunGlare::render));
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float glare = 0.0F;
        float white = 0.0F;
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof ThuyLeiWyrm wyrm) || wyrm.distanceToSqr(minecraft.player) > REACH * REACH) {
                continue;
            }
            float charge = wyrm.charge(partialTick);
            float since = wyrm.ruin(partialTick) - ThuyLeiWyrm.HEAD_BURST;
            if (charge >= 0.0F) {
                // Slow at first, then swelling toward blinding
                glare = Math.max(glare, 0.55F * charge * charge * charge);
                white = Math.max(white, charge * charge);
            } else if (since >= 0.0F && since < FADE) {
                float fade = 1.0F - since / FADE;
                glare = Math.max(glare, fade * fade);
                white = 1.0F;
            }
        }
        if (glare <= 0.003F) {
            return;
        }
        // From the crimson of its lightning to a white just touched with red as it brightens
        int red = 255;
        int green = (int) Mth.lerp(white, 40.0F, 235.0F);
        int blue = (int) Mth.lerp(white, 50.0F, 235.0F);
        int alpha = (int) (Mth.clamp(glare, 0.0F, 1.0F) * 255.0F);
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | red << 16 | green << 8 | blue);
    }
}
