package com.example.marblefadegolem.glacier.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_RANGE;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.GUARD_SEARCH;

/** Who the twins go after, and how they come to each other's aid. */
final class Targeting {
    private final GolemBoss boss;

    /**
     * Ember stays on whoever hit Glacier until they are further off than this and someone else is inside it.
     */
    private static final double NEAR_RANGE = 16.0;

    /** Ember's aggro area: who counts as a threat, and when it backs away from them. */
    private static final double AGGRO_RANGE = 16.0;

    /** Ticks since their last hit or threat. */
    private static final int AGGRO_MEMORY = 200;

    /** Ember only: who it is punishing for hitting Glacier. */
    @Nullable
    LivingEntity provoker;

    /** Ember: threat to when last seen. */
    final Map<LivingEntity, Integer> aggressors = new HashMap<>();

    /** Glacier: who it is going after for hitting Ember. */
    @Nullable
    private LivingEntity embersAttacker;
    private int embersAttackerUntil;

    /** Glacier: which of Ember's spear targets it is chasing. */
    @Nullable
    private LivingEntity embersLock;

    Targeting(GolemBoss boss) {
        this.boss = boss;
    }

    /** Glacier: set the Ember on whoever just hit it. */
    void callForHelp(@Nullable Entity attacker) {
        if (this.boss.isGlacier() && !this.boss.level().isClientSide && attacker instanceof LivingEntity living
                && !(living instanceof GolemBoss) && this.boss.canHoldTether(living)) {
            this.boss.level().getEntitiesOfClass(GolemBoss.class, this.boss.getBoundingBox().inflate(GUARD_SEARCH),
                    e -> !e.isGlacier() && e.isAlive() && !e.isEnraged()).forEach(ember -> ember.threats.avenge(living));
        }
    }

    /**
     * Ember: take up the hitter and start charging at once. Later hitters don't pull it off the first.
     *
     * A charge already under way turns to them.
     */
    private void avenge(LivingEntity attacker) {
        if (this.provoker != null && this.boss.canHoldTether(this.provoker)) {
            return;
        }
        this.provoker = attacker;
        this.boss.setTarget(attacker);
        if (this.boss.spears.castTick == 0) {
            this.boss.spears.castCooldown = 0;
        } else if (!this.boss.spears.volley.isEmpty() && this.boss.spears.volley.stream().noneMatch(this.boss.spears::isClose)
                && !this.boss.spears.volley.contains(attacker)) {
            this.boss.spears.volley.set(0, attacker);
        }
    }

    /**
     * The nearest of the Ember's spear targets, sticking with the current one while it is still among them.
     */
    @Nullable
    private LivingEntity findEmbersLock() {
        double range = this.boss.getAttributeValue(Attributes.FOLLOW_RANGE);
        List<LivingEntity> locked = this.boss.level().getEntitiesOfClass(GolemBoss.class,
                        this.boss.getBoundingBox().inflate(GUARD_SEARCH), e -> !e.isGlacier() && e.isAlive() && !e.isEnraged())
                .stream().flatMap(ember -> ember.spears.volley.stream())
                .filter(e -> this.boss.canHoldTether(e) && this.boss.distanceTo(e) <= range).toList();
        if (this.embersLock != null && locked.contains(this.embersLock)) {
            return this.embersLock;
        }
        return locked.stream().min(Comparator.comparingDouble(this.boss::distanceToSqr)).orElse(null);
    }

    /**
     * Ember was hit: remember who, and send the Glacier after them.
     *
     * Its own tether holder still comes first.
     */
    void attacked(@Nullable Entity attacker) {
        if (!this.boss.isGlacier() && !this.boss.isEnraged() && !this.boss.level().isClientSide
                && attacker instanceof LivingEntity living
                && !(living instanceof GolemBoss) && this.boss.canHoldTether(living)) {
            this.addAggressor(living);
            for (GolemBoss glacier : this.boss.level().getEntitiesOfClass(GolemBoss.class,
                    this.boss.getBoundingBox().inflate(GUARD_SEARCH), e -> e.isGlacier() && e.isAlive())) {
                glacier.threats.embersAttacker = living;
                glacier.threats.embersAttackerUntil = glacier.tickCount + AGGRO_MEMORY;
            }
        }
    }

    /** A new threat gets a charge straight away. */
    private void addAggressor(LivingEntity threat) {
        if (this.aggressors.put(threat, this.boss.tickCount) == null && this.boss.spears.castTick == 0) {
            this.boss.spears.castCooldown = 0;
        }
    }

