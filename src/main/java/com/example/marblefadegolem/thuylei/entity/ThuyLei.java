package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * Thuy Lei, a shape changer. In his first shape he is a man in a black robe who holds his hands behind his back and
 * fights with nothing but his legs.
 */
public class ThuyLei extends Monster {
    public static final int NO_KICK = 0;
    /** A short way along the ground, one leg out ahead. */
    public static final int SLIDE_KICK = 1;
    /** One leaping kick. */
    public static final int FLYING_KICK = 2;
    /** A hop in that strikes, then a flip back out of reach. */
    public static final int HOP_FLIP = 3;
    /** Four kicks strung together. */
    public static final int COMBO = 4;
    /** Over sideways to one side or the other. */
    public static final int CARTWHEEL_RIGHT = 5;
    public static final int CARTWHEEL_LEFT = 6;
    /** Laid level in the air, spinning. */
    public static final int TORNADO_KICK = 7;
    /** A stamp, a flip and the heel brought down, with a wave from it. */
    public static final int HEEL_SLAM = 8;
    /** A rush in low. If the foot gets under them it goes on into the next. */
    public static final int SKY_DASH = 9;
    /** They are kicked into the air, followed up and slammed back down. */
    public static final int SKY_CHASE = 10;
    /** Entity events that start each on the client, in the order above, and the one for the heel landing. */
    private static final byte FIRST_EVENT = 80;
    private static final byte IMPACT_EVENT = 90;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

    private int kick = NO_KICK;
    private int kickTicks;
    /** Ticks since his heel last landed, on the client. */
    private int impactTicks = 1000;

    public ThuyLei(EntityType<? extends ThuyLei> type, Level level) {
        super(type, level);
        this.xpReward = 60;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new KickGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** How long an attack lasts, in ticks. */
    public static int length(int kick) {
        return switch (kick) {
            case SLIDE_KICK -> 20;
            case FLYING_KICK -> 24;
            case HOP_FLIP -> 32;
            case COMBO -> 36;
            case CARTWHEEL_RIGHT, CARTWHEEL_LEFT -> 16;
            case TORNADO_KICK -> 24;
            case SKY_DASH -> 14;
            case SKY_CHASE -> 56;
            default -> 48;
        };
    }

    /** Server side: begin an attack and tell every client watching. */
    void startKick(int which) {
        this.kick = which;
        this.kickTicks = 0;
        this.level().broadcastEntityEvent(this, (byte) (FIRST_EVENT + which - 1));
    }

    /** Which kick is under way. */
    public int kick() {
        return this.kick;
    }

    /** Ticks into the kick under way. */
    public float kickTicks(float partialTick) {
        return this.kickTicks + partialTick;
    }

    /** Server side: the heel has come down. */
    void impact() {
        this.level().broadcastEntityEvent(this, IMPACT_EVENT);
    }

    public float impactTicks(float partialTick) {
        return this.impactTicks + partialTick;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == IMPACT_EVENT) {
            this.impactTicks = 0;
        } else if (id >= FIRST_EVENT && id < FIRST_EVENT + SKY_CHASE) {
            this.kick = id - FIRST_EVENT + 1;
            // A landing from the last move is not one of this one
            this.impactTicks = 1000;
            this.kickTicks = 0;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.impactTicks = Math.min(this.impactTicks + 1, 1000);
        if (this.kick != NO_KICK && ++this.kickTicks >= length(this.kick)) {
            this.kick = NO_KICK;
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bossEvent.setName(this.getDisplayName());
    }

    /** His own leaps never hurt him. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }
}
