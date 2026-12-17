package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.particles.ParticleTypes;

import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;

/** Particles that hang about the golems, drawn on the client. */
final class AmbientParticles {
    private final GolemBoss boss;

    AmbientParticles(GolemBoss boss) {
        this.boss = boss;
    }

    /** Flame and frost left hanging behind the dash. */
    void dashTrail() {
        for (int i = 0; i < 12; i++) {
            this.boss.level().addParticle(
                    i % 2 == 0 && this.boss.isEnraged() ? GlacierRegistry.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                    this.boss.getRandomX(1.0), this.boss.getRandomY(), this.boss.getRandomZ(1.0), 0.0, 0.02, 0.0);
        }
    }

    /**
     * Thicker once fused: the head is where the ice holds on.
     */
    void frostAroundHead() {
        for (int i = 0; i < (this.boss.isEnraged() ? 6 : 2); i++) {
            double angle = this.boss.getRandom().nextDouble() * Math.PI * 2;
            double radius = 0.3 + this.boss.getRandom().nextDouble() * 0.6;
            this.boss.level().addParticle(ParticleTypes.SNOWFLAKE,
                    this.boss.getX() + Math.cos(angle) * radius,
                    this.boss.getEyeY() + 0.2 + this.boss.getRandom().nextDouble() * 0.7,
                    this.boss.getZ() + Math.sin(angle) * radius,
                    0.0, -0.02, 0.0);
        }
    }

    /** Flames streaming off Ember's back and legs, opposite to the way it is moving. */
    void fireFlare() {
        double dx = this.boss.getX() - this.boss.xo;
        double dz = this.boss.getZ() - this.boss.zo;
        double speed = Math.sqrt(dx * dx + dz * dz);
        if (speed < 0.02) {
            return;
        }
        dx /= speed;
        dz /= speed;
        for (int i = 0; i < 6; i++) {
            double back = 0.7 + this.boss.getRandom().nextDouble() * 0.8;
            double side = (this.boss.getRandom().nextDouble() - 0.5) * 1.2;
            this.boss.level().addParticle(i == 0 ? ParticleTypes.LARGE_SMOKE : GlacierRegistry.CINDERBLIGHT_PARTICLE.get(),
                    this.boss.getX() - dx * back - dz * side,
                    this.boss.getY() + 0.1 + this.boss.getRandom().nextDouble() * 1.4,
                    this.boss.getZ() - dz * back + dx * side,
                    -dx * 0.05, 0.02, -dz * 0.05);
        }
    }
}
