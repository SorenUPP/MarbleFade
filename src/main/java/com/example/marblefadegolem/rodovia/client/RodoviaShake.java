package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.rodovia.entity.SeraphDeath;
import com.example.marblefadegolem.shared.client.SlamShake;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** How hard her fall, her punches and her end shake the camera: from 0 to about 1, more for the heaviest. */
public class RodoviaShake {
    public static float strength(Entity entity, Vec3 camera, float partialTick) {
        float strength = 0.0F;
        if (entity instanceof Seraph seraph && seraph.looksFallen() && !seraph.isPlunging()) {
            float age = seraph.landedTicks(partialTick);
            double near = 1.0 - seraph.position().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                strength = Math.max(strength, (float) near * (1.0F - age / SlamShake.DURATION));
            }
            float burst = seraph.deathTime + partialTick - SeraphDeath.BURST;
            if (near > 0.0 && seraph.deathTime > 0 && burst >= 0.0F && burst < SlamShake.DURATION * 2) {
                strength = Math.max(strength, 2.5F * (float) near * (1.0F - burst / (SlamShake.DURATION * 2)));
            }
            float punched = seraph.punchTicks(partialTick) - 14.0F;
            if (near > 0.0 && seraph.punchAmount(partialTick) > 0.5F && punched >= 0.0F
                    && punched < SlamShake.DURATION) {
                // The diving copies of a barrage hit harder
                float force = seraph.isCopy() ? 1.8F : 1.0F;
                strength = Math.max(strength, force * (float) near * (1.0F - punched / SlamShake.DURATION));
            }
        }
        return strength;
    }
}
