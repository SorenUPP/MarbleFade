package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * His leap into the dragon: up off the ground, out of the burst as the serpent, round and down onto the spot, and back
 * into a man where it struck. The spot follows its mark until a moment before the dive, so it can be run from.
 */
class DragonDive {
    /** The tick of the leap on which he changes, and the one on which he lands. */
    static final int CHANGE = 9;
    static final int LANDING = CHANGE + DragonPath.IMPACT;
    private static final double REACH = 5.0;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.55F, 0.03F, 0.05F), 2.0F);
    private static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.03F), 2.0F);

    private final ThuyLei boss;
    private ThuyLeiDragon dragon;
    private Vec3 strike;

    DragonDive(ThuyLei boss) {
        this.boss = boss;
    }

    /** One tick of the move. Says when the heel of it has just landed, so that a wave can be sent out. */
    boolean tick(int tick, float damage) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return false;
        }
        LivingEntity target = this.boss.getTarget();
        if (tick == 2) {
            this.boss.setDeltaMovement(0.0, 1.0, 0.0);
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.5F, 0.5F);
        } else if (tick == CHANGE) {
            this.change(level, target);
        } else if (tick > CHANGE && tick < LANDING && this.dragon != null) {
            this.boss.setDeltaMovement(Vec3.ZERO);
            int age = tick - CHANGE;
            if (age < DragonPath.LOCK && target != null && target.isAlive()) {
                this.strike = target.position();
                this.dragon.aim(this.strike);
            }
            if (age >= DragonPath.LOCK) {
                this.warn(level);
            }
            if (age == DragonPath.LOCK) {
                this.sound(SoundEvents.ENDER_DRAGON_GROWL, 2.0F, 1.3F);
            }
        } else if (tick == LANDING && this.dragon != null) {
            this.land(level, damage);
            return true;
        }
        return false;
    }

    private void change(ServerLevel level, LivingEntity target) {
        Vec3 burst = this.boss.position().add(0.0, 1.0, 0.0);
        this.strike = target != null ? target.position() : this.boss.position();
        ThuyLeiDragon shape = ThuyLeiRegistry.THUY_LEI_DRAGON.get().create(level);
        if (shape == null) {
            return;
        }
        shape.set(this.boss, burst, this.strike);
        this.boss.setDragon(true);
        level.addFreshEntity(shape);
        this.dragon = shape;
        this.burst(level, burst);
        this.sound(SoundEvents.ENDER_DRAGON_GROWL, 2.0F, 0.8F);
    }

    private void land(ServerLevel level, float damage) {
        Vec3 at = this.strike;
        this.boss.teleportTo(at.x, at.y, at.z);
        this.boss.setDragon(false);
        this.burst(level, at.add(0.0, 1.0, 0.0));
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.2, at.z, 30, 1.5, 0.1, 1.5, 0.0);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.6F);
        this.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 1.2F);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                this.boss.getBoundingBox().inflate(REACH, 2.0, REACH),
                other -> other != this.boss && other.isAlive() && other.position().distanceTo(at) <= REACH)) {
            victim.invulnerableTime = 0;
            if (victim.hurt(this.boss.damageSources().mobAttack(this.boss), damage * 1.8F)) {
                Vec3 away = victim.position().subtract(at);
                victim.knockback(1.6, -away.x, -away.z);
                victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.7, 0.0));
                victim.hurtMarked = true;
            }
        }
        this.dragon = null;
    }

    /** A closing ring on the ground where it is coming down. */
    private void warn(ServerLevel level) {
        for (int i = 0; i < 24; i++) {
            float angle = Mth.TWO_PI * i / 24;
            level.sendParticles(RED, this.strike.x + Mth.cos(angle) * REACH, this.strike.y + 0.2,
                    this.strike.z + Mth.sin(angle) * REACH, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    private void burst(ServerLevel level, Vec3 at) {
        level.sendParticles(BLACK, at.x, at.y, at.z, 80, 1.0, 1.0, 1.0, 0.1);
        level.sendParticles(RED, at.x, at.y, at.z, 80, 1.3, 1.3, 1.3, 0.1);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 30, 0.8, 0.8, 0.8, 0.05);
    }

    /** Whatever cut it short, he is left a man again. */
    void stop() {
        this.dragon = null;
        if (this.boss.isDragon()) {
            this.boss.setDragon(false);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.boss.playSound(sound, volume, pitch);
    }
}
