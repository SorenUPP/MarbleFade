package com.example.marblefadegolem.glacier.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

final class BarrageGoal extends Goal {
    static final int BARRAGE_END = BARRAGE_THROW + BARRAGE_SPEARS * BARRAGE_INTERVAL + 10;
    /** About ten blocks. */
    static final double BARRAGE_JUMP_SPEED = 1.38;
    static final double BARRAGE_RANGE = 48.0;
    /** How far off it gets before jumping, to aim on a slant. */
    static final double BARRAGE_DISTANCE = 20.0;
    /** At most, if there's nowhere to go. */
    static final int BARRAGE_RETREAT_TICKS = 70;
    /** 40 seconds. */
    static final int BARRAGE_COOLDOWN = 800;

    private final GolemBoss boss;

    private int tick;
    private int retreatTicks;
    private boolean retreating;
    private List<LivingEntity> targets = List.of();

    BarrageGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        GolemBoss self = this.boss;
        return self.isEnraged() && self.barrageCooldown == 0 && self.slam.slamTick == 0 && self.spears.castTick == 0
                && self.getLeapPhase() == LEAP_NONE && self.onGround()
                && !self.hunt.preyWithin(BARRAGE_RANGE).isEmpty();
    }

    @Override
    public boolean canContinueToUse() {
        return this.tick < BARRAGE_END;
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
        this.tick = 0;
        this.retreatTicks = 0;
        this.retreating = true;
        this.boss.barrageCooldown = BARRAGE_COOLDOWN;
        this.boss.getNavigation().stop();
        this.boss.playSound(SoundEvents.RAVAGER_ROAR, 3.0F, 0.6F);
    }

    @Override
    public void stop() {
        this.boss.setSynced(DATA_BARRAGE, 0);
        this.boss.setSynced(DATA_RUNNING, false);
        this.boss.setNoGravity(false);
        this.boss.hunt.huntIdleTicks = 0;
    }

    /**
     * Tip the star down at them.
     * The stutter: stamping, faster than it can walk.
     * Hang in the air until the last spear is gone.
     */
    @Override
    public void tick() {
        GolemBoss self = this.boss;
        List<LivingEntity> prey = self.hunt.preyWithin(BARRAGE_RANGE);
        prey.sort(Comparator.comparingDouble(self::distanceToSqr));
        if (this.retreating) {
            this.retreat(prey);
            return;
        }
        self.setSynced(DATA_BARRAGE, ++this.tick);
        if (!prey.isEmpty()) {
            this.targets = prey;
            LivingEntity nearest = prey.get(0);
            float yaw = (float) (Mth.atan2(nearest.getZ() - self.getZ(), nearest.getX() - self.getX())
                    * Mth.RAD_TO_DEG) - 90.0F;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
            self.yHeadRot = yaw;
            Vec3 aim = nearest.getBoundingBox().getCenter().subtract(self.position().add(barrageHub(yaw)));
            float pitch = (float) (Mth.atan2(-aim.y, aim.horizontalDistance()) * Mth.RAD_TO_DEG);
            self.setSynced(DATA_BARRAGE_PITCH, Mth.clamp(pitch, 20.0F, 80.0F));
        }

        if (this.tick < BARRAGE_JUMP) {
            if (this.tick % 4 == 0) {
                self.playSound(SoundEvents.RAVAGER_STEP, 2.0F, 0.6F + this.tick * 0.02F);
                self.playSound(SoundEvents.LAVA_POP, 2.0F, 0.6F + this.tick * 0.03F);
            }
        } else if (this.tick == BARRAGE_JUMP) {
            self.setDeltaMovement(0.0, BARRAGE_JUMP_SPEED, 0.0);
            self.hasImpulse = true;
            self.playSound(SoundEvents.GHAST_SCREAM, 5.0F, 0.6F);
        } else if (this.tick < BARRAGE_CHARGE) {
            Vec3 drift = this.drift(prey);
            self.setDeltaMovement(drift.x, self.getDeltaMovement().y, drift.z);
        } else {
            self.setNoGravity(true);
            self.setDeltaMovement(this.drift(prey));
            this.chargeAndLoose();
        }
    }

    /** Sprints away from the nearest enemy until there's room to aim down on a slant. */
    private void retreat(List<LivingEntity> prey) {
        GolemBoss self = this.boss;
        if (prey.isEmpty() || ++this.retreatTicks >= BARRAGE_RETREAT_TICKS
                || horizontalDistance(prey.get(0)) >= BARRAGE_DISTANCE) {
            this.retreating = false;
            self.getNavigation().stop();
            self.setSynced(DATA_RUNNING, false);
            return;
        }
        self.setSynced(DATA_RUNNING, true);
        if (this.retreatTicks % 4 == 0) {
            self.playSound(SoundEvents.RAVAGER_STEP, 1.5F, 0.8F);
        }
        if (this.retreatTicks % 10 == 1 || self.getNavigation().isDone()) {
            Vec3 to = DefaultRandomPos.getPosAway(self, 16, 7, prey.get(0).position());
            if (to != null) {
                self.getNavigation().moveTo(to.x, to.y, to.z, 2.2);
            }
        }
    }

    /** Backing off through the air if an enemy gets in under it. */
    private Vec3 drift(List<LivingEntity> prey) {
        if (prey.isEmpty() || horizontalDistance(prey.get(0)) >= BARRAGE_DISTANCE - 2.0) {
            return Vec3.ZERO;
        }
        Vec3 away = this.boss.position().subtract(prey.get(0).position()).multiply(1.0, 0.0, 1.0);
        away = away.lengthSqr() < 0.01
                ? Vec3.directionFromRotation(0.0F, this.boss.getYRot() + 180.0F) : away.normalize();
        return away.scale(0.35);
    }

    private double horizontalDistance(LivingEntity other) {
        return Math.hypot(other.getX() - this.boss.getX(), other.getZ() - this.boss.getZ());
    }

    /**
     * Whooshes closing in on each other as it builds.
     * Dragon roars: as it starts, halfway, and just before the spears go.
     * An enchanting hum and chimes all the while, climbing in pitch.
     * A heartbeat, quickening as the dark closes in.
     */
    private void chargeAndLoose() {
        GolemBoss self = this.boss;
        if (this.tick < BARRAGE_THROW) {
            float heat = (float) (this.tick - BARRAGE_CHARGE) / (BARRAGE_THROW - BARRAGE_CHARGE);
            if (this.tick % Math.max(3, 14 - (int) (heat * 12)) == 0) {
                self.playSound(SoundEvents.BLAZE_SHOOT, 1.0F + heat * 2.0F, 0.5F + heat * 1.3F);
                self.playSound(SoundEvents.LAVA_POP, 2.0F, 0.6F + heat);
            }
            if (this.tick == BARRAGE_CHARGE || this.tick == BARRAGE_CHARGE + 45) {
                self.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5.0F, this.tick == BARRAGE_CHARGE ? 0.7F : 0.9F);
            }
            if ((this.tick - BARRAGE_CHARGE) % 12 == 0) {
                self.playSound(SoundEvents.ENCHANTMENT_TABLE_USE, 4.0F, 0.6F + heat * 1.0F);
            }
            if (this.tick % 6 == 0) {
                self.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 4.0F, 0.6F + heat * 1.2F);
            }
            if (this.tick % Math.max(8, 24 - (int) (heat * 16)) == 0) {
                self.playSound(SoundEvents.WARDEN_HEARTBEAT, 4.0F, 0.8F + heat * 0.4F);
            }
            if (this.tick == BARRAGE_THROW - 8) {
                self.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5.0F, 1.2F);
                self.playSound(SoundEvents.FIRECHARGE_USE, 4.0F, 0.5F);
                self.playSound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 4.0F, 1.4F);
            }
            return;
        }
        int index = (this.tick - BARRAGE_THROW) / BARRAGE_INTERVAL;
        if ((this.tick - BARRAGE_THROW) % BARRAGE_INTERVAL != 0 || index >= BARRAGE_SPEARS) {
            return;
        }
        List<LivingEntity> alive = this.targets.stream().filter(self::canHoldTether).toList();
        if (!alive.isEmpty()) {
            self.barrage.rainSpear(index, alive);
        }
    }
}
