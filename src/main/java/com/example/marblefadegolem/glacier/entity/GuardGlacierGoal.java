package com.example.marblefadegolem.glacier.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

/** Ember's movement and attack: stay close to the Glacier and throw bolts from there. */
final class GuardGlacierGoal extends Goal {
    /** From the start of one charge to the next. */
    static final int CAST_COOLDOWN = 120;
    /** Further than this from Glacier and Ember goes back. */
    static final double GUARD_DISTANCE = 5.0;
    static final double RETREAT_RANGE = 10.0;

    private final GolemBoss boss;

    @Nullable
    private GolemBoss glacier;
    private int searchDelay;

    GuardGlacierGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private void findGlacier() {
        if (--this.searchDelay > 0 && (this.glacier == null || this.glacier.isAlive())) {
            return;
        }
        this.searchDelay = 20;
        GolemBoss self = this.boss;
        this.glacier = self.level().getEntitiesOfClass(GolemBoss.class,
                        self.getBoundingBox().inflate(GUARD_SEARCH), e -> e.isGlacier() && e.isAlive())
                .stream().min(Comparator.comparingDouble(self::distanceToSqr)).orElse(null);
    }

    /**
     * MarbleFade hunts instead.
     */
    @Override
    public boolean canUse() {
        if (this.boss.isEnraged()) {
            return false;
        }
        this.findGlacier();
        return this.boss.getTarget() != null
                || this.glacier != null && this.boss.distanceTo(this.glacier) > GUARD_DISTANCE;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.boss.getNavigation().stop();
    }

    /**
     * Back away from them, still facing them, charging as it goes.
     * Plants its feet to charge and throw.
     * A bit faster, to keep up.
     * Alone: get a clear shot, but keep away.
     * Turn the body too, so the throw goes out in front.
     */
    @Override
    public void tick() {
        this.findGlacier();
        GolemBoss self = this.boss;
        LivingEntity target = self.getTarget();
        boolean sees = target != null && self.getSensing().hasLineOfSight(target);

        LivingEntity threat = self.threats.nearestAggressor();
        if (threat != null && self.distanceTo(threat) < RETREAT_RANGE) {
            self.getNavigation().stop();
            float yaw = (float) (Mth.atan2(threat.getZ() - self.getZ(), threat.getX() - self.getX())
                    * Mth.RAD_TO_DEG) - 90.0F;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
            if (self.canStepBack()) {
                ((BackpedalControl) self.getMoveControl()).backpedal(0.9);
            }
        } else if (self.spears.castTick > 0) {
            self.getNavigation().stop();
        } else if (this.glacier != null) {
            if (self.distanceTo(this.glacier) > GUARD_DISTANCE) {
                self.getNavigation().moveTo(this.glacier, 1.2);
            } else {
                self.getNavigation().stop();
            }
        } else if (target != null && (!sees || self.distanceTo(target) > CAST_RANGE * 0.6)) {
            self.getNavigation().moveTo(target, 1.0);
        } else {
            self.getNavigation().stop();
        }

        if (target == null) {
            return;
        }
        self.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (self.getNavigation().isDone()) {
            float yaw = (float) (Mth.atan2(target.getZ() - self.getZ(), target.getX() - self.getX())
                    * Mth.RAD_TO_DEG) - 90.0F;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
        }
        if (self.spears.castCooldown == 0) {
            List<LivingEntity> targets = self.spears.pickVolley();
            if (!targets.isEmpty()) {
                self.spears.aimVolley(targets);
                self.spears.castCooldown = CAST_COOLDOWN;
                self.spears.castTick = 1;
                self.level().broadcastEntityEvent(self, CAST_EVENT);
            }
        }
    }
}
