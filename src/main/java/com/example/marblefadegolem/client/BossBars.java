package com.example.marblefadegolem.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.entity.GolemBoss;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Replaces the vanilla boss bar of the two golems with small themed ones that share a row:
 * ice on the left, lava on the right. A golem fighting alone is centred.
 */
public class BossBars {
    /** Must match tools/make_boss_bars.py. */
    private static final int FRAME_WIDTH = 140;
    private static final int FRAME_HEIGHT = 19;
    private static final int BAR_WIDTH = 112;
    private static final int BAR_HEIGHT = 5;
    private static final int BAR_X = 14;
    private static final int BAR_Y = 7;

    /** Between the two bars. */
    private static final int GAP = 6;
    private static final int ROW_HEIGHT = 26;

    private static final float LOW_HEALTH = 0.25F;

    private record Theme(ResourceLocation frame, ResourceLocation fill, int textColour, int particleColour,
                         int trailColour, int scrollMillis, boolean rising) {
        static Theme of(String name, int textColour, int particleColour, int trailColour, int scrollMillis,
                        boolean rising) {
            return new Theme(texture(name + "_frame"), texture(name + "_fill"), textColour, particleColour,
                    trailColour, scrollMillis, rising);
        }

        private static ResourceLocation texture(String name) {
            return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/gui/" + name + ".png");
        }
    }

    /** Snow falls over the ice bar, embers rise from the lava bar. */
    private static final Theme ICE = Theme.of("ice", 0xBFEFFF, 0xEFFBFF, 0xFFE8F8FF, 90, false);
    private static final Theme LAVA = Theme.of("lava", 0xFF5A6E, 0xE8485C, 0xFFFFC2CC, 45, true);
    /** Both at once, for the Glacier's last stand. */
    private static final Theme RAGE = Theme.of("rage", 0xFFD0D8, 0xE8485C, 0xFFFFFFFF, 30, true);

    /** The pale chunk left behind after a hit, which drains down to the real health. */
    private static final class Trail {
        float value;
        float last;
        long hitTime;
        long frameTime;
    }

    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    /** Layout for the frame being drawn. */
    private static int iceCount;
    private static int lavaCount;
    private static int rows;
    private static int firstRowY;
    /** Both kinds were on screen last frame. */
    private static boolean paired;

    public static void startFrame(RenderGuiEvent.Pre event) {
        paired = iceCount > 0 && lavaCount > 0;
        iceCount = lavaCount = rows = 0;
    }

    /**
     * Some other boss, leave it alone.
     * The nth ice bar and the nth lava bar share the nth row.
     * The enraged bar is still the Glacier's.
     * Only a bar that opens a new row takes up space.
     * Name and health share one line above the bar.
     */
    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent boss = event.getBossEvent();
        String marker = boss.getName().getStyle().getInsertion();
        Theme theme = GolemBoss.ICE_BAR.equals(marker) ? ICE : GolemBoss.LAVA_BAR.equals(marker) ? LAVA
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
        event.setIncrement(row >= rows ? ROW_HEIGHT : 0);
        rows = Math.max(rows, row + 1);

        GuiGraphics graphics = event.getGuiGraphics();
        long now = Util.getMillis();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        float trail = updateTrail(boss.getId(), health, now);
        boolean low = health <= LOW_HEALTH;

        int screenCentre = graphics.guiWidth() / 2;
        int frameX = !paired ? screenCentre - FRAME_WIDTH / 2
                : onLeft ? screenCentre - GAP / 2 - FRAME_WIDTH : screenCentre + GAP / 2;
        int barX = frameX + BAR_X;
        int barY = firstRowY + row * ROW_HEIGHT + 4;
        int filled = Mth.ceil(health * BAR_WIDTH);

        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, 0xD0101018);
        graphics.fill(barX + filled, barY, barX + Mth.ceil(trail * BAR_WIDTH), barY + BAR_HEIGHT, theme.trailColour);
        int scroll = (int) (now / theme.scrollMillis % BAR_WIDTH);
        graphics.blit(theme.fill, barX, barY, scroll, 0.0F, filled, BAR_HEIGHT, BAR_WIDTH * 2, BAR_HEIGHT);
        if (low) {
            int alpha = (int) (60 + 60 * Math.sin(now / 120.0));
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, alpha << 24 | 0xFF2020);
        }

        graphics.blit(theme.frame, barX - BAR_X, barY - BAR_Y, 0.0F, 0.0F,
                FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH, FRAME_HEIGHT);
        drawParticles(graphics, theme, barX, barY, now);

        Minecraft minecraft = Minecraft.getInstance();
        int centre = barX + BAR_WIDTH / 2;
        Component percent = Component.literal("  " + Mth.ceil(health * 100) + "%")
                .withColor(low && now / 250 % 2 == 0 ? 0xFF6060 : 0xFFFFFF);
        graphics.drawCenteredString(minecraft.font, Component.empty().append(boss.getName()).append(percent),
                centre, barY - 12, theme.textColour);
    }

    /**
     * Hold for a moment after a hit, then drain.
     */
    private static float updateTrail(UUID id, float health, long now) {
        Trail trail = TRAILS.computeIfAbsent(id, key -> {
            Trail created = new Trail();
            created.value = created.last = health;
            created.frameTime = now;
            return created;
        });
        if (health < trail.last - 0.001F) {
            trail.hitTime = now;
        }
        trail.last = health;
        if (now - trail.hitTime > 400) {
            trail.value -= (now - trail.frameTime) / 2500.0F;
        }
        trail.value = Math.max(trail.value, health);
        trail.frameTime = now;
        return trail.value;
    }

    /**
     * Positions come from the clock alone, so there is nothing to keep track of.
     *
     * The enraged bar has snow falling among the rising embers.
     */
    private static void drawParticles(GuiGraphics graphics, Theme theme, int barX, int barY, long now) {
        for (int i = 0; i < 7; i++) {
            float life = (now + i * 977L) % 1600 / 1600.0F;
            boolean snow = theme == RAGE && i % 2 == 0;
            boolean rising = theme.rising && !snow;
            int colour = snow ? ICE.particleColour : theme.particleColour;
            int x = barX + (i * 47 + 11) % BAR_WIDTH + Math.round(Mth.sin(life * Mth.TWO_PI + i) * 2.0F);
            int y = rising ? barY + 3 - Math.round(life * 9.0F) : barY - 2 + Math.round(life * 11.0F);
            int alpha = (int) (230 * Mth.sin(life * Mth.PI));
            if (alpha > 8) {
                graphics.fill(x, y, x + 1, y + 1, alpha << 24 | colour);
            }
        }
    }
}
