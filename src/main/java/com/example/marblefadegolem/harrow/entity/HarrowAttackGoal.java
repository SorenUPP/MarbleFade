package com.example.marblefadegolem.harrow.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Lumbers after the target and starts a move when it is close enough. */
final class HarrowAttackGoal extends Goal {
    /** Stops walking once this near. */
    private static final double CLOSE = 2.4;

    private final ChainedGolem golem;
    private final HarrowAttacks attacks;

    HarrowAttackGoal(ChainedGolem golem, HarrowAttacks attacks) {
        this.golem = golem;
        this.attacks = attacks;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.golem.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.golem.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.golem.getTarget();
        if (target == null || this.golem.getMove() != HarrowAttacks.Move.NONE) {
            return;
        }
        this.golem.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distance = this.golem.distanceTo(target);
        if (distance <= CLOSE) {
            this.golem.getNavigation().stop();
        } else if (this.golem.tickCount % 5 == 0 || this.golem.getNavigation().isDone()) {
            this.golem.getNavigation().moveTo(target, 1.0);
        }
        if (this.golem.hasLineOfSight(target)) {
            this.attacks.attack(distance);
        }
    }
}
