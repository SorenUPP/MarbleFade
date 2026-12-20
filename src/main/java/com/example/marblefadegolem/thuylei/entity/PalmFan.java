package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * The crimson shockwaves of his palm strikes. Each is a fan that runs straight out from his hands, fast and about as
 * high as a man, and catches whoever it passes over once. Sidestep out of the cone or leap over it and it goes by.
 */
class PalmFan {
    private static final double SPEED = 1.7;
    /** How high above his feet a wave reaches, and how far below. */
    private static final double HEIGHT = 1.5;
    private static final double BELOW = 0.4;
    private static final DustParticleOptions CRIMSON = new DustParticleOptions(new Vector3f(0.85F, 0.04F, 0.08F), 1.8F);
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(0.35F, 0.02F, 0.05F), 1.1F);

    private static final class Wave {
        final Vec3 origin;
        final Vec3 heading;
        final double half;
        final double range;
        final float damage;
        final Set<LivingEntity> caught = new HashSet<>();
        /** Which rays have run into a wall and gone no further. */
        final boolean[] blocked = new boolean[64];
        double radius;

        Wave(Vec3 origin, Vec3 heading, double half, double range, float damage) {
            this.origin = origin;
            this.heading = heading;
            this.half = half;
            this.range = range;
            this.damage = damage;
        }
    }

    private final ThuyLei boss;
    private final List<Wave> waves = new ArrayList<>();

    PalmFan(ThuyLei boss) {
        this.boss = boss;
    }

    /** Sends one out from his hands along the heading, opening half an angle either side. */
    void start(Vec3 heading, double half, double range, float damage, double ground) {
        // The fan runs along the ground even when he strikes from the air
        Vec3 origin = new Vec3(this.boss.getX() + heading.x * 0.6, ground, this.boss.getZ() + heading.z * 0.6);
        this.waves.add(new Wave(origin, heading, half, range, damage));
    }

    void stop() {
        this.waves.clear();
    }

    void tick() {
        if (this.waves.isEmpty() || !(this.boss.level() instanceof ServerLevel level)) {
            this.waves.clear();
            return;
        }
        Iterator<Wave> each = this.waves.iterator();
        while (each.hasNext()) {
            Wave wave = each.next();
            wave.radius += SPEED;
            if (wave.radius > wave.range) {
                each.remove();
                continue;
            }
            this.show(level, wave);
            this.hit(level, wave);
        }
    }

    /** The front of the fan: a thick arc of crimson with embers and smoke trailing behind it. */
    private void show(ServerLevel level, Wave wave) {
        int rays = Math.min(wave.blocked.length, Math.max(5, (int) (wave.half * 2.0 * wave.radius / 0.45)));
        for (int i = 0; i < rays; i++) {
            double angle = rays == 1 ? 0.0 : -wave.half + 2.0 * wave.half * i / (rays - 1);
            Vec3 along = this.turned(wave.heading, angle);
            Vec3 at = wave.origin.add(along.scale(wave.radius));
            int slot = (int) Math.round((angle + wave.half) / (2.0 * wave.half) * (wave.blocked.length - 1));
            if (wave.blocked[slot] || !this.open(level, at.add(0.0, 0.9, 0.0))) {
                wave.blocked[slot] = true;
                continue;
            }
            // Brightest and highest along the middle, a lick of flame at the edges
            double centre = 1.0 - Math.abs(angle) / Math.max(wave.half, 0.01);
            for (double h = 0.2; h <= 1.4; h += 0.3) {
                level.sendParticles(CRIMSON, at.x, wave.origin.y + h, at.z, 1, 0.05, 0.08, 0.05, 0.0);
            }
            if (i % 2 == 0) {
                level.sendParticles(EMBER, at.x - along.x * 0.7, wave.origin.y + 0.8, at.z - along.z * 0.7, 1, 0.1,
                        0.4, 0.1, 0.0);
            }
            if (i % 3 == 0 && centre > 0.4) {
                level.sendParticles(ParticleTypes.FLAME, at.x, wave.origin.y + 0.9, at.z, 1, 0.05, 0.3, 0.05, 0.01);
            }
            if (i % 5 == 0) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, wave.origin.y + 0.5, at.z, 1, 0.05, 0.1, 0.05,
                        0.0);
            }
        }
    }

    private boolean open(ServerLevel level, Vec3 at) {
        return level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty();
    }

    private void hit(ServerLevel level, Wave wave) {
        AABB box = new AABB(wave.origin, wave.origin).inflate(wave.radius + 1.5, 3.0, wave.radius + 1.5);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
                other -> other != this.boss && other.isAlive() && !wave.caught.contains(other))) {
            Vec3 to = new Vec3(victim.getX() - wave.origin.x, 0.0, victim.getZ() - wave.origin.z);
            double out = to.length();
            // The front is passing over them, allowing for how wide they are
            if (Math.abs(out - wave.radius) > SPEED * 0.5 + 0.9 + victim.getBbWidth() * 0.5 || out < 0.01) {
                continue;
            }
            double off = Math.acos(Math.clamp(to.normalize().dot(wave.heading), -1.0, 1.0));
            double slack = Math.atan2(victim.getBbWidth() * 0.5 + 0.2, out);
            AABB body = victim.getBoundingBox();
            boolean inside = off <= wave.half + slack && body.minY <= wave.origin.y + HEIGHT
                    && body.maxY >= wave.origin.y - BELOW;
            if (!inside) {
                continue;
            }
            Vec3 chest = victim.position().add(0.0, victim.getBbHeight() * 0.6, 0.0);
            Vec3 hands = wave.origin.add(0.0, 1.0, 0.0);
            if (level.clip(new ClipContext(hands, chest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    this.boss)).getType() != HitResult.Type.MISS) {
                continue;
            }
            wave.caught.add(victim);
            victim.invulnerableTime = 0;
            if (victim.hurt(this.boss.damageSources().mobAttack(this.boss), wave.damage)) {
                victim.knockback(0.7, -to.x / out, -to.z / out);
                victim.hurtMarked = true;
                level.sendParticles(CRIMSON, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                        victim.getZ(), 24, 0.35, 0.4, 0.35, 0.1);
                level.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                        victim.getZ(), 10, 0.3, 0.4, 0.3, 0.05);
                this.boss.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.3F, 0.7F);
            }
        }
    }

    private Vec3 turned(Vec3 heading, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(heading.x * cos - heading.z * sin, 0.0, heading.x * sin + heading.z * cos);
    }
}
