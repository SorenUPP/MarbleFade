package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.shared.client.BarParts;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Thuy Lei's bar is a slim iron one with a dark dragon coiled round it. */
public class ThuyLeiBar {
    /** Drawn at half the size of their textures. Must match tools/thuylei/make_thuy_lei_bar.py. */
    private static final ResourceLocation BACK = BarParts.Theme.texture("thuylei", "dragon_back");
    private static final ResourceLocation FILL = BarParts.Theme.texture("thuylei", "dragon_fill");
    private static final ResourceLocation FRONT = BarParts.Theme.texture("thuylei", "dragon_front");
    private static final int WIDTH = 214;
    private static final int HEIGHT = 30;
    private static final int BAR_X = 30;
    private static final int BAR_Y = 13;
    private static final int BAR_WIDTH = 164;
    private static final int BAR_HEIGHT = 5;

    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent boss = event.getBossEvent();
        event.setCanceled(true);
        event.setIncrement(HEIGHT + 11);

        GuiGraphics graphics = event.getGuiGraphics();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        float trail = BarParts.updateTrail(boss.getId(), health, Util.getMillis());
        int x = graphics.guiWidth() / 2 - WIDTH / 2;
        int y = event.getY() - 1;
        int barX = x + BAR_X;
        int barY = y + BAR_Y;
        graphics.blit(BACK, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        // What a hit has just taken off drains after it
        int filled = Mth.ceil(health * BAR_WIDTH);
        graphics.fill(barX + filled, barY, barX + Mth.ceil(trail * BAR_WIDTH), barY + BAR_HEIGHT, 0xFFC89A78);
        if (filled > 0) {
            graphics.blit(FILL, x, y, 0.0F, 0.0F, BAR_X + filled, HEIGHT, WIDTH, HEIGHT);
        }
        graphics.blit(FRONT, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        drawName(graphics, boss.getName().getString(), graphics.guiWidth() / 2, y - 6);
    }

    /** Pale bone letters edged in dark blood. */
    private static void drawName(GuiGraphics graphics, String name, int centre, int y) {
        Font font = Minecraft.getInstance().font;
        int x = centre - font.width(name) / 2;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    graphics.drawString(font, name, x + dx, y + dy, 0xFF2A0406, false);
                }
            }
        }
        graphics.drawString(font, name, x, y, 0xFFD8CBB4, false);
    }
}
