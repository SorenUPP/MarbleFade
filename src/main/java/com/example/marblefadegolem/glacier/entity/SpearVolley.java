package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_CANCEL_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_LENGTH;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_RANGE;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_THROW_TICK;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_SPEARS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.MAX_SPEARS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.MORTAR_SPEARS;

/** Ember's ranged attack: picking targets, charging and throwing the cinder spears. */
final class SpearVolley {
    private final GolemBoss boss;

    /** Ticks of climbing before the first turns down. */
    private static final int MORTAR_DIVE_AFTER = 14;
    private static final int MORTAR_STAGGER = 4;

    /** How wide of the target the others may land. */
    private static final double MORTAR_SCATTER = 3.5;

    /**
     * Charge sound timing: each gap is a little shorter than the last, so the build-up gathers speed evenly.
     */
    private static final Set<Integer> LAVA_POP_TICKS = Set.of(5, 14, 22, 29, 36, 42, 47, 52, 56, 60);
    private static final Set<Integer> WHOOSH_TICKS = Set.of(13, 25, 35, 44, 52, 59);
    private static final Set<Integer> HUM_TICKS = Set.of(1, 24, 44);
    private static final int CLIMAX_TICK = 64;

    /** Anyone this close gets Ember's attention before all others, and each of them a spear. */
    private static final double CLOSE_RANGE = 5.0;

    /** 0 when not throwing, counts up on both sides. */
    int castTick;
    int castCooldown;

    /** Who the spears being charged are for. */
    final List<LivingEntity> volley = new ArrayList<>();

    SpearVolley(GolemBoss boss) {
        this.boss = boss;
    }

    boolean isClose(LivingEntity entity) {
        return this.boss.distanceTo(entity) <= CLOSE_RANGE;
    }

    private boolean canThrowAt(LivingEntity entity) {
        return this.boss.canHoldTether(entity) && this.boss.distanceTo(entity) <= CAST_RANGE
                && this.boss.getSensing().hasLineOfSight(entity);
    }

    private List<LivingEntity> playersInSight() {
        List<LivingEntity> players = new ArrayList<>();
        for (Player player : this.boss.level().players()) {
            if (this.canThrowAt(player)) {
                players.add(player);
            }
        }
        return players;
    }

    /**
     * Who the next spears are for. Everyone within CLOSE_RANGE gets one each, then whoever is threatening
     * Ember. With neither,
     * a random one to five of those further off, starting with whoever hit the Glacier.
     *
     * A target that isn't a player, such as a mob set on it.
     */
    List<LivingEntity> pickVolley() {
        List<LivingEntity> players = this.playersInSight();
        List<LivingEntity> close = new ArrayList<>(players.stream().filter(this::isClose)
                .sorted(Comparator.comparingDouble(this.boss::distanceToSqr)).limit(MAX_SPEARS).toList());
        if (!close.isEmpty()) {
            return close;
        }
        List<LivingEntity> threats = new ArrayList<>(this.boss.threats.aggressors.keySet().stream().filter(this::canThrowAt)
                .sorted(Comparator.comparingDouble(this.boss::distanceToSqr)).limit(MAX_SPEARS).toList());
        if (!threats.isEmpty()) {
            return threats;
        }
        int count = 1 + this.boss.getRandom().nextInt(MAX_SPEARS);
        List<LivingEntity> picked = new ArrayList<>();
        if (this.boss.threats.provoker != null && this.canThrowAt(this.boss.threats.provoker)) {
            picked.add(this.boss.threats.provoker);
            players.remove(this.boss.threats.provoker);
        }
        while (picked.size() < count && !players.isEmpty()) {
            picked.add(players.remove(this.boss.getRandom().nextInt(players.size())));
        }
        LivingEntity target = this.boss.getTarget();
        if (picked.isEmpty() && target != null && this.canThrowAt(target)) {
            picked.add(target);
        }
        return picked;
    }

    void aimVolley(List<LivingEntity> targets) {
        this.volley.clear();
        this.volley.addAll(targets);
        this.boss.setSynced(DATA_SPEARS, targets.size());
    }

    /** MarbleFade's follow up to a leap slam: a spear for everyone it threw into the air. */
    void spearTheLaunched(List<LivingEntity> launched) {
        this.aimVolley(launched);
        this.castTick = 1;
        this.boss.level().broadcastEntityEvent(this.boss, CAST_EVENT);
    }

