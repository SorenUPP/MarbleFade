package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * While Thuy Lei has you in the air the camera steps out behind you and black bars close in top and bottom. Your own
 * view comes back once you are down.
 */
public class SkyCinema {
    /** Ticks the view lingers on the landing. */
    private static final int LINGER = 28;
    private static final float BAR_SHARE = 0.11F;

    private static CameraType before;
    private static int left;
    private static float bars;
    private static float lastBars;

    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean caught = minecraft.player != null && (minecraft.player.hasEffect(ThuyLeiRegistry.LAUNCHED)
                || minecraft.player.hasEffect(ThuyLeiRegistry.CRUSHED));
        if (caught) {
            if (left == 0) {
                before = minecraft.options.getCameraType();
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            left = LINGER;
        } else if (left > 0 && --left == 0) {
            minecraft.options.setCameraType(before);
        }
        lastBars = bars;
        bars = Mth.clamp(bars + (left > 0 ? 0.2F : -0.2F), 0.0F, 1.0F);
    }

    public static void draw(RenderGuiEvent.Post event) {
        float shown = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(true), lastBars, bars);
        if (shown <= 0.0F) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int height = (int) (graphics.guiHeight() * BAR_SHARE * shown);
        graphics.fill(0, 0, graphics.guiWidth(), height, 0xFF000000);
        graphics.fill(0, graphics.guiHeight() - height, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
    }
}
