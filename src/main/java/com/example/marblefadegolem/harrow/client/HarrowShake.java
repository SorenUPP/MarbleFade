package com.example.marblefadegolem.harrow.client;

import com.example.marblefadegolem.harrow.entity.ChainedGolem;
import com.example.marblefadegolem.harrow.entity.HarrowAttacks;
import com.example.marblefadegolem.shared.client.SlamShake;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** How hard Harrow's slams shake the camera: from 0 to about 1, more for the heaviest. */
public class HarrowShake {
    public static float strength(Entity entity, Vec3 camera, float partialTick) {
        float strength = 0.0F;
        if (entity instanceof ChainedGolem harrow && harrow.getMove().impact >= 0) {
            HarrowAttacks.Move move = harrow.getMove();
            float age = harrow.getMoveTick() + partialTick - move.impact;
            Vec3 impact = harrow.position().add(HarrowAttacks.slamOffset(move, harrow.yBodyRot));
            double near = 1.0 - impact.distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age >= 0.0F && age < SlamShake.DURATION) {
                strength = Math.max(strength, (float) near * (1.0F - age / SlamShake.DURATION));
            }
        }
        return strength;
    }
}
