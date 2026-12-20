package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
    /** Halfway: the rush and kick upward again, and if it lands, on into the next. */
    public static final int SKY_LASER = 14;
    /** They are held still in the air while his eyes gather, and burned where they hang. */
    public static final int LASER_CHARGE = 15;
    static final float LASER_HEALTH = 0.5F;
    /** Three palm strikes, each sending a wider fan of crimson out. */
    public static final int PALM_FAN = 16;
    /** He only has it once he is down to this share of his health. */
    static final float PALM_HEALTH = 0.2F;
    /** At the same point, he turns on himself and the dragon takes his place. */
    public static final int PHASE_SHIFT = 17;
    /** Once he is worn down: up, into the dragon and down on them. */
    public static final int DRAGON_DIVE = 11;
    /** Nearer the end: the kick upward, and dragons to seize whoever is there and slam them down. */
    public static final int DRAGON_SEIZE = 12;
    static final float SEIZE_HEALTH = 0.4F;
    /** Nearer still: up into the air, and wave after wave of swift dragons. */
    public static final int DRAGON_BARRAGE = 13;
    static final float BARRAGE_HEALTH = 0.3F;
    /** The tick each barrage dragon leaves on: four one by one, a pair together, and four more. */
    public static final int[] VOLLEY = {24, 30, 36, 42, 58, 58, 74, 80, 86, 92};
    /** The share of his health at which the dragon wakes. */
    static final float DRAGON_HEALTH = 0.6F;
    /** Entity events that start each on the client, in the order above, and the one for the heel landing. */
    private static final byte FIRST_EVENT = 80;
    private static final byte IMPACT_EVENT = 100;
    private static final EntityDataAccessor<Boolean> DRAGON =
            SynchedEntityData.defineId(ThuyLei.class, EntityDataSerializers.BOOLEAN);

    /** Marks his boss bar, so that the client draws its own. */
    public static final String BAR = "marblefadegolem:thuy_lei";

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

    private final Set<UUID> attackers = new HashSet<>();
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
            case SKY_LASER -> 14;
            case PALM_FAN -> 72;
            case PHASE_SHIFT -> PhaseShift.LENGTH;
            case LASER_CHARGE -> ThuyLeiSnare.END + 8;
            case DRAGON_DIVE -> DragonDive.LANDING + 20;
            case DRAGON_SEIZE -> 64;
            case DRAGON_BARRAGE -> VOLLEY[VOLLEY.length - 1] + 30;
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
        } else if (id >= FIRST_EVENT && id < FIRST_EVENT + PHASE_SHIFT) {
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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DRAGON, false);
    }

    /** Everyone who has hurt him in this fight, still alive and in reach of his changing. */
    List<LivingEntity> attackers(ServerLevel level) {
        List<LivingEntity> found = new ArrayList<>();
        for (UUID id : this.attackers) {
            if (level.getEntity(id) instanceof LivingEntity who && who.isAlive() && who.distanceTo(this) < 96.0) {
                found.add(who);
            }
        }
        return found;
    }

    /** How far the glow of his change has come, from nothing to one. */
    public float glow(float partialTick) {
        if (this.kick != PHASE_SHIFT) {
            return 0.0F;
        }
        float ticks = this.kickTicks(partialTick);
        return Mth.clamp((ticks - PhaseShift.GLOW) / (PhaseShift.BURST - PhaseShift.GLOW), 0.0F, 1.0F);
    }

    /** Whether he is the dragon just now, and so nowhere to be seen as a man. */
    public boolean isDragon() {
        return this.entityData.get(DRAGON);
    }

    /** Server side. */
    void setDragon(boolean dragon) {
        this.entityData.set(DRAGON, dragon);
        this.setNoGravity(dragon);
    }

    /** While he is the dragon, only blows on the dragon reach him. */
    boolean hurtAsDragon(DamageSource source, float amount) {
        return super.hurt(source, amount);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof LivingEntity attacker && attacker != this) {
            this.attackers.add(attacker.getUUID());
        }
        // Nothing reaches him while he changes
        if (this.kick == PHASE_SHIFT && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (this.isDragon() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean isPickable() {
        return !this.isDragon() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !this.isDragon() && super.isPushable();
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

    /** The name carries the mark, whatever he is called. */
    @Override
    public Component getDisplayName() {
        return super.getDisplayName().copy().withStyle(style -> style.withInsertion(BAR));
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // A save made while he was the dragon would leave him hanging
        this.setNoGravity(false);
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
