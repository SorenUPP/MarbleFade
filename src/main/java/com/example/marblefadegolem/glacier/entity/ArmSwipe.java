package com.example.marblefadegolem.glacier.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SWIPE_LEFT_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SWIPE_LENGTH;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SWIPE_RIGHT_EVENT;

/** Glacier's one armed swipe, its attack on anyone it hasn't tethered. */
final class ArmSwipe {
    private final GolemBoss boss;
    private static final int SWIPE_HIT_TICK = 8;
    private static final int SWIPE_COOLDOWN = 20;

    /** Share of the normal damage. */
    private static final float SWIPE_DAMAGE = 0.6F;
    private static final double SWIPE_PUSH = 8.0;
    private static final double SWIPE_LIFT = 0.3;

    /** 0 when not swiping, counts up on both sides. */
    int swipeTick;
    private int swipeCooldown;

    /** The arms take turns. */
    boolean swipeLeft;

    @Nullable
    private Entity swipeVictim;

    ArmSwipe(GolemBoss boss) {
        this.boss = boss;
    }

    boolean startSwipe(Entity target) {
        if (this.swipeCooldown > 0 || this.boss.slam.slamTick > 0) {
            return false;
        }
        this.swipeCooldown = SWIPE_COOLDOWN;
        this.swipeTick = 1;
        this.swipeVictim = target;
        this.swipeLeft = !this.swipeLeft;
        this.boss.level().broadcastEntityEvent(this.boss, this.swipeLeft ? SWIPE_LEFT_EVENT : SWIPE_RIGHT_EVENT);
        return true;
    }

    /** Hits the target if it is still in reach: damage, frosted screen and 2 seconds of slowness. */
    private void swipeHit(ServerLevel level) {
        Vec3 ahead = this.boss.position().add(Vec3.directionFromRotation(0.0F, this.boss.yBodyRot).scale(1.6));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, ahead.x, ahead.y + 1.4, ahead.z, 3, 0.7, 0.1, 0.7, 0.0);
        level.sendParticles(ParticleTypes.SNOWFLAKE, ahead.x, ahead.y + 1.4, ahead.z, 30, 0.8, 0.3, 0.8, 0.05);
        this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.6F);
        this.swipeStrike(level);
    }

    /**
     * They got away.
     * Shove them straight back, on top of the normal hit knockback.
     * Send the shove to players.
     * Thaws in 2 seconds.
     */
    private void swipeStrike(ServerLevel level) {
        if (!(this.swipeVictim instanceof LivingEntity victim) || !victim.isAlive()
                || !this.boss.getBoundingBox().inflate(1.5).intersects(victim.getBoundingBox())
                || !this.boss.hasLineOfSight(victim)) {
            return;
        }
        float base = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE) * SWIPE_DAMAGE;
        float damage = base / 2.0F + this.boss.getRandom().nextInt(Math.max(1, (int) base));
        DamageSource source = this.boss.damageSources().mobAttack(this.boss);
        if (victim.hurt(source, damage)) {
            Vec3 away = victim.position().subtract(this.boss.position()).multiply(1.0, 0.0, 1.0).normalize();
            double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            victim.setDeltaMovement(victim.getDeltaMovement().add(away.x * SWIPE_PUSH * strength,
                    SWIPE_LIFT * strength, away.z * SWIPE_PUSH * strength));
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this.boss);
            victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 80));
            this.boss.playSound(SoundEvents.PLAYER_HURT_FREEZE, 1.0F, 1.0F);
            EnchantmentHelper.doPostAttackEffects(level, victim, source);
        }
    }

    void tickSwipe() {
        if (this.swipeCooldown > 0) {
            this.swipeCooldown--;
        }
        if (this.swipeTick == 0) {
            return;
        }
        if (this.swipeTick == SWIPE_HIT_TICK && this.boss.level() instanceof ServerLevel level && this.boss.isAlive()) {
            this.swipeHit(level);
        }
        if (++this.swipeTick > SWIPE_LENGTH) {
            this.swipeTick = 0;
        }
    }
}
