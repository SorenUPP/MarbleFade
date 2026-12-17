package com.example.marblefadegolem.glacier.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

final class DashGoal extends Goal {
    /** 5 seconds. */
    static final int GAP_DASH_COOLDOWN = 100;
    static final int DASH_WINDUP = 8;
    /** At most, after winding up. */
    static final int DASH_TICKS = 30;
    static final int DASH_RECOVER = 10;
    static final double DASH_PUSH = 4.0;
    static final double DASH_LIFT = 0.6;

    private final GolemBoss boss;

    private int tick;
    /** Counts up once the dash is over. */
    private int recover;
    private LivingEntity target;

    DashGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        GolemBoss self = this.boss;
        if (!self.isEnraged() || self.slam.slamTick > 0 || self.getLeapPhase() != LEAP_NONE
                || self.getBarrageTick() > 0) {
            return false;
        }
        boolean missed = self.dashTarget != null && self.canHoldTether(self.dashTarget)
                && self.distanceTo(self.dashTarget) <= DASH_RANGE;
        return missed || self.worthDashingTo(self.hunt.huntTarget);
    }

    @Override
    public boolean canContinueToUse() {
        return this.recover <= DASH_RECOVER;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /**
     * Any dash counts.
     */
    @Override
    public void start() {
        GolemBoss self = this.boss;
        this.tick = 0;
        this.recover = 0;
        this.target = self.dashTarget != null && self.canHoldTether(self.dashTarget)
                && self.distanceTo(self.dashTarget) <= DASH_RANGE ? self.dashTarget : self.hunt.huntTarget;
        self.dashTarget = null;
        self.gapDashCooldown = GAP_DASH_COOLDOWN;
        self.getNavigation().stop();
        self.setSynced(DATA_DASH, true);
        self.playSound(SoundEvents.RAVAGER_ROAR, 3.0F, 0.9F);
    }

    @Override
    public void stop() {
        this.boss.setSynced(DATA_DASH, false);
        this.boss.hunt.huntIdleTicks = 0;
    }

    /**
     * Hop over whatever is too tall to step up.
     */
    @Override
    public void tick() {
        GolemBoss self = this.boss;
        this.tick++;
        if (this.recover > 0 || !self.canHoldTether(this.target) || this.tick > DASH_WINDUP + DASH_TICKS) {
            this.halt();
            return;
        }
        Vec3 to = this.target.position().subtract(self.position()).multiply(1.0, 0.0, 1.0);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.yHeadRot = yaw;
        if (this.tick <= DASH_WINDUP) {
            return;
        }
        if (this.tick == DASH_WINDUP + 1) {
            self.playSound(SoundEvents.BLAZE_SHOOT, 3.0F, 0.6F);
            self.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 3.0F, 0.7F);
        }
        if (self.getBoundingBox().inflate(1.0).intersects(this.target.getBoundingBox())) {
            this.strike(to.normalize());
            this.halt();
            return;
        }
        Vec3 step = to.normalize().scale(Math.min(DASH_SPEED, to.length()));
        double up = self.horizontalCollision && self.onGround() ? 0.7 : self.getDeltaMovement().y;
        self.setDeltaMovement(step.x, up, step.z);
    }

    private void halt() {
        this.recover++;
        this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
    }

    /**
     * The one blow: hurts, and sends them flying the way the dash was going.
     *
     * Send the shove to players.
     */
    private void strike(Vec3 way) {
        GolemBoss self = this.boss;
        float damage = (float) self.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (this.target.hurt(self.damageSources().mobAttack(self), damage)) {
            double strength = Math.max(0.0,
                    1.0 - this.target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            this.target.setDeltaMovement(way.x * DASH_PUSH * strength, DASH_LIFT * strength,
                    way.z * DASH_PUSH * strength);
            this.target.hurtMarked = true;
        }
        self.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 3.0F, 0.6F);
        self.playSound(SoundEvents.MACE_SMASH_GROUND, 2.0F, 0.9F);
        Vec3 at = this.target.getBoundingBox().getCenter();
        ((ServerLevel) self.level()).sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z,
                3, 0.4, 0.4, 0.4, 0.0);
    }
}
