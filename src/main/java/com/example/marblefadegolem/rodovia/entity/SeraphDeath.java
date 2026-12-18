package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Anastasia's end. She swells with it, blood drawn in to her and spurting out as her heart races, and then bursts.
 * It is only a sight: nothing is hurt and no block is touched.
 */
public final class SeraphDeath {
    /** When she bursts, counted from the killing blow, and when what is left of her is taken away. */
    public static final int BURST = 50;
    static final int OVER = BURST + 14;
    private static final DustColorTransitionOptions BLOOD = new DustColorTransitionOptions(
            new Vector3f(0.85F, 0.04F, 0.06F), new Vector3f(0.25F, 0.0F, 0.02F), 2.0F);

    private SeraphDeath() {
    }

    static void tick(Seraph seraph, int time) {
        ServerLevel level = (ServerLevel) seraph.level();
        Vec3 middle = seraph.position().add(0.0, 1.6, 0.0);
        if (time < BURST) {
            gather(seraph, level, middle, time);
            return;
        }
        if (time == BURST) {
            burst(seraph, level, middle);
        }
        // The shock running out, and what was thrown up raining back
        double wide = (time - BURST) * 0.8;
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI / 24;
            level.sendParticles(BLOOD, middle.x + Math.cos(angle) * wide, seraph.getY() + 0.2,
                    middle.z + Math.sin(angle) * wide, 1, 0.0, 0.2, 0.0, 0.0);
        }
        // A second and third shock behind the first, and a rain of what went up
        Vec3 ground = seraph.position();
        if (time == BURST + 4 || time == BURST + 8) {
            BloodBurst.ring(level, ground.add(0.0, (time - BURST) * 0.01, 0.0), time == BURST + 4 ? 8.0 : 11.0);
        }
        for (int i = 0; i < 10; i++) {
            Vec3 above = middle.add((seraph.getRandom().nextDouble() - 0.5) * 12.0, 4.0 + seraph.getRandom().nextDouble() * 2.0,
                    (seraph.getRandom().nextDouble() - 0.5) * 12.0);
            BloodBurst.drop(level, above, 0.0, -0.2, 0.0);
        }
        if (time >= OVER) {
            seraph.remove(Entity.RemovalReason.KILLED);
        }
    }

    private static void gather(Seraph seraph, ServerLevel level, Vec3 middle, int time) {
        double built = (double) time / BURST;
        // Drawn in from a shell, again and again
        double reach = 3.5 - (time % 10) * 0.32;
        for (int i = 0; i < 18; i++) {
            double around = i * 2.39996 + time / 10;
            double up = 1.0 - (i + 0.5) / 9.0;
            double flat = Math.sqrt(1.0 - up * up);
            level.sendParticles(BLOOD, middle.x + Math.cos(around) * flat * reach, middle.y + up * reach,
                    middle.z + Math.sin(around) * flat * reach, 1, 0.0, 0.0, 0.0, 0.0);
        }
        // Spurting from her, harder as it builds
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, middle.x, middle.y, middle.z, 1 + (int) (built * 6),
                0.3, 0.6, 0.3, 0.1 + built * 0.3);
        level.sendParticles(BLOOD, middle.x, middle.y, middle.z, 4 + (int) (built * 20), 0.3, 0.7, 0.3, 0.0);
        int beat = built < 0.4 ? 10 : built < 0.75 ? 6 : 3;
        if (time % beat == 0) {
            sound(seraph, SoundEvents.WARDEN_HEARTBEAT, 3.0F, 0.8F + (float) built);
            SeraphBlood.spill(level, seraph.position(), 1.5F + (float) built * 3.0F, seraph);
        }
        if (time == 1) {
            sound(seraph, SoundEvents.GHAST_SCREAM, 3.0F, 0.5F);
        }
    }

    private static void burst(Seraph seraph, ServerLevel level, Vec3 middle) {
        seraph.setInvisible(true);
        double x = middle.x, y = middle.y, z = middle.z;
        // One great burst where she was, ringed with smaller ones
        BloodBurst.splash(level, middle, 7.0);
        for (int i = 0; i < 14; i++) {
            double around = i * 2.39996;
            double up = 1.0 - (i + 0.5) / 7.0;
            double flat = Math.sqrt(1.0 - up * up);
            BloodBurst.splash(level, middle.add(Math.cos(around) * flat * 2.6, up * 2.0, Math.sin(around) * flat * 2.6),
                    2.0 + seraph.getRandom().nextDouble() * 1.8);
        }
        BloodBurst.ring(level, seraph.position(), 5.0);
        BloodBurst.spray(level, middle, 260, 0.9, 1.3);
        level.sendParticles(BLOOD, x, y, z, 250, 2.2, 1.8, 2.2, 0.0);
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, x, y, z, 80, 0.5, 0.5, 0.5, 0.9);
        // Blood over everything round about, thickest in the middle
        SeraphBlood.spill(level, seraph.position(), 8.0F, seraph);
        for (int i = 0; i < 40; i++) {
            double angle = seraph.getRandom().nextDouble() * Math.PI * 2;
            double out = 1.5 + seraph.getRandom().nextDouble() * 7.0;
            SeraphBlood.spill(level, seraph.position().add(Math.cos(angle) * out, 0.0, Math.sin(angle) * out),
                    0.8F + seraph.getRandom().nextFloat() * 2.0F, seraph);
        }
        sound(seraph, SoundEvents.GENERIC_EXPLODE.value(), 4.0F, 0.6F);
        sound(seraph, SoundEvents.SLIME_BLOCK_BREAK, 4.0F, 0.4F);
        sound(seraph, SoundEvents.WARDEN_DEATH, 3.0F, 1.3F);
    }

    private static void sound(Seraph seraph, SoundEvent sound, float volume, float pitch) {
        seraph.level().playSound(null, seraph.getX(), seraph.getY(), seraph.getZ(), sound, seraph.getSoundSource(),
                volume, pitch);
    }
}
