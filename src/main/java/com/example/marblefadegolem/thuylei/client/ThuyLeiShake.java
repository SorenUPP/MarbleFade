package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.shared.client.SlamShake;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.example.marblefadegolem.thuylei.effect.ElectrifiedEffect;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** How hard his heel shakes the camera as it comes down. */
public class ThuyLeiShake {
    public static float strength(Entity entity, Vec3 camera, float partialTick) {
        if (entity instanceof ThuyLeiWyrm wyrm) {
            return wyrm.shake(camera, partialTick);
        }
        // Their own camera jolts with every shock of his lightning in them
        if (entity == net.minecraft.client.Minecraft.getInstance().player && entity instanceof LivingEntity living) {
            var shock = living.getEffect(ThuyLeiRegistry.ELECTRIFIED);
            if (shock != null && ElectrifiedEffect.shocking(shock.getDuration())) {
                return 0.9F;
            }
        }
        if (entity instanceof ThuyLei boss) {
            // His lasers shake hardest of all, measured from where they strike
            float blast = boss.blastTicks(partialTick);
            double close = 1.0 - boss.blastPos().distanceTo(camera) / (SlamShake.RANGE * 1.5);
            if (close > 0.0 && blast < SlamShake.DURATION * 1.6F) {
                return 3.0F * (float) close * (1.0F - blast / (SlamShake.DURATION * 1.6F));
            }
            float age = boss.impactTicks(partialTick);
            double near = 1.0 - boss.position().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                return 1.5F * (float) near * (1.0F - age / SlamShake.DURATION);
            }
        }
        if (entity instanceof ThuyLeiSnare snare) {
            float age = snare.impactTicks(partialTick);
            double near = 1.0 - snare.position().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                return 2.5F * (float) near * (1.0F - age / SlamShake.DURATION);
            }
        }
        // Harder still when a dragon drives someone into the ground
        if (entity instanceof ThuyLeiDragon dragon) {
            float age = dragon.impactTicks(partialTick);
            double near = 1.0 - dragon.position().distanceTo(camera) / SlamShake.RANGE;
            if (near > 0.0 && age < SlamShake.DURATION) {
                return 2.5F * (float) near * (1.0F - age / SlamShake.DURATION);
            }
        }
        return 0.0F;
    }
}
