package com.example.marblefadegolem.shared.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The dark closing in round a boss while it charges in the air: black fog drawn in from afar until it starts just
 * behind the boss, so it always stands out against black. Blindness and the like still close in further, on top of
 * this. Each boss says when, and how far along, from 0 to 1.
 */
public class Darkness {
    public static final double RANGE = 200.0;
    /** Room past the boss for what it has round it. */
    private static final float CLEAR_BEHIND = 8.0F;
    /** Blocks from there to solid black. */
    private static final float FADE = 8.0F;

    /**
     * Closing steadily from as far as can be seen, down to just behind the boss.
     * The sky is all behind the boss.
     * Backing out past the render distance mustn't get rid of the dark.
     * Never opening up what blindness or water already hides.
     * Or the new distances are ignored.
     */
    public static void fog(ViewportEvent.RenderFog event, Entity boss, float dark) {
        if (dark <= 0.0F) {
            return;
        }
        float open = event.getFarPlaneDistance();
        float near;
        float far;
        if (event.getMode() == FogRenderer.FogMode.FOG_SKY) {
            near = 0.0F;
            far = Mth.lerp(dark, open, 1.0F);
        } else {
            float behind = (float) event.getCamera().getPosition()
                    .distanceTo(boss.getPosition((float) event.getPartialTick())) + CLEAR_BEHIND;
            behind = Math.min(behind, open * 0.85F);
            near = Mth.lerp(dark, open, behind);
            far = Mth.lerp(dark, open + FADE, behind + FADE);
        }
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), near));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), far));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    public static void colour(ViewportEvent.ComputeFogColor event, float dark) {
        float light = 1.0F - dark;
        event.setRed(event.getRed() * light);
        event.setGreen(event.getGreen() * light);
        event.setBlue(event.getBlue() * light);
    }
}