    /**
     * Someone has stepped in close while it was winding up for those further off: deal with them.
     * Nobody left to throw at.
     */
    void tickCast() {
        if (this.castCooldown > 0) {
            this.castCooldown--;
        }
        if (this.castTick == 0) {
            return;
        }
        if (!this.boss.level().isClientSide && this.boss.isAlive() && this.castTick <= CAST_THROW_TICK) {
            this.volley.removeIf(target -> !this.boss.canHoldTether(target));
            if (!this.boss.fightsAsGlacier() && this.castTick % 5 == 0 && this.volley.stream().noneMatch(this::isClose)
                    && this.playersInSight().stream().anyMatch(this::isClose)) {
                this.aimVolley(this.pickVolley());
            }
            if (this.volley.isEmpty()) {
                this.castTick = 0;
                this.boss.level().broadcastEntityEvent(this.boss, CAST_CANCEL_EVENT);
                return;
            }
            if (this.castTick == CAST_THROW_TICK) {
                this.throwVolley();
            } else {
                this.chargeSounds();
            }
        }
        if (++this.castTick > CAST_LENGTH) {
            this.castTick = 0;
        }
    }

    /**
     * The charge is heard as one swell, matching the pose: lava is drawn up as the arm goes back, then
     * bubbles, fireball whooshes and a hum all grow louder, higher and closer together up to the climax.
     *
     * The climax: the spear flares to full power with a deep thump and a ringing tone, which hangs
     * for a moment before the throw.
     */
    private void chargeSounds() {
        int tick = this.castTick;
        float heat = (float) tick / CAST_THROW_TICK;
        if (tick == 1) {
            this.boss.playSound(SoundEvents.BUCKET_FILL_LAVA, 2.0F, 0.6F);
            this.boss.playSound(SoundEvents.BLAZE_SHOOT, 0.6F, 0.5F);
            this.boss.playSound(SoundEvents.LAVA_AMBIENT, 1.2F, 0.8F);
        }
        if (LAVA_POP_TICKS.contains(tick)) {
            this.boss.playSound(SoundEvents.LAVA_POP, 1.2F + heat, 0.6F + heat);
        }
        if (WHOOSH_TICKS.contains(tick)) {
            this.boss.playSound(SoundEvents.BLAZE_SHOOT, 0.4F + heat * 1.6F, 0.5F + heat * 1.2F);
        }
        if (HUM_TICKS.contains(tick)) {
            this.boss.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8F + heat, 0.6F + heat * 1.1F);
        }
        if (tick == CLIMAX_TICK) {
            this.boss.playSound(SoundEvents.FIRECHARGE_USE, 3.0F, 0.5F);
            this.boss.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 1.7F);
            this.boss.playSound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 3.0F, 1.4F);
        }
    }

    /**
     * Dealt round the targets. Each one's first spear is aimed true, the rest land round about.
     * Turning down one after another, so they keep coming.
     */
    private void throwMortar() {
        for (int i = 0; i < MORTAR_SPEARS; i++) {
            LivingEntity target = this.volley.get(i % this.volley.size());
            Vec3 from = this.boss.position().add(GolemBoss.mortarOffset(this.boss.yBodyRot, i));
            CinderBolt bolt = new CinderBolt(this.boss, GolemBoss.mortarAim(this.boss.yBodyRot, i), this.boss.level());
            bolt.setPos(from);
            bolt.lob(target, MORTAR_DIVE_AFTER + i * MORTAR_STAGGER, i < this.volley.size() ? 0.0 : MORTAR_SCATTER);
            this.boss.level().addFreshEntity(bolt);
        }
        this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 3.0F, 0.5F);
        this.boss.playSound(SoundEvents.BLAZE_SHOOT, 3.0F, 0.5F);
    }

    private void throwVolley() {
        if (this.boss.isMortar()) {
            this.throwMortar();
            return;
        }
        for (int i = 0; i < this.volley.size(); i++) {
            LivingEntity target = this.volley.get(i);
            Vec3 from = this.boss.position().add(this.boss.spearPosition(this.boss.yBodyRot, i));
            Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(from).normalize();
            CinderBolt bolt = new CinderBolt(this.boss, aim, this.boss.level());
            bolt.setPos(from);
            bolt.setHomingTarget(target);
            this.boss.level().addFreshEntity(bolt);
        }
        this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 2.0F, 0.6F);
        this.boss.playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 0.5F);
    }

    /** Sparks drawn in from all around to the spear while it charges. */
    void chargeSparks() {
        if (this.castTick == 0 || this.castTick > CAST_THROW_TICK) {
            return;
        }
        Vec3 spear = this.boss.position().add(this.boss.isMortar()
                ? GolemBoss.mortarOffset(this.boss.yBodyRot, MORTAR_SPEARS / 2) : this.boss.spearPosition(this.boss.yBodyRot, 0));
        for (int i = 0; i < 1 + this.castTick / 15; i++) {
            Vec3 from = new Vec3(this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian())
                    .normalize().scale(1.2);
            this.boss.level().addParticle(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), spear.x + from.x, spear.y + from.y,
                    spear.z + from.z, -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
    }
}
