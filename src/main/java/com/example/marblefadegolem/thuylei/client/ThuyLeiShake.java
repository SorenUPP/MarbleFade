package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.shared.client.SlamShake;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** How hard his heel shakes the camera as it comes down. */
public class ThuyLeiShake {
    public static float strength(Entity entity, Vec3 camera, float partialTick) {
        if (entity instanceof ThuyLei boss) {
            float age = boss.impactTicks(partialTick);
            double near = 1.0 - boss.position().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                return 1.5F * (float) near * (1.0F - age / SlamShake.DURATION);
            }
        }
        return 0.0F;
    }
}
