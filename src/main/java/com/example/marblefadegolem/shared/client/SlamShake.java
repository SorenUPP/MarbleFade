package com.example.marblefadegolem.shared.client;

import com.example.marblefadegolem.glacier.client.GlacierShake;
import com.example.marblefadegolem.rodovia.client.RodoviaShake;
import com.example.marblefadegolem.thuylei.client.ThuyLeiShake;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Shakes the camera when one of the bosses' blows lands nearby. Each boss says how hard its own do. */
public class SlamShake {
    public static final double RANGE = 16.0;
    public static final float DURATION = 9.0F;
    /** Degrees at point blank. */
    private static final float STRENGTH = 2.5F;

    /**
     * Respects the "Distortion Effects" accessibility slider.
     */
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.options.screenEffectScale().get() <= 0.0) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = (float) event.getPartialTick();
        float strength = 0.0F;
        for (var entity : minecraft.level.entitiesForRendering()) {
            strength = Math.max(strength, GlacierShake.strength(entity, camera, partialTick));
            strength = Math.max(strength, RodoviaShake.strength(entity, camera, partialTick));
            strength = Math.max(strength, ThuyLeiShake.strength(entity, camera, partialTick));
        }
        if (strength > 0.0F) {
            strength *= STRENGTH * minecraft.options.screenEffectScale().get().floatValue();
            float time = minecraft.level.getGameTime() + partialTick;
            event.setRoll(event.getRoll() + Mth.sin(time * 2.3F) * strength);
            event.setPitch(event.getPitch() + Mth.cos(time * 3.1F) * strength * 0.6F);
        }
    }
}
