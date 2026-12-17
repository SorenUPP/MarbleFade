package com.example.marblefadegolem.glacier.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

/** With more than one enemy around: run back from them, leap, and slam down among them. */
final class LeapSlamGoal extends Goal {
    static final int LEAP_COOLDOWN = 60;
    /** The run back and leap into a crowd. */
    static final int GROUP_LEAP_COOLDOWN = 200;
    static final int LEAP_MIN_ENEMIES = 2;
    /** How far it runs back before jumping. */
    static final double LEAP_BACK_OFF = 9.0;
    static final double LEAP_MAX_DISTANCE = 22.0;
    /** At most. */
    static final int LEAP_SPRINT_TICKS = 30;
    /** Upwards, peaks around six blocks. */
    static final double LEAP_JUMP_SPEED = 1.1;
    /** How long that jump lasts on flat ground. */
    static final int LEAP_AIR_TICKS = 25;

    private final GolemBoss boss;

    private int ticks;
    private Vec3 retreat = Vec3.ZERO;
    /** Middle of the crowd. */
    private Vec3 aim = Vec3.ZERO;
    /** Sideways speed while in the air. */
    private Vec3 flight = Vec3.ZERO;
    private boolean atCrowd;

    LeapSlamGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        GolemBoss self = this.boss;
        return self.isEnraged() && self.hunt.huntTarget != null && self.leapCooldown == 0 && self.slam.slamTick == 0
                && self.spears.castTick == 0
                && self.hunt.huntAttacks < HUNT_ATTACKS && self.onGround() && self.distanceTo(self.hunt.huntTarget) <= LEAP_MAX_DISTANCE
                && (self.hunt.nextJump || this.crowded());
    }

    @Override
    public boolean canContinueToUse() {
        return this.boss.getLeapPhase() != LEAP_NONE;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private boolean crowded() {
        return this.boss.groupLeapCooldown == 0
                && this.boss.leapEnemies().size() >= LEAP_MIN_ENEMIES;
    }

    /**
     * Already a good way off: no run up needed.
     */
    @Override
    public void start() {
        GolemBoss self = this.boss;
        this.ticks = 0;
        this.atCrowd = this.crowded();
        this.aim = this.atCrowd ? middle(self.leapEnemies()) : self.hunt.huntTarget.position();
        self.leapCooldown = LEAP_COOLDOWN;
        if (!this.atCrowd && self.distanceTo(self.hunt.huntTarget) > 6.0F) {
            this.jump();
            return;
        }
        if (this.atCrowd) {
            self.groupLeapCooldown = GROUP_LEAP_COOLDOWN;
        }
        Vec3 away = self.position().subtract(this.aim).multiply(1.0, 0.0, 1.0);
        away = away.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0.0F, self.getYRot() + 180.0F) : away.normalize();
        this.retreat = self.position().add(away.scale(LEAP_BACK_OFF));
        self.setSynced(DATA_LEAP, LEAP_SPRINT);
        self.playSound(SoundEvents.RAVAGER_ROAR, 2.0F, 0.8F);
        self.getNavigation().moveTo(this.retreat.x, this.retreat.y, this.retreat.z, 2.2);
    }

    @Override
    public void stop() {
        this.boss.setSynced(DATA_LEAP, LEAP_NONE);
    }

    /**
     * Jump once far enough back, out of path, or out of time.
     */
    @Override
    public void tick() {
        GolemBoss self = this.boss;
        this.ticks++;
        List<LivingEntity> enemies = self.leapEnemies();
        if (self.getLeapPhase() == LEAP_SPRINT) {
            if (this.atCrowd && !enemies.isEmpty()) {
                this.aim = middle(enemies);
            } else if (!this.atCrowd && self.hunt.huntTarget != null) {
                this.aim = self.hunt.huntTarget.position();
            }
            if (this.ticks % 4 == 0) {
                self.playSound(SoundEvents.RAVAGER_STEP, 1.5F, 0.8F);
            }
            if (this.ticks >= LEAP_SPRINT_TICKS || this.ticks > 5 && self.getNavigation().isDone()) {
                this.jump();
            }
            return;
        }
        self.setDeltaMovement(this.flight.x, self.getDeltaMovement().y, this.flight.z);
        if (this.ticks > 5 && (self.onGround() || self.isInWater()) || this.ticks > 80) {
            this.land();
        }
    }

    /**
     * The slam hits a little ahead of the feet, so land that much short.
     */
    private void jump() {
        GolemBoss self = this.boss;
        self.getNavigation().stop();
        Vec3 to = this.aim.subtract(self.position()).multiply(1.0, 0.0, 1.0);
        double distance = Mth.clamp(to.length() - 1.5, 0.0, LEAP_MAX_DISTANCE);
        this.flight = to.normalize().scale(distance / LEAP_AIR_TICKS);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.yHeadRot = yaw;
        this.ticks = 0;
        self.setSynced(DATA_LEAP, LEAP_AIR);
        self.setDeltaMovement(this.flight.x, LEAP_JUMP_SPEED, this.flight.z);
        self.hasImpulse = true;
        self.playSound(SoundEvents.BLAZE_SHOOT, 2.0F, 0.5F);
        self.playSound(SoundEvents.GHAST_SCREAM, 4.0F, 0.6F);
    }

    private void land() {
        GolemBoss self = this.boss;
        self.setDeltaMovement(Vec3.ZERO);
        self.setSynced(DATA_LEAP, LEAP_NONE);
        self.slam.slamTick = SLAM_IMPACT_TICK - LEAP_SWING_TICKS;
        self.slam.leapSlam = true;
        self.slam.slamCooldown = SLAM_COOLDOWN;
        self.slam.markedSlam = false;
        self.level().broadcastEntityEvent(self, LEAP_LAND_EVENT);
    }

    private Vec3 middle(List<LivingEntity> enemies) {
        Vec3 sum = Vec3.ZERO;
        for (LivingEntity enemy : enemies) {
            sum = sum.add(enemy.position());
        }
        return enemies.isEmpty() ? this.boss.position() : sum.scale(1.0 / enemies.size());
    }
}
