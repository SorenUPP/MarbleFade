package com.example.marblefadegolem.glacier.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

/** Dash in, stomp, swing round sideways, stomp again. */
final class StompGoal extends Goal {
    /** The second one skips this much of the charge. */
    static final int STOMP_SECOND_START = 12;
    /** Ticks held after each landing. */
    static final int STOMP_AFTER = 8;
    /** At most. */
    static final int STOMP_DASH_TICKS = 20;
    /** At most. */
    static final int STOMP_SIDE_TICKS = 12;
    /** Before the first dash. */
    static final int STOMP_WINDUP = 8;
    static final double STOMP_MAX_RANGE = 20.0;

    private final GolemBoss boss;

    private static final int LUNGE = 0;
    private static final int FIRST = 1;
    private static final int SIDE = 2;
    private static final int SECOND = 3;
    private int step;
    private int tick;
    private boolean done;
    /** Where the sideways dash is heading. */
    private Vec3 side = Vec3.ZERO;

    StompGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        GolemBoss self = this.boss;
        LivingEntity target = self.getTarget();
        return self.isGlacier() && !self.isEnraged() && self.getTransformTicks() == 0 && self.stompCooldown == 0
                && self.slam.slamTick == 0 && self.swipe.swipeTick == 0 && !self.tether.marked && self.onGround()
                && target != null && self.canHoldTether(target) && self.distanceTo(target) <= STOMP_MAX_RANGE
                && self.hasLineOfSight(target);
    }

    @Override
    public boolean canContinueToUse() {
        return !this.done && !this.boss.isEnraged() && this.boss.getTransformTicks() == 0;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.step = LUNGE;
        this.tick = 0;
        this.done = false;
        this.boss.stompCooldown = STOMP_COOLDOWN;
        this.boss.getNavigation().stop();
        this.boss.setSynced(DATA_DASH, true);
        this.boss.playSound(SoundEvents.RAVAGER_ROAR, 2.5F, 0.7F);
    }

    @Override
    public void stop() {
        this.boss.setSynced(DATA_STOMP, 0);
        this.boss.setSynced(DATA_DASH, false);
    }

    @Override
    public void tick() {
        GolemBoss self = this.boss;
        LivingEntity target = self.getTarget();
        Vec3 to = target == null ? Vec3.ZERO : flat(target.position().subtract(self.position()));
        if (to.lengthSqr() > 0.01) {
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
            self.yHeadRot = yaw;
        }
        this.tick++;
        if (this.step == LUNGE) {
            if (this.tick == STOMP_WINDUP) {
                self.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 3.0F, 0.7F);
            }
            if (this.tick <= STOMP_WINDUP) {
                return;
            }
            if (target == null || to.length() < 3.0 || this.tick > STOMP_WINDUP + STOMP_DASH_TICKS) {
                this.plant(FIRST, 0);
            } else {
                this.dashAlong(to);
            }
        } else if (this.step == SIDE) {
            Vec3 way = flat(this.side.subtract(self.position()));
            if (way.length() < 1.0 || this.tick > STOMP_SIDE_TICKS) {
                this.plant(SECOND, STOMP_SECOND_START);
            } else {
                this.dashAlong(way);
            }
        } else {
            self.setSynced(DATA_STOMP, this.tick);
            if (this.tick == STOMP_IMPACT) {
                self.stomp.stompImpact((ServerLevel) self.level());
            } else if (this.tick >= STOMP_IMPACT + STOMP_AFTER) {
                if (this.step == SECOND || target == null) {
                    this.done = true;
                    return;
                }
                this.swingRound(target, to);
            }
        }
    }

    private static Vec3 flat(Vec3 v) {
        return v.multiply(1.0, 0.0, 1.0);
    }

    private void dashAlong(Vec3 way) {
        GolemBoss self = this.boss;
        Vec3 move = way.normalize().scale(Math.min(DASH_SPEED, way.length()));
        double up = self.horizontalCollision && self.onGround() ? 0.7 : self.getDeltaMovement().y;
        self.setDeltaMovement(move.x, up, move.z);
    }

    /** Stops dead and draws the leg up. */
    private void plant(int next, int from) {
        GolemBoss self = this.boss;
        self.setDeltaMovement(0.0, self.getDeltaMovement().y, 0.0);
        self.setSynced(DATA_DASH, false);
        this.step = next;
        this.tick = from;
        self.setSynced(DATA_STOMP, Math.max(1, from));
        self.playSound(SoundEvents.PLAYER_HURT_FREEZE, 2.0F, 0.5F);
    }

    /** Off to one side of the target or the other, a quarter of the way round them. */
    private void swingRound(LivingEntity target, Vec3 to) {
        GolemBoss self = this.boss;
        Vec3 ahead = to.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0.0F, self.getYRot()) : to.normalize();
        Vec3 across = new Vec3(-ahead.z, 0.0, ahead.x).scale(self.getRandom().nextBoolean() ? 3.5 : -3.5);
        this.side = target.position().add(across);
        this.step = SIDE;
        this.tick = 0;
        self.setSynced(DATA_STOMP, 0);
        self.setSynced(DATA_DASH, true);
        self.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 3.0F, 0.9F);
    }
}
