package com.example.marblefadegolem.shared.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What the bars with a fill and a frame have in common. */
public class BarParts {
    /** Must match tools/glacier/make_glacier_bars.py and tools/harrow/make_harrow_bars.py. */
    public static final int FRAME_WIDTH = 140;
    public static final int FRAME_HEIGHT = 19;
    public static final int BAR_WIDTH = 112;
    public static final int BAR_HEIGHT = 5;
    public static final int BAR_X = 14;
    public static final int BAR_Y = 7;
    public static final int ROW_HEIGHT = 26;
    public static final float LOW_HEALTH = 0.25F;

    public record Theme(ResourceLocation frame, ResourceLocation fill, int textColour, int particleColour,
                        int trailColour, int scrollMillis, boolean rising) {
        public static Theme of(String boss, String name, int textColour, int particleColour, int trailColour, int scrollMillis,
                               boolean rising) {
            return new Theme(texture(boss, name + "_frame"), texture(boss, name + "_fill"), textColour, particleColour,
                    trailColour, scrollMillis, rising);
        }

        public static ResourceLocation texture(String boss, String name) {
            return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/gui/" + boss + "/" + name + ".png");
        }
    }

    /** The pale chunk left behind after a hit, which drains down to the real health. */
    public static final class Trail {
        public float value;
        public float last;
        public long hitTime;
        public long frameTime;
    }

    public static final Map<UUID, Trail> TRAILS = new HashMap<>();

    public static void drawBar(GuiGraphics graphics, Theme theme, Component name, int barX, int barY, float health,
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

    /**
     * Hold for a moment after a hit, then drain.
     */
    public static float updateTrail(UUID id, float health, long now) {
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
}
