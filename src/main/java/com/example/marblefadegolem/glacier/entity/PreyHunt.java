package com.example.marblefadegolem.glacier.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.HUNT_ATTACKS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.LEAP_NONE;

/** MarbleFade's hunt: one enemy at a time, a few attacks on each. */
final class PreyHunt {
    private final GolemBoss boss;

    /** MarbleFade's hunt: one enemy at a time, a few attacks on each. */
    private static final double HUNT_RANGE = 100.0;

    /** Give up on someone it can't get an attack onto. */
    private static final int HUNT_PATIENCE = 300;

    @Nullable
    LivingEntity huntTarget;
    int huntAttacks;
    int huntIdleTicks;

    /** Whether the next attack on the hunted one is a leap or a slam. */
    boolean nextJump;

    /** Mobs noticed as enemies, remembered. */
    private final Set<LivingEntity> foes = new HashSet<>();

    PreyHunt(GolemBoss boss) {
        this.boss = boss;
    }

    /**
     * The closest player, or mob that is after it or has hurt it, other than the one to leave alone.
     * Falls back to that one if there is nobody else.
     */
    @Nullable
    private LivingEntity findPrey(@Nullable LivingEntity leave) {
        this.foes.addAll(this.boss.level().getEntitiesOfClass(Mob.class, this.boss.getBoundingBox().inflate(HUNT_RANGE),
                mob -> !(mob instanceof GolemBoss) && (mob.getTarget() == this.boss || mob == this.boss.getLastHurtByMob())));
        this.foes.removeIf(e -> !e.isAlive() || e.isRemoved());
        List<LivingEntity> prey = this.preyWithin(HUNT_RANGE);
        return prey.stream().filter(e -> e != leave).min(Comparator.comparingDouble(this.boss::distanceToSqr))
                .orElse(prey.contains(leave) ? leave : null);
    }

    /** Players, and remembered foes, no further off than this. */
    List<LivingEntity> preyWithin(double range) {
        List<LivingEntity> prey = new ArrayList<>(this.boss.level().players());
        prey.addAll(this.foes);
        prey.removeIf(e -> !this.boss.canHoldTether(e) || this.boss.distanceTo(e) > range);
        return prey;
    }

    /**
     * So it can path after someone that far off.
     * Move on only between attacks, never halfway through one.
     */
    void updateHunt() {
        AttributeInstance range = this.boss.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null && range.getBaseValue() < HUNT_RANGE) {
            range.setBaseValue(HUNT_RANGE);
        }
        boolean lost = this.huntTarget != null
                && (!this.boss.canHoldTether(this.huntTarget) || this.boss.distanceTo(this.huntTarget) > HUNT_RANGE);
        boolean done = (this.huntAttacks >= HUNT_ATTACKS || ++this.huntIdleTicks > HUNT_PATIENCE)
                && this.boss.slam.slamTick == 0 && this.boss.getLeapPhase() == LEAP_NONE;
        if (lost || done || this.huntTarget == null && this.boss.tickCount % 10 == 0) {
            this.huntTarget = this.findPrey(done ? this.huntTarget : null);
            this.huntAttacks = 0;
            this.huntIdleTicks = 0;
            this.nextJump = this.huntTarget != null && this.boss.distanceTo(this.huntTarget) > 6.0F;
        }
        this.boss.setTarget(this.huntTarget);
    }
}
