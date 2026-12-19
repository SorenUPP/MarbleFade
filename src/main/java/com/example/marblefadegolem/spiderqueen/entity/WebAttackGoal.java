package com.example.marblefadegolem.spiderqueen.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Her one move: come within range, rear up, spit web and draw back, still facing the prey. */
class WebAttackGoal extends Goal {
    private enum Step { HUNT, AIM, RETREAT }

    private static final double RANGE = 20.0;
    private static final int AIM_TICKS = 20;
    private static final int RETREAT_TICKS = 25;
    private static final double RETREAT_SPEED = 0.22;
    private static final int REST = 70;
    private static final int FIRST_REST = 30;

    private final SpiderQueen queen;
    private Step step = Step.HUNT;
    private int ticks;
    private int rest = FIRST_REST;
    /** Where the prey was last tick, and so how it is moving: a player's own speed is not known to the server. */
    private LivingEntity watched;
    private Vec3 seenAt = Vec3.ZERO;
    private Vec3 drift = Vec3.ZERO;

    WebAttackGoal(SpiderQueen queen) {
        this.queen = queen;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.queen.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.step = Step.HUNT;
        this.rest = FIRST_REST;
        this.queen.startAiming(0);
        this.queen.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.queen.getTarget();
        if (target == null) {
            return;
        }
        this.face(target);
        this.watch(target);
        switch (this.step) {
            case HUNT -> {
                boolean inReach = this.queen.distanceTo(target) <= RANGE
                        && this.queen.getSensing().hasLineOfSight(target);
                if (!inReach) {
                    this.queen.getNavigation().moveTo(target, 1.0);
                } else {
                    this.queen.getNavigation().stop();
                }
                if (this.rest > 0) {
                    this.rest--;
                } else if (inReach) {
                    this.step = Step.AIM;
                    this.ticks = AIM_TICKS;
                    this.queen.startAiming(AIM_TICKS);
                    this.queen.playSound(SoundEvents.SPIDER_AMBIENT, 2.0F, 0.4F);
                }
            }
            case AIM -> {
                if (--this.ticks <= 0) {
                    this.spit(target);
                    this.step = Step.RETREAT;
                    this.ticks = RETREAT_TICKS;
                }
            }
            case RETREAT -> {
                this.backOff(target);
                if (--this.ticks <= 0) {
                    this.step = Step.HUNT;
                    this.rest = REST;
                }
            }
        }
    }

    private void watch(LivingEntity target) {
        Vec3 moved = target == this.watched ? target.position().subtract(this.seenAt) : Vec3.ZERO;
        // Smoothed, and a teleport is not a walk
        this.drift = moved.lengthSqr() > 1.0 ? Vec3.ZERO : this.drift.scale(0.5).add(moved.x * 0.5, 0.0, moved.z * 0.5);
        this.watched = target;
        this.seenAt = target.position();
    }

    private void face(LivingEntity target) {
        this.queen.getLookControl().setLookAt(target, 30.0F, 30.0F);
        float yaw = (float) (Mth.atan2(target.getZ() - this.queen.getZ(), target.getX() - this.queen.getX())
                * Mth.RAD_TO_DEG) - 90.0F;
        this.queen.setYRot(Mth.approachDegrees(this.queen.getYRot(), yaw, 12.0F));
        this.queen.yBodyRot = this.queen.getYRot();
    }

    private void spit(LivingEntity target) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.queen.yBodyRot);
        Vec3 mouth = this.queen.position().add(forward.scale(1.8)).add(0.0, 0.9, 0.0);
        // At where the prey will be if it holds its course; turning aside still dodges
        Vec3 middle = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        Vec3 then = middle.add(this.drift.scale(middle.distanceTo(mouth) / WebShot.SPEED));
        Vec3 aim = then.subtract(mouth).normalize();
        this.queen.level().addFreshEntity(new WebShot(this.queen, mouth, aim));
        this.queen.playSound(SoundEvents.LLAMA_SPIT, 2.0F, 0.6F);
        this.queen.playSound(SoundEvents.COBWEB_PLACE, 2.0F, 0.8F);
    }

    /** Backwards along the ground, never over a drop. */
    private void backOff(LivingEntity target) {
        this.queen.getNavigation().stop();
        Vec3 away = this.queen.position().subtract(target.position()).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 ahead = away.scale(this.queen.getBbWidth() * 0.5 + 0.4);
        boolean floor = !this.queen.level().noCollision(this.queen,
                this.queen.getBoundingBox().move(ahead.x, -2.0, ahead.z));
        if (this.queen.onGround() && floor) {
            Vec3 motion = this.queen.getDeltaMovement();
            this.queen.setDeltaMovement(away.x * RETREAT_SPEED, motion.y, away.z * RETREAT_SPEED);
        }
    }
}
