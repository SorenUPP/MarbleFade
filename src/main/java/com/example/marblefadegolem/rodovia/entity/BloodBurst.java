package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Sends Anastasia's blood effects to whoever can see them. Only to be seen: nothing is hurt by them. */
final class BloodBurst {
    private BloodBurst() {
    }

    /** A burst this many blocks across, standing at a spot. */
    static void splash(ServerLevel level, Vec3 at, double size) {
        sized(level, RodoviaRegistry.BLOOD_SPLASH.get(), at, size);
    }

    /** A shock of blood running out along the ground to this radius. */
    static void ring(ServerLevel level, Vec3 at, double radius) {
        sized(level, RodoviaRegistry.BLOOD_RING.get(), at.add(0.0, 0.08, 0.0), radius);
    }

    /** Drops flung out all round, this fast along the ground and upward. */
    static void spray(ServerLevel level, Vec3 at, int count, double out, double up) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double flat = out * (0.3 + random.nextDouble() * 0.7);
            drop(level, at, Math.cos(angle) * flat, up * (0.3 + random.nextDouble() * 0.7), Math.sin(angle) * flat);
        }
    }

    static void drop(ServerLevel level, Vec3 at, double dx, double dy, double dz) {
        // A count of none sends one particle flying the way given
        level.sendParticles(RodoviaRegistry.BLOOD_DROP.get(), at.x, at.y, at.z, 0, dx, dy, dz, 1.0);
    }

    /** The size travels as the particle's speed. */
    private static void sized(ServerLevel level, SimpleParticleType type, Vec3 at, double size) {
        level.sendParticles(type, at.x, at.y, at.z, 0, size, 0.0, 0.0, 1.0);
    }

    /** Where a fist meets the ground. */
    static void slam(ServerLevel level, Vec3 at, double radius) {
        ring(level, at, radius * 1.35);
        splash(level, at.add(0.0, radius * 0.4, 0.0), radius * 1.1);
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2 + level.getRandom().nextDouble();
            splash(level, at.add(Math.cos(angle) * radius * 0.7, 0.5, Math.sin(angle) * radius * 0.7), radius * 0.5);
        }
        spray(level, at.add(0.0, 0.3, 0.0), 60, 0.55, 0.75);
    }
}
