package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.example.marblefadegolem.shared.client.SlamShake;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** How hard the golem's slams and stomps shake the camera: from 0 to about 1, more for the heaviest. */
public class GlacierShake {
    public static float strength(Entity entity, Vec3 camera, float partialTick) {
        float strength = 0.0F;
        if (entity instanceof GolemBoss golem && (golem.getType() == GlacierRegistry.GLACIER.get() || golem.isEnraged())
                && golem.getSlamTick() > 0 && golem.isSlamLanded()) {
            float age = golem.getSlamTick() + partialTick - GolemBoss.SLAM_IMPACT_TICK;
            Vec3 impact = golem.position().add(new Vec3(golem.getSlamOffset()));
            double near = 1.0 - impact.distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                strength = Math.max(strength, (float) near * (1.0F - age / SlamShake.DURATION));
            }
        }
        if (entity instanceof GolemBoss golem) {
            float age = golem.getStompAge(partialTick);
            double near = 1.0 - golem.getStompSpot().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                strength = Math.max(strength, (float) near * (1.0F - age / SlamShake.DURATION));
            }
        }
        return strength;
    }
}
