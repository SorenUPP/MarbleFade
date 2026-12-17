package com.example.marblefadegolem.glacier.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.*;

/** MarbleFade on the ground: run the hunted one down and slam them. Leaps are LeapSlamGoal's. */
final class HuntGoal extends Goal {
    static final double HUNT_SPRINT_BEYOND = 8.0;

    private final GolemBoss boss;

    HuntGoal(GolemBoss boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.boss.isEnraged() && this.boss.hunt.huntTarget != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.boss.getNavigation().stop();
        this.boss.setSynced(DATA_RUNNING, false);
    }

    /**
     * Feet planted, turned towards the one the first spear is for.
     */
    @Override
    public void tick() {
        GolemBoss self = this.boss;
        LivingEntity prey = self.hunt.huntTarget;
        if (self.spears.castTick > 0 && self.slam.slamTick == 0 && !self.spears.volley.isEmpty()) {
            LivingEntity mark = self.spears.volley.get(0);
            self.getNavigation().stop();
            self.setSynced(DATA_RUNNING, false);
            self.getLookControl().setLookAt(mark, 30.0F, 80.0F);
            float yaw = (float) (Mth.atan2(mark.getZ() - self.getZ(), mark.getX() - self.getX())
                    * Mth.RAD_TO_DEG) - 90.0F;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
            return;
        }
        if (prey == null || self.slam.slamTick > 0 || self.spears.castTick > 0) {
            self.getNavigation().stop();
            self.setSynced(DATA_RUNNING, false);
            return;
        }
        self.getLookControl().setLookAt(prey, 30.0F, 30.0F);
        boolean inReach = self.isWithinMeleeAttackRange(prey);
        boolean running = !inReach && self.distanceTo(prey) > HUNT_SPRINT_BEYOND;
        self.setSynced(DATA_RUNNING, running);
        if (!inReach) {
            if (self.tickCount % 5 == 0 || self.getNavigation().isDone()) {
                self.getNavigation().moveTo(prey, running ? 2.0 : 1.3);
            }
            if (running && self.tickCount % 4 == 0) {
                self.playSound(SoundEvents.RAVAGER_STEP, 1.5F, 0.8F);
            }
            return;
        }
        self.getNavigation().stop();
        float yaw = (float) (Mth.atan2(prey.getZ() - self.getZ(), prey.getX() - self.getX())
                * Mth.RAD_TO_DEG) - 90.0F;
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        if (!self.hunt.nextJump && self.hunt.huntAttacks < HUNT_ATTACKS) {
            self.slam.startSlam();
        }
    }
}
