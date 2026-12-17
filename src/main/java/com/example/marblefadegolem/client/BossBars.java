package com.example.marblefadegolem.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.entity.ChainedGolem;
import com.example.marblefadegolem.entity.GolemBoss;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Replaces the vanilla boss bar of the two golems with small themed ones that share a row:
 * ice on the left, lava on the right. A golem fighting alone is centred. Harrow has a crystal bar of its own,
 * always centred, which cracks as its health falls and throws off shards when hit.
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

    private static final Theme CRYSTAL = Theme.of("crystal", 0xD8E8FF, 0xF4FAFF, 0xFFF2E8FF, 0, false);
    /** Harrow after his scream. */
    private static final Theme CORRUPT = Theme.of("corrupt", 0xFF5060, 0xE8485C, 0xFFFF9098, 0, false);

    /** How long the bar shakes, and how long the shards fly, after a hit. */
    private static final int SHAKE_MILLIS = 180;
    private static final int SHARD_MILLIS = 550;
    /** Cracks open below these shares of health: where along the bar each one is. */
    private static final float[] CRACK_HEALTH = {0.85F, 0.7F, 0.55F, 0.4F, 0.25F, 0.12F};
    private static final int[] CRACK_AT = {78, 31, 55, 12, 96, 43};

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
        boolean corrupt = ChainedGolem.CORRUPT_BAR.equals(marker);
        if (corrupt || ChainedGolem.BAR.equals(marker)) {
            renderCrystal(event, corrupt);
            return;
        }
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
        drawBar(graphics, theme, boss.getName(), barX, barY, health, trail, low, now);
        drawParticles(graphics, theme, barX, barY, now);
        drawName(graphics, theme, boss.getName(), barX, barY, health, low, now);
    }

    /** Harrow's bar takes the next free line, whatever the twins are doing. */
    private static void renderCrystal(CustomizeGuiOverlayEvent.BossEventProgress event, boolean corrupt) {
        LerpingBossEvent boss = event.getBossEvent();
        event.setCanceled(true);
        event.setIncrement(ROW_HEIGHT);

        GuiGraphics graphics = event.getGuiGraphics();
        long now = Util.getMillis();
        float health = Mth.clamp(boss.getProgress(), 0.0F, 1.0F);
        float trail = updateTrail(boss.getId(), health, now);
        boolean low = health <= LOW_HEALTH;
        long sinceHit = now - TRAILS.get(boss.getId()).hitTime;

        int shake = sinceHit < SHAKE_MILLIS ? Math.round(Mth.sin(sinceHit * 0.09F) * 2.0F) : 0;
        int barX = graphics.guiWidth() / 2 - BAR_WIDTH / 2 + shake;
        int barY = event.getY() + 4;
        drawBar(graphics, corrupt ? CORRUPT : CRYSTAL, boss.getName(), barX, barY, health, trail, low, now);
        drawCracks(graphics, barX, barY, health);
        drawGlints(graphics, barX, barY, now);
        if (sinceHit < SHARD_MILLIS) {
            drawShards(graphics, barX + Math.round(health * BAR_WIDTH), barY, sinceHit / (float) SHARD_MILLIS, corrupt);
        }
        drawShimmeringName(graphics, boss.getName().getString(), barX - shake, barY, now, corrupt);
    }

    private static void drawBar(GuiGraphics graphics, Theme theme, Component name, int barX, int barY, float health,
                                float trail, boolean low, long now) {
        int filled = Mth.ceil(health * BAR_WIDTH);

        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, 0xD0101018);
        graphics.fill(barX + filled, barY, barX + Mth.ceil(trail * BAR_WIDTH), barY + BAR_HEIGHT, theme.trailColour);
        // A scroll time of 0 keeps the fill still
        int scroll = theme.scrollMillis == 0 ? 0 : (int) (now / theme.scrollMillis % BAR_WIDTH);
        graphics.blit(theme.fill, barX, barY, scroll, 0.0F, filled, BAR_HEIGHT, BAR_WIDTH * 2, BAR_HEIGHT);
        if (low) {
            int alpha = (int) (60 + 60 * Math.sin(now / 120.0));
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, alpha << 24 | 0xFF2020);
        }

        graphics.blit(theme.frame, barX - BAR_X, barY - BAR_Y, 0.0F, 0.0F,
                FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH, FRAME_HEIGHT);
    }

    private static void drawName(GuiGraphics graphics, Theme theme, Component name, int barX, int barY, float health,
                                 boolean low, long now) {
        Minecraft minecraft = Minecraft.getInstance();
        int centre = barX + BAR_WIDTH / 2;
        Component percent = Component.literal("  " + Mth.ceil(health * 100) + "%")
                .withColor(low && now / 250 % 2 == 0 ? 0xFF6060 : 0xFFFFFF);
        graphics.drawCenteredString(minecraft.font, Component.empty().append(name).append(percent),
                centre, barY - 12, theme.textColour);
    }

    /**
     * Harrow's name: frozen letters over a deep shadow, holding their place while a gleam sweeps across them
     * every few seconds.
     */
    private static void drawShimmeringName(GuiGraphics graphics, String name, int barX, int barY, long now,
                                           boolean corrupt) {
        Font font = Minecraft.getInstance().font;
        int x = barX + BAR_WIDTH / 2 - font.width(name) / 2;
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
            for (int y = 0; y < BAR_HEIGHT; y++) {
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
            int x = barX + (int) ((time / 1300 * 53 + i * 29) % BAR_WIDTH);
            int y = barY + (i * 2) % BAR_HEIGHT;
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
