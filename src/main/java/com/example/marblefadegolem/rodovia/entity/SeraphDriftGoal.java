package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Now and then glides to another spot nearby. She is steered straight there, not along a walking path, and picks up
 * and sheds speed gradually.
 */
final class SeraphDriftGoal extends Goal {
    /** One chance in this many, each time the goal is checked. */
    private static final int REST = 40;
    private static final int TRIES = 8;
    /** Blocks a tick. */
    private static final double SPEED = 0.13;
    private static final int GIVE_UP = 200;

    private final Seraph seraph;
    private Vec3 spot = Vec3.ZERO;
    private int ticks;

    SeraphDriftGoal(Seraph seraph) {
        this.seraph = seraph;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (this.seraph.hasFallen()) {
            return false;
        }
        BlockPos home = this.seraph.home();
        // With no one to fight, the one in a tower goes back to its middle and waits there
        if (home != null && this.seraph.getTarget() == null) {
            Vec3 middle = Vec3.atBottomCenterOf(home);
            this.spot = new Vec3(middle.x, this.seraph.hoverHeight(middle), middle.z);
            return this.spot.subtract(this.seraph.position()).horizontalDistance() > 1.0;
        }
        if (this.seraph.getRandom().nextInt(REST) != 0) {
            return false;
        }
        for (int i = 0; i < TRIES; i++) {
            Vec3 at = this.seraph.position().add((this.seraph.getRandom().nextDouble() - 0.5) * 20.0, 1.0,
                    (this.seraph.getRandom().nextDouble() - 0.5) * 20.0);
            Vec3 there = new Vec3(at.x, this.seraph.hoverHeight(at), at.z);
            // Only where she would not be inside anything, not far above or below, and not out of her tower
            if (home != null && there.subtract(Vec3.atBottomCenterOf(home)).horizontalDistance() > Seraph.ROAM) {
                continue;
            }
            if (Math.abs(there.y - this.seraph.getY()) <= 4.0 && this.seraph.level().noCollision(this.seraph,
                    this.seraph.getBoundingBox().move(there.subtract(this.seraph.position())))) {
                this.spot = there;
                return true;
            }
        }
        return false;
    }

    @Override
    public void start() {
        this.ticks = 0;
    }

    @Override
    public boolean canContinueToUse() {
        return !this.seraph.hasFallen() && this.ticks < GIVE_UP && !this.seraph.horizontalCollision
                && this.spot.subtract(this.seraph.position()).horizontalDistance() > 0.5;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.seraph.gliding = false;
    }

    @Override
    public void tick() {
        this.ticks++;
        this.seraph.gliding = true;
        Vec3 to = this.spot.subtract(this.seraph.position()).multiply(1.0, 0.0, 1.0);
        // Ease off over the last two blocks
        double speed = SPEED * Math.min(1.0, 0.25 + to.horizontalDistance() / 2.0);
        Vec3 wanted = to.normalize().scale(speed);
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.setDeltaMovement(Mth.lerp(0.12, motion.x, wanted.x), motion.y,
                Mth.lerp(0.12, motion.z, wanted.z));

        float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F;
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(), yaw, 8.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
    }
}
