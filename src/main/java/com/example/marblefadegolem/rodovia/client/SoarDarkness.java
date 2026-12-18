package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.shared.client.Darkness;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The dark while Anastasia hangs in the air gathering her barrage (see Darkness). It lifts as she dives. */
public class SoarDarkness {
    public static void fog(ViewportEvent.RenderFog event) {
        Seraph seraph = soaring((float) event.getPartialTick());
        if (seraph != null) {
            Darkness.fog(event, seraph, seraph.gloomAmount((float) event.getPartialTick()));
        }
    }

    public static void colour(ViewportEvent.ComputeFogColor event) {
        Seraph seraph = soaring((float) event.getPartialTick());
        if (seraph != null) {
            Darkness.colour(event, seraph.gloomAmount((float) event.getPartialTick()));
        }
    }

    /** The nearest of her with any dark about her. */
    private static Seraph soaring(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.player.isSpectator()) {
            return null;
        }
        Seraph nearest = null;
        double best = Darkness.RANGE;
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof Seraph seraph && seraph.isAlive() && seraph.gloomAmount(partialTick) > 0.0F
                    && seraph.distanceTo(minecraft.player) <= best) {
                nearest = seraph;
                best = seraph.distanceTo(minecraft.player);
            }
        }
        return nearest;
    }
}
