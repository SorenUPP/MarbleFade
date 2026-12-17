package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.shared.client.BarParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Rodovia's bar is a pair of wings that holds perfectly still, its feathers going dark as her health falls. Fallen,
 * the wings turn red and drip. */
public class RodoviaBar {
    /** Drawn at half the size of their textures. Must match tools/rodovia/make_seraph_bar.py. */
    private static final ResourceLocation SERAPH_FRAME = BarParts.Theme.texture("rodovia", "seraph_frame");
    private static final ResourceLocation SERAPH_FILL = BarParts.Theme.texture("rodovia", "seraph_fill");
    private static final ResourceLocation BLOOD_FRAME = BarParts.Theme.texture("rodovia", "seraph_blood_frame");
    private static final ResourceLocation BLOOD_FILL = BarParts.Theme.texture("rodovia", "seraph_blood_fill");
    private static final int WINGS_WIDTH = 220;
    private static final int WINGS_HEIGHT = 38;
    /** Where the lit feathers begin and how far they reach, across the picture. */
    private static final int FEATHERS_X = 20;
    private static final int FEATHERS_WIDTH = 180;

    /** Nothing on it moves. */
    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event, boolean blood) {
        LerpingBossEvent boss = event.getBossEvent();
        event.setCanceled(true);
        event.setIncrement(WINGS_HEIGHT + 12);

        GuiGraphics graphics = event.getGuiGraphics();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        int x = graphics.guiWidth() / 2 - WINGS_WIDTH / 2;
        int y = event.getY() + 1;
        graphics.blit(blood ? BLOOD_FRAME : SERAPH_FRAME, x, y, 0.0F, 0.0F, WINGS_WIDTH, WINGS_HEIGHT, WINGS_WIDTH, WINGS_HEIGHT);
        // At full health the whole picture is lit, to the last feather tip
        int lit = health >= 1.0F ? WINGS_WIDTH : health <= 0.0F ? 0
                : FEATHERS_X + Mth.ceil(health * FEATHERS_WIDTH);
        if (lit > 0) {
            graphics.blit(blood ? BLOOD_FILL : SERAPH_FILL, x, y, 0.0F, 0.0F, lit, WINGS_HEIGHT, WINGS_WIDTH, WINGS_HEIGHT);
        }
        drawGlowingName(graphics, boss.getName().getString(), graphics.guiWidth() / 2, y - 10, blood);
    }

    /** Pale gold letters in a soft yellow glow, two pixels deep. Fallen, red letters that drip. */
    private static void drawGlowingName(GuiGraphics graphics, String name, int centre, int y, boolean blood) {
        Font font = Minecraft.getInstance().font;
        int x = centre - font.width(name) / 2;
        for (int reach = 2; reach >= 1; reach--) {
            int colour = (reach == 2 ? 0x28 : 0x60) << 24 | (blood ? 0x8A0008 : 0xFFD21E);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx != 0 || dy != 0) {
                        graphics.drawString(font, name, x + dx * reach, y + dy * reach, colour, false);
                    }
                }
            }
        }
        graphics.drawString(font, name, x, y, blood ? 0xFFE8303A : 0xFFFFF6B0, false);
        if (blood) {
            // Runs hanging from under a few of the letters
            int width = Math.max(1, font.width(name));
            for (int i = 0; i < 5; i++) {
                int at = x + (i * 23 + 4) % width;
                graphics.fill(at, y + 8, at + 1, y + 10 + i * 3 % 4, 0xFFA0101A);
            }
        }
    }
}
