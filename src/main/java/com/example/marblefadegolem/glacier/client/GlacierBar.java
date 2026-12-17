package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.shared.client.BarParts;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * The twins' small themed bars, which share a row: ice on the left, lava on the right. A golem fighting alone is
 * centred.
 */
public class GlacierBar {
    /** Between the two bars. */
    private static final int GAP = 6;

    /** Snow falls over the ice bar, embers rise from the lava bar. */
    private static final BarParts.Theme ICE = BarParts.Theme.of("glacier", "ice", 0xBFEFFF, 0xEFFBFF, 0xFFE8F8FF, 90, false);

    private static final BarParts.Theme LAVA = BarParts.Theme.of("glacier", "lava", 0xFF5A6E, 0xE8485C, 0xFFFFC2CC, 45, true);

    /** Both at once, for the Glacier's last stand. */
    private static final BarParts.Theme RAGE = BarParts.Theme.of("glacier", "rage", 0xFFD0D8, 0xE8485C, 0xFFFFFFFF, 30, true);

    /** Layout for the frame being drawn. */
    private static int iceCount;
    private static int lavaCount;
    private static int rows;
    private static int firstRowY;
    /** Both kinds were on screen last frame. */
    private static boolean paired;

    public static void startFrame() {
        paired = iceCount > 0 && lavaCount > 0;
        iceCount = lavaCount = rows = 0;
    }

    /**
     * The nth ice bar and the nth lava bar share the nth row. The enraged bar is still the Glacier's. Only a bar that
     * opens a new row takes up space. Name and health share one line above the bar.
     */
    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event, String marker) {
        LerpingBossEvent boss = event.getBossEvent();
        BarParts.Theme theme = GolemBoss.ICE_BAR.equals(marker) ? ICE : GolemBoss.LAVA_BAR.equals(marker) ? LAVA
                : GolemBoss.RAGE_BAR.equals(marker) ? RAGE : null;
        if (theme == null) {
            return;
        }
        event.setCanceled(true);

        boolean onLeft = theme != LAVA;
        int row = onLeft ? iceCount++ : lavaCount++;
        if (rows == 0) {
            firstRowY = event.getY();
        }
        event.setIncrement(row >= rows ? BarParts.ROW_HEIGHT : 0);
        rows = Math.max(rows, row + 1);

        GuiGraphics graphics = event.getGuiGraphics();
        long now = Util.getMillis();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        float trail = BarParts.updateTrail(boss.getId(), health, now);
        boolean low = health <= BarParts.LOW_HEALTH;

        int screenCentre = graphics.guiWidth() / 2;
        int frameX = !paired ? screenCentre - BarParts.FRAME_WIDTH / 2
                : onLeft ? screenCentre - GAP / 2 - BarParts.FRAME_WIDTH : screenCentre + GAP / 2;
        int barX = frameX + BarParts.BAR_X;
        int barY = firstRowY + row * BarParts.ROW_HEIGHT + 4;
        BarParts.drawBar(graphics, theme, boss.getName(), barX, barY, health, trail, low, now);
        drawParticles(graphics, theme, barX, barY, now);
        drawName(graphics, theme, boss.getName(), barX, barY, health, low, now);
    }

    private static void drawName(GuiGraphics graphics, BarParts.Theme theme, Component name, int barX, int barY, float health,
                                 boolean low, long now) {
        Minecraft minecraft = Minecraft.getInstance();
        int centre = barX + BarParts.BAR_WIDTH / 2;
        Component percent = Component.literal("  " + Mth.ceil(health * 100) + "%")
                .withColor(low && now / 250 % 2 == 0 ? 0xFF6060 : 0xFFFFFF);
        graphics.drawCenteredString(minecraft.font, Component.empty().append(name).append(percent),
                centre, barY - 12, theme.textColour());
    }

    /**
     * Positions come from the clock alone, so there is nothing to keep track of.
     *
     * The enraged bar has snow falling among the rising embers.
     */
    private static void drawParticles(GuiGraphics graphics, BarParts.Theme theme, int barX, int barY, long now) {
        for (int i = 0; i < 7; i++) {
            float life = (now + i * 977L) % 1600 / 1600.0F;
            boolean snow = theme == RAGE && i % 2 == 0;
            boolean rising = theme.rising() && !snow;
            int colour = snow ? ICE.particleColour() : theme.particleColour();
            int x = barX + (i * 47 + 11) % BarParts.BAR_WIDTH + Math.round(Mth.sin(life * Mth.TWO_PI + i) * 2.0F);
            int y = rising ? barY + 3 - Math.round(life * 9.0F) : barY - 2 + Math.round(life * 11.0F);
            int alpha = (int) (230 * Mth.sin(life * Mth.PI));
            if (alpha > 8) {
                graphics.fill(x, y, x + 1, y + 1, alpha << 24 | colour);
            }
        }
    }
}
