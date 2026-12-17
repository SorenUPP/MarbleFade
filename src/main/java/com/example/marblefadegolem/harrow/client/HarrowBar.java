package com.example.marblefadegolem.harrow.client;

import com.example.marblefadegolem.shared.client.BarParts;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Harrow's crystal bar, always centred, which cracks as its health falls and throws off shards when hit. */
public class HarrowBar {
    private static final BarParts.Theme CRYSTAL = BarParts.Theme.of("harrow", "crystal", 0xD8E8FF, 0xF4FAFF, 0xFFF2E8FF, 0, false);

    /** Harrow after his scream. */
    private static final BarParts.Theme CORRUPT = BarParts.Theme.of("harrow", "corrupt", 0xFF5060, 0xE8485C, 0xFFFF9098, 0, false);

    /** How long the bar shakes, and how long the shards fly, after a hit. */
    private static final int SHAKE_MILLIS = 180;
    private static final int SHARD_MILLIS = 550;

    /** Cracks open below these shares of health: where along the bar each one is. */
    private static final float[] CRACK_HEALTH = {0.85F, 0.7F, 0.55F, 0.4F, 0.25F, 0.12F};
    private static final int[] CRACK_AT = {78, 31, 55, 12, 96, 43};

    /** Harrow's bar takes the next free line, whatever the twins are doing. */
    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event, boolean corrupt) {
        LerpingBossEvent boss = event.getBossEvent();
        event.setCanceled(true);
        event.setIncrement(BarParts.ROW_HEIGHT);

        GuiGraphics graphics = event.getGuiGraphics();
        long now = Util.getMillis();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        float trail = BarParts.updateTrail(boss.getId(), health, now);
        boolean low = health <= BarParts.LOW_HEALTH;
        long sinceHit = now - BarParts.TRAILS.get(boss.getId()).hitTime;

        int shake = sinceHit < SHAKE_MILLIS ? Math.round(Mth.sin(sinceHit * 0.09F) * 2.0F) : 0;
        int barX = graphics.guiWidth() / 2 - BarParts.BAR_WIDTH / 2 + shake;
        int barY = event.getY() + 4;
        BarParts.drawBar(graphics, corrupt ? CORRUPT : CRYSTAL, boss.getName(), barX, barY, health, trail, low, now);
        drawCracks(graphics, barX, barY, health);
        drawGlints(graphics, barX, barY, now);
        if (sinceHit < SHARD_MILLIS) {
            drawShards(graphics, barX + Math.round(health * BarParts.BAR_WIDTH), barY, sinceHit / (float) SHARD_MILLIS, corrupt);
        }
        drawShimmeringName(graphics, boss.getName().getString(), barX - shake, barY, now, corrupt);
    }

    /**
     * Harrow's name: frozen letters over a deep shadow, holding their place while a gleam sweeps across them
     * every few seconds.
     */
    private static void drawShimmeringName(GuiGraphics graphics, String name, int barX, int barY, long now,
                                           boolean corrupt) {
        Font font = Minecraft.getInstance().font;
        int x = barX + BarParts.BAR_WIDTH / 2 - font.width(name) / 2;
        float gleam = now % 2600 / 2600.0F * (name.length() + 14) - 4;
        for (int i = 0; i < name.length(); i++) {
            String letter = String.valueOf(name.charAt(i));
            int y = barY - 12;
            float shine = Math.max(0.0F, 1.0F - Math.abs(i - gleam) / 3.0F);
            float tint = 0.5F + 0.5F * Mth.sin(i * 0.45F - now / 700.0F);
            int body = corrupt ? FastColor.ARGB32.lerp(tint, 0xFFE0203A, 0xFF8A1030)
                    : FastColor.ARGB32.lerp(tint, 0xFF8FE6FA, 0xFF6CB8F0);
            int colour = FastColor.ARGB32.lerp(shine, body, corrupt ? 0xFFFFC0C8 : 0xFFFFFFFF);
            graphics.drawString(font, letter, x + 1, y + 1, corrupt ? 0xE0100004 : 0xA0103A66, false);
            graphics.drawString(font, letter, x, y, colour, false);
            x += font.width(letter);
        }
    }

    /** Jagged splits across the crystal, one more each time the health passes a mark. */
    private static void drawCracks(GuiGraphics graphics, int barX, int barY, float health) {
        for (int i = 0; i < CRACK_HEALTH.length; i++) {
            if (health > CRACK_HEALTH[i]) {
                continue;
            }
            for (int y = 0; y < BarParts.BAR_HEIGHT; y++) {
                int x = barX + CRACK_AT[i] + ((y * 3 + i) % 4) - 1;
                graphics.fill(x, barY + y, x + 1, barY + y + 1, 0xE0101030);
                graphics.fill(x + 1, barY + y, x + 2, barY + y + 1, 0x90FFFFFF);
            }
        }
    }

    /** Little four pointed stars winking along the bar. */
    private static void drawGlints(GuiGraphics graphics, int barX, int barY, long now) {
        for (int i = 0; i < 4; i++) {
            long time = now + i * 430L;
            float life = time % 1300 / 1300.0F;
            int x = barX + (int) ((time / 1300 * 53 + i * 29) % BarParts.BAR_WIDTH);
            int y = barY + (i * 2) % BarParts.BAR_HEIGHT;
            int alpha = (int) (255 * Mth.sin(life * Mth.PI));
            if (alpha < 8) {
                continue;
            }
            int colour = alpha << 24 | 0xFFFFFF;
            graphics.fill(x, y, x + 1, y + 1, colour);
            if (alpha > 170) {
                graphics.fill(x - 1, y, x + 2, y + 1, colour);
                graphics.fill(x, y - 1, x + 1, y + 2, colour);
            }
        }
    }

    /** Splinters flying off the end of the health and falling, after a hit. */
    private static void drawShards(GuiGraphics graphics, int edge, int barY, float life, boolean corrupt) {
        int alpha = (int) (255 * (1.0F - life));
        for (int i = 0; i < 9; i++) {
            float speed = 8.0F + (i * 7) % 13;
            int x = edge + Math.round((i - 3.5F) * speed * life * 0.6F);
            int y = barY + 2 + Math.round((-6.0F - i % 4 * 3) * life + 26.0F * life * life);
            int tone = i % 3 == 0 ? (corrupt ? 0x50101C : 0x5AA8E8)
                    : i % 3 == 1 ? (corrupt ? 0xD0203C : 0x96E8FA) : corrupt ? 0xFF8090 : 0xF4FAFF;
            int colour = alpha << 24 | tone;
            if (alpha > 8) {
                graphics.fill(x, y, x + 1, y + 2 + i % 2, colour);
            }
        }
    }
}