    /**
     * Mobs that have Ember as their target and players aiming at it count as threats before they land a hit.
     */
    private void watchForThreats() {
        for (LivingEntity other : this.boss.level().getEntitiesOfClass(LivingEntity.class,
                this.boss.getBoundingBox().inflate(AGGRO_RANGE), e -> e.isAlive() && !(e instanceof GolemBoss))) {
            boolean threat = other instanceof Mob mob && mob.getTarget() == this.boss
                    || other instanceof Player player && this.isAimedAtBy(player);
            if (threat && this.boss.distanceTo(other) <= AGGRO_RANGE && this.boss.canHoldTether(other)) {
                this.addAggressor(other);
            }
        }
        this.aggressors.entrySet().removeIf(entry -> this.boss.tickCount - entry.getValue() > AGGRO_MEMORY
                || !this.boss.canHoldTether(entry.getKey()) || this.boss.distanceTo(entry.getKey()) > CAST_RANGE);
    }

    /** Drawing a bow or trident, or holding a loaded crossbow, while facing Ember. */
    private boolean isAimedAtBy(Player player) {
        ItemStack held = player.isUsingItem() ? player.getUseItem() : player.getMainHandItem();
        UseAnim use = held.getUseAnimation();
        boolean readied = player.isUsingItem()
                && (use == UseAnim.BOW || use == UseAnim.CROSSBOW || use == UseAnim.SPEAR)
                || held.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(held);
        Vec3 toEmber = this.boss.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
        return readied && player.getViewVector(1.0F).dot(toEmber) > 0.97;
    }

    @Nullable
    LivingEntity nearestAggressor() {
        return this.aggressors.keySet().stream().filter(this.boss::canHoldTether)
                .min(Comparator.comparingDouble(this.boss::distanceToSqr)).orElse(null);
    }

    /**
     * Ember goes for whoever it is punishing, otherwise the closest player it can fight.
     *
     * Whoever is on top of it comes first.
     */
    private void chooseTarget() {
        Player nearest = this.boss.level().getNearestPlayer(TargetingConditions.forCombat()
                .range(this.boss.getAttributeValue(Attributes.FOLLOW_RANGE)).ignoreLineOfSight(), this.boss);
        if (nearest != null && this.boss.spears.isClose(nearest)) {
            this.boss.setTarget(nearest);
            return;
        }
        LivingEntity threat = this.nearestAggressor();
        if (threat != null) {
            this.boss.setTarget(threat);
            return;
        }
        if (this.provoker != null) {
            double distance = this.boss.distanceTo(this.provoker);
            boolean gone = !this.boss.canHoldTether(this.provoker)
                    || distance > this.boss.getAttributeValue(Attributes.FOLLOW_RANGE);
            boolean outrun = distance > NEAR_RANGE && nearest != null && nearest != this.provoker
                    && this.boss.distanceTo(nearest) <= NEAR_RANGE;
            if (!gone && !outrun) {
                this.boss.setTarget(this.provoker);
                return;
            }
            this.provoker = null;
        }
        if (nearest != null) {
            this.boss.setTarget(nearest);
        } else if (this.boss.getTarget() instanceof Player) {
            this.boss.setTarget(null);
        }
    }

    /** Server: lets whatever the twins have noticed decide who to go for. */
    void tickTargets() {
        if (this.embersAttacker != null && this.boss.tether.tetherTarget == null) {
            if (this.boss.tickCount > this.embersAttackerUntil || !this.boss.canHoldTether(this.embersAttacker)
                    || this.boss.distanceTo(this.embersAttacker) > this.boss.getAttributeValue(Attributes.FOLLOW_RANGE)) {
                this.embersAttacker = null;
            } else {
                this.boss.setTarget(this.embersAttacker);
            }
        }
        if (this.boss.isGlacier() && !this.boss.tether.marked) {
            if (this.boss.tickCount % 5 == 0 || this.embersLock != null && !this.boss.canHoldTether(this.embersLock)) {
                this.embersLock = this.findEmbersLock();
            }
            if (this.embersLock != null) {
                this.boss.setTarget(this.embersLock);
            }
        }
        if (!this.boss.isGlacier() && !this.boss.isEnraged() && this.boss.tickCount % 5 == 0) {
            this.watchForThreats();
        }
        if (!this.boss.isGlacier() && !this.boss.isEnraged() && this.boss.spears.castTick == 0 && this.boss.tickCount % 5 == 0) {
            this.chooseTarget();
        }
    }
}
