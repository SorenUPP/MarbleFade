package com.example.marblefadegolem.client;

import com.example.marblefadegolem.entity.ChainedGolem;
import com.example.marblefadegolem.entity.GolemBoss;
import com.example.marblefadegolem.entity.HarrowAttacks;
import com.example.marblefadegolem.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Shakes the camera when one of Glacier's or Harrow's slams lands nearby. */
public class SlamShake {
    private static final double RANGE = 16.0;
    private static final float DURATION = 9.0F;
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
        float strength = 0.0F;
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof GolemBoss golem && (golem.getType() == ModEntities.GLACIER.get() || golem.isEnraged())
                    && golem.getSlamTick() > 0 && golem.isSlamLanded()) {
                float age = golem.getSlamTick() + (float) event.getPartialTick() - GolemBoss.SLAM_IMPACT_TICK;
                Vec3 impact = golem.position().add(new Vec3(golem.getSlamOffset()));
                double near = 1.0 - impact.distanceTo(camera) / RANGE;
                if (near > 0.0 && age < DURATION) {
                    strength = Math.max(strength, (float) near * (1.0F - age / DURATION));
                }
            }
            if (entity instanceof GolemBoss golem) {
                float age = golem.getStompAge((float) event.getPartialTick());
                double near = 1.0 - golem.getStompSpot().distanceTo(camera) / RANGE;
                if (near > 0.0 && age < DURATION) {
                    strength = Math.max(strength, (float) near * (1.0F - age / DURATION));
                }
            }
        }
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof ChainedGolem harrow) {
                HarrowAttacks.Move move = harrow.getMove();
                if (move.impact < 0) {
                    continue;
                }
                float age = harrow.getMoveTick() + (float) event.getPartialTick() - move.impact;
                Vec3 impact = harrow.position().add(HarrowAttacks.slamOffset(move, harrow.yBodyRot));
                double near = 1.0 - impact.distanceTo(camera) / RANGE;
                if (near > 0.0 && age >= 0.0F && age < DURATION) {
                    strength = Math.max(strength, (float) near * (1.0F - age / DURATION));
                }
            }
        }
        if (strength > 0.0F) {
            strength *= STRENGTH * minecraft.options.screenEffectScale().get().floatValue();
            float time = minecraft.level.getGameTime() + (float) event.getPartialTick();
            event.setRoll(event.getRoll() + Mth.sin(time * 2.3F) * strength);
            event.setPitch(event.getPitch() + Mth.cos(time * 3.1F) * strength * 0.6F);
        }
    }
}
