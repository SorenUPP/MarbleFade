package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.BARRAGE_CHARGE;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.BARRAGE_SPEARS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.BARRAGE_THROW;

/** MarbleFade's spear barrage: the sparks while it charges and the spears it rains down. */
final class SpearRain {
    private final GolemBoss boss;

    /** How far about the targets the rain spreads. */
    private static final double BARRAGE_SCATTER = 10.0;

    SpearRain(GolemBoss boss) {
        this.boss = boss;
    }

    /**
     * Sparks drawn in to the hanging spears, ice and flame winding up round the body, and a ring bursting
     * outwards as it charges.
     *
     * Two winding streams, more as it builds.
     */
    void barrageSparks() {
        int tick = this.boss.getBarrageTick();
        if (tick < BARRAGE_CHARGE || tick >= BARRAGE_THROW) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Vec3 spear = this.boss.position().add(barrageSpearOffset(this.boss.yBodyRot, this.boss.getBarragePitch(),
                    this.boss.getRandom().nextInt(BARRAGE_SPEARS)));
            Vec3 from = new Vec3(this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian())
                    .normalize();
            this.boss.level().addParticle(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), spear.x + from.x, spear.y + from.y,
                    spear.z + from.z, -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
        float heat = this.boss.getBarrageCharge(0.0F);
        for (int i = 0; i < 2 + (int) (heat * 4); i++) {
            double angle = tick * 0.45 + Math.PI * i;
            double height = (tick * 0.09 + i * 0.6) % 4.0;
            this.boss.level().addParticle(i % 2 == 0 ? GlacierRegistry.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                    this.boss.getX() + Math.cos(angle) * 1.7, this.boss.getY() + height, this.boss.getZ() + Math.sin(angle) * 1.7,
                    -Math.sin(angle) * 0.08, 0.08, Math.cos(angle) * 0.08);
        }
        if ((tick - BARRAGE_CHARGE) % 20 == 0) {
            for (int i = 0; i < 48; i++) {
                double angle = Math.PI * 2 * i / 48;
                this.boss.level().addParticle(
                        i % 2 == 0 ? GlacierRegistry.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                        this.boss.getX(), this.boss.getY() + 1.8, this.boss.getZ(), Math.cos(angle) * 0.45, 0.0, Math.sin(angle) * 0.45);
            }
        }
    }

    /**
     * One spear of the rain, curving from its place in the formation round to a spot on the ground: every other
     * one where a target stands now, the rest scattered about. Nothing homes, so moving out of the way works.
     *
     * Off outwards from the middle of the formation first (never downwards), then round and down.
     */
    void rainSpear(int index, List<LivingEntity> targets) {
        Vec3 point = targets.get(index / 2 % targets.size()).position();
        if (index % 2 == 1) {
            double angle = this.boss.getRandom().nextDouble() * Math.PI * 2;
            double out = 2.5 + this.boss.getRandom().nextDouble() * (BARRAGE_SCATTER - 2.5);
            point = point.add(Math.cos(angle) * out, 0.0, Math.sin(angle) * out);
        }
        Vec3 from = this.boss.position().add(barrageSpearOffset(this.boss.yBodyRot, this.boss.getBarragePitch(), index));
        Vec3 out = from.subtract(this.boss.position().add(barrageHub(this.boss.yBodyRot))).normalize();
        out = new Vec3(out.x, Math.abs(out.y) * 0.4, out.z);
        Vec3 start = out.scale(0.8).add(point.subtract(from).normalize().scale(0.6)).add(0.0, 0.2, 0.0).normalize();
        CinderBolt bolt = new CinderBolt(this.boss, start, this.boss.level());
        bolt.setPos(from);
        bolt.makeSwift();
        bolt.curveTo(point.add(0.0, -0.3, 0.0));
        this.boss.level().addFreshEntity(bolt);
        this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 2.0F, 0.6F + index * 0.05F);
    }
}
