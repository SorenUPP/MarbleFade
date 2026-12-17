package com.example.marblefadegolem.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import org.joml.Vector3f;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.registry.ModEntities;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.marblefadegolem.entity.BarrageFormation.*;

/**
 * Both golem bosses, Glacier and Ember. Creeper walking speed, ricochets arrows,
 * Glacier is the brawler: it swipes with one arm, tethers its top damage dealer with a guardian style
 * eye beam (see {@link #recordDamage}) and slams only the holder.
 * When Ember dies Glacier becomes MarbleFade, which hunts one enemy at a time with slams and leaps.
 * Ember is the guard: it stays by Glacier, throws cinder bolts, ignores all projectiles and
 * withers and burns whoever hits it up close.
 */
public class GolemBoss extends Monster {
    /**
     * The Glacier's health as the fight counts it, see MarbleFadeGolem for Ember's. Vanilla stops the max health
     * attribute at 1024 and the attribute is shared by every entity, so the boss carries ATTRIBUTE_HEALTH and
     * its incoming damage is scaled by HEALTH_SCALE to make up the difference.
     */
    public static final double MAX_HEALTH = 1500.0;
    /** What the max health attribute holds for the Glacier and MarbleFade: vanilla's own cap. */
    static final double ATTRIBUTE_HEALTH = 1024.0;
    /** Damage taken by the Glacier and MarbleFade is multiplied by this, so they last as long as MAX_HEALTH. */
    static final float HEALTH_SCALE = (float) (ATTRIBUTE_HEALTH / MAX_HEALTH);
    public static final double GAZE_RANGE = 16.0;
    /** Slam timing in ticks: arms rise, hit the ground at SLAM_IMPACT_TICK, then recover. */
    public static final int SLAM_RAISE_TICKS = 12;
    public static final int SLAM_IMPACT_TICK = 15;
    public static final int SLAM_LENGTH = 30;
    /** From the start of one slam to the next. */
    static final int SLAM_COOLDOWN = 40;
    private static final double SLAM_RADIUS = 4.0;
    private static final double RAGE_SLAM_RADIUS = 6.0;
    /** The fused golem's leap: sprint back, jump at the crowd, slam on landing. */
    public static final int LEAP_NONE = 0;
    public static final int LEAP_SPRINT = 1;
    public static final int LEAP_AIR = 2;
    static final int LEAP_COOLDOWN = 60;
    /** The run back and leap into a crowd. */
    static final int GROUP_LEAP_COOLDOWN = 200;
    /** MarbleFade's hunt: one enemy at a time, a few attacks on each. */
    private static final double HUNT_RANGE = 100.0;
    static final int HUNT_ATTACKS = 3;
    /** Give up on someone it can't get an attack onto. */
    private static final int HUNT_PATIENCE = 300;
    static final double HUNT_SPRINT_BEYOND = 8.0;
    /**
     * MarbleFade's spear barrage: stutter on the ground, jump, hang there charging, then rain them down one by one.
     * All in ticks from the start of the move.
     */
    public static final int BARRAGE_JUMP = 30;
    /** At the top of the jump. */
    public static final int BARRAGE_CHARGE = 46;
    /** After five seconds of charging. */
    public static final int BARRAGE_THROW = 146;
    public static final int BARRAGE_SPEARS = 24;
    /** How far about the targets the rain spreads. */
    private static final double BARRAGE_SCATTER = 10.0;
    /** Between spears. */
    public static final int BARRAGE_INTERVAL = 2;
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
    /** None straight after the change. */
    private static final int BARRAGE_FIRST_WAIT = 300;
    /** Ticks into the move, 0 when not in it. */
    static final EntityDataAccessor<Integer> DATA_BARRAGE =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> DATA_BARRAGE_PITCH =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.FLOAT);
    /**
     * MarbleFade's dash, arms flung open: after a leap slam at someone the slam missed, and to close on
     * whoever it is hunting when they are a long way off.
     */
    static final double DASH_RANGE = 20.0;
    /** Further than this is worth dashing. */
    private static final double GAP_DASH_FROM = 16.0;
    private static final double GAP_DASH_TO = 40.0;
    /** 5 seconds. */
    static final int GAP_DASH_COOLDOWN = 100;
    static final int DASH_WINDUP = 8;
    /** At most, after winding up. */
    static final int DASH_TICKS = 30;
    static final int DASH_RECOVER = 10;
    /** Blocks a tick. */
    static final double DASH_SPEED = 1.5;
    static final double DASH_PUSH = 4.0;
    static final double DASH_LIFT = 0.6;
    static final EntityDataAccessor<Boolean> DATA_DASH =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.BOOLEAN);
    /**
     * Glacier's double stomp, only before the fusion: a leg drawn up and stamped down, a dash to its target
     * and a second, quicker stomp.
     *
     * Ticks from drawing the leg up to the first stomp landing.
     */
    public static final int STOMP_IMPACT = 24;
    /** The second one skips this much of the charge. */
    static final int STOMP_SECOND_START = 12;
    /** Ticks held after each landing. */
    static final int STOMP_AFTER = 8;
    /** At most. */
    static final int STOMP_DASH_TICKS = 20;
    /** At most. */
    static final int STOMP_SIDE_TICKS = 12;
    /** Before the first dash. */
    static final int STOMP_WINDUP = 8;
    private static final byte STOMP_EVENT = 105;
    /** How long a stomp's shockwave takes to run out. */
    private static final int WAVE_TICKS = 8;
    private static final double STOMP_RADIUS = 5.0;
    /** Of the attack damage. */
    private static final float STOMP_DAMAGE = 0.8F;
    static final double STOMP_MAX_RANGE = 20.0;
    /** 10 seconds. */
    static final int STOMP_COOLDOWN = 200;
    /** Ticks into the stomp, 0 when not stomping. */
    static final EntityDataAccessor<Integer> DATA_STOMP =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);
    public static final int MORTAR_SPEARS = 5;
    /** Ticks of climbing before the first turns down. */
    private static final int MORTAR_DIVE_AFTER = 14;
    private static final int MORTAR_STAGGER = 4;
    /** How wide of the target the others may land. */
    private static final double MORTAR_SCATTER = 3.5;
    static final EntityDataAccessor<Boolean> DATA_RUNNING =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.BOOLEAN);
    static final int LEAP_MIN_ENEMIES = 2;
    private static final double LEAP_SENSE_RANGE = 16.0;
    /** How far it runs back before jumping. */
    static final double LEAP_BACK_OFF = 9.0;
    static final double LEAP_MAX_DISTANCE = 22.0;
    /** At most. */
    static final int LEAP_SPRINT_TICKS = 30;
    /** Upwards, peaks around six blocks. */
    static final double LEAP_JUMP_SPEED = 1.1;
    /** How long that jump lasts on flat ground. */
    static final int LEAP_AIR_TICKS = 25;
    static final byte LEAP_LAND_EVENT = 104;
    /** From touching down to the fists hitting the ground. */
    public static final int LEAP_SWING_TICKS = 6;
    /** Straight up, about forty-eight blocks. */
    private static final double LEAP_LAUNCH_SPEED = 3.35;
    /** Long enough to hang there for the spears. */
    private static final int LEAP_SLOW_FALL_TICKS = 200;
    /**
     * The shows in the manner of the dying ender dragon: turning into the fusion, and the fusion's death.
     */
    public static final int TRANSFORM_TICKS = 100;
    public static final int DEATH_SHOW_TICKS = 140;
    private static final double SHOW_RISE = 0.03;
    private static final double DEATH_BLAST_RADIUS = 10.0;
    /** More spectacle than threat. */
    private static final float DEATH_BLAST_DAMAGE = 6.0F;
    /** Ticks into the change, 0 when not changing. */
    private static final EntityDataAccessor<Integer> DATA_TRANSFORM =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> DATA_LEAP =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);
    private static final int SHOCKWAVE_TICKS = 5;
    private static final int FROST_TRAIL_TICKS = 128;
    private static final int FLAME_TRAIL_TICKS = 80;
    /** How often the flames are checked for anyone standing in them. */
    private static final int FLAME_CHECK_TICKS = 4;
    private static final int FLAME_WITHER_TICKS = 60;
    /** Wither II. */
    private static final int FLAME_WITHER_AMPLIFIER = 1;
    private static final double RING_RADIUS = 4.5;
    private static final int RING_POINTS = 40;
    private static final byte ATTACK_EVENT = 4;
    /** Tags on the boss bar name that tell the client which themed bar to draw. */
    public static final String ICE_BAR = "marblefadegolem:ice_bar";
    public static final String LAVA_BAR = "marblefadegolem:lava_bar";
    public static final String RAGE_BAR = "marblefadegolem:rage_bar";
    /** A Glacier this near to a dying Ember takes its flame. */
    private static final double RAGE_RANGE = 64.0;
    /** Glacier's last stand. Synced so the client can change its model and add the flames. */
    private static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.BOOLEAN);
    /** Share of the normal damage. */
    private static final float PIERCING_ARROW_DAMAGE = 0.5F;

    /** Glacier's arm swipe, its attack on anyone it hasn't tethered. */
    public static final int SWIPE_RAISE_TICKS = 6;
    /** The arm has crossed the body. */
    public static final int SWIPE_END_TICK = 10;
    public static final int SWIPE_LENGTH = 16;
    private static final int SWIPE_HIT_TICK = 8;
    private static final int SWIPE_COOLDOWN = 20;
    /** Share of the normal damage. */
    private static final float SWIPE_DAMAGE = 0.6F;
    private static final double SWIPE_PUSH = 8.0;
    private static final double SWIPE_LIFT = 0.3;
    private static final byte SWIPE_RIGHT_EVENT = 100;
    private static final byte SWIPE_LEFT_EVENT = 101;

    /**
     * Glacier's tether.
     *
     * Tethered this long, the slowness goes up a level.
     */
    private static final int SLOW_STEP_TICKS = 100;
    /** Amplifier, 4 is Slowness V. */
    private static final int MAX_SLOWNESS = 4;
    /** After this many steals the holder is marked for the slam. */
    private static final int STEALS_TO_MARK = 2;
    private static final double MARK_RANGE = 64.0;
    /** Tethered this long, the holder is frozen for the slam. */
    private static final int FREEZE_AFTER_TICKS = 120;
    /** Thaw anyway if the golem can't get to them. */
    private static final int FREEZE_LIMIT_TICKS = 200;
    private static final ResourceLocation FROZEN =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "frozen");
    private static final double SLAM_PUSH = 2.0;
    private static final double SLAM_LIFT = 1.0;

    /**
     * Ember's ranged attack.
     *
     * 3.5 seconds of charging.
     */
    public static final int CAST_THROW_TICK = 70;
    public static final int CAST_LENGTH = 80;
    /** From the start of one charge to the next. */
    static final int CAST_COOLDOWN = 120;
    static final double CAST_RANGE = 24.0;
    static final byte CAST_EVENT = 102;
    private static final byte CAST_CANCEL_EVENT = 103;
    /**
     * Charge sound timing: each gap is a little shorter than the last, so the build-up gathers speed evenly.
     */
    private static final Set<Integer> LAVA_POP_TICKS = Set.of(5, 14, 22, 29, 36, 42, 47, 52, 56, 60);
    private static final Set<Integer> WHOOSH_TICKS = Set.of(13, 25, 35, 44, 52, 59);
    private static final Set<Integer> HUM_TICKS = Set.of(1, 24, 44);
    private static final int CLIMAX_TICK = 64;
    /** Further than this from Glacier and Ember goes back. */
    static final double GUARD_DISTANCE = 5.0;
    static final double GUARD_SEARCH = 48.0;
    /**
     * Ember stays on whoever hit Glacier until they are further off than this and someone else is inside it.
     */
    private static final double NEAR_RANGE = 16.0;
    /** Anyone this close gets Ember's attention before all others, and each of them a spear. */
    private static final double CLOSE_RANGE = 5.0;
    private static final int MAX_SPEARS = 5;
    /** Ember's aggro area: who counts as a threat, and when it backs away from them. */
    private static final double AGGRO_RANGE = 16.0;
    static final double RETREAT_RANGE = 10.0;
    /** Ticks since their last hit or threat. */
    private static final int AGGRO_MEMORY = 200;
    private static final EntityDataAccessor<Integer> DATA_SPEARS =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);

    /** Entity id of the gaze target, 0 when not gazing. Synced so the client can draw the beam. */
    private static final EntityDataAccessor<Integer> DATA_GAZE_TARGET =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.INT);
    /** Where the slam lands, relative to the golem. Synced so the client can draw the ice spikes. */
    private static final EntityDataAccessor<Vector3f> DATA_SLAM_OFFSET =
            SynchedEntityData.defineId(GolemBoss.class, EntityDataSerializers.VECTOR3);

    /** Goals live in their own classes, so they write synced data through here. */
    <T> void setSynced(EntityDataAccessor<T> accessor, T value) {
        this.entityData.set(accessor, value);
    }

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            barName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    /** Ground Ember was over last tick. */
    private Set<BlockPos> lastFootprint = new java.util.HashSet<>();
    /** See TrailZones.footprintKey. */
    private int footprintKey = Integer.MIN_VALUE;
    /** Frost where it walked: drawn on the client only, it does nothing else. */
    private final TrailZones frostTrail = new TrailZones(FROST_TRAIL_TICKS);
    /** Flame where it walked, drawn on both sides and withering whoever stands in it on the server. */
    private final TrailZones flameTrail = new TrailZones(FLAME_TRAIL_TICKS);
    /** The Glacier was spawned by egg, command or dispenser and its twin is still to come. */
    private boolean twinPending;
    /** 0 when not slamming, counts up on both sides. */
    int slamTick;
    int slamCooldown;
    private Vec3 slamCentre = Vec3.ZERO;
    @Nullable
    private LivingEntity tetherTarget;
    /** Glacier only. */
    private final Map<UUID, Float> damageDealt = new HashMap<>();
    private int tetherTicks;
    private int tetherSteals;
    /** The tether holder can't lose it and will take the next slam. */
    boolean marked;
    /** The slam in progress is the one aimed at them. */
    boolean markedSlam;
    @Nullable
    private LivingEntity frozenVictim;
    private int frozenTicks;
    /** 0 when not swiping, counts up on both sides. */
    int swipeTick;
    private int swipeCooldown;
    /** The arms take turns. */
    private boolean swipeLeft;
    @Nullable
    private Entity swipeVictim;

    /** 0 when not throwing, counts up on both sides. */
    int castTick;
    int castCooldown;
    int leapCooldown;
    int groupLeapCooldown;
    int barrageCooldown;
    /** Waiting for the slam to finish. */
    LivingEntity dashTarget;
    private int dashWait;
    int gapDashCooldown;
    int stompCooldown = STOMP_COOLDOWN / 2;
    /** Where the last stomp landed, set on both sides. */
    private Vec3 stompSpot = Vec3.ZERO;
    /** tickCount when it did. */
    private int stompedAt = -100;
    /** Server: shockwave progress, 0 when none. */
    private int waveTick;
    @Nullable
    LivingEntity huntTarget;
    int huntAttacks;
    int huntIdleTicks;
    /** Whether the next attack on the hunted one is a leap or a slam. */
    boolean nextJump;
    /** Mobs noticed as enemies, remembered. */
    private final Set<LivingEntity> foes = new HashSet<>();
    /** The slam under way ended a leap, set on both sides. */
    boolean leapSlam;
    /** Ember only: who it is punishing for hitting Glacier. */
    @Nullable
    private LivingEntity provoker;
    /** Who the spears being charged are for. */
    final List<LivingEntity> volley = new ArrayList<>();
    /** Ember: threat to when last seen. */
    private final Map<LivingEntity, Integer> aggressors = new HashMap<>();
    /** Glacier: who it is going after for hitting Ember. */
    @Nullable
    private LivingEntity embersAttacker;
    private int embersAttackerUntil;
    /** Glacier: which of Ember's spear targets it is chasing. */
    @Nullable
    private LivingEntity embersLock;

    public GolemBoss(EntityType<? extends GolemBoss> type, Level level) {
        super(type, level);
        this.xpReward = 50;
        this.moveControl = new BackpedalControl(this);
    }

    private Component barName() {
        String theme = this.isEnraged() ? RAGE_BAR : this.isGlacier() ? ICE_BAR : LAVA_BAR;
        return this.getDisplayName().copy().withStyle(style -> style.withInsertion(theme));
    }

    /**
     * Same as the creeper.
     * Same as the iron golem.
     */
    public static AttributeSupplier.Builder createAttributes() { //BOSS SETTINGS
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, ATTRIBUTE_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 15.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    /**
     * Glacier's alone, until it fuses.
     * These four only do anything once fused.
     * Takes over from either twin's own fighting.
     * The type is already set when the Mob constructor calls this.
     * Ember picks its own target, see chooseTarget.
     */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(0, new StompGoal(this));
        this.goalSelector.addGoal(0, new DashGoal(this));
        this.goalSelector.addGoal(0, new BarrageGoal(this));
        this.goalSelector.addGoal(0, new LeapSlamGoal(this));
        this.goalSelector.addGoal(1, new HuntGoal(this));
        if (this.getType() == ModEntities.GLACIER.get()) {
            this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true) {
                @Override
                public boolean canUse() {
                    return !GolemBoss.this.isEnraged() && super.canUse();
                }

                @Override
                public boolean canContinueToUse() {
                    return !GolemBoss.this.isEnraged() && super.canContinueToUse();
                }
            });
        } else {
            this.goalSelector.addGoal(1, new GuardGlacierGoal(this));
        }
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        if (this.getType() == ModEntities.GLACIER.get()) {
            this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
            this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_GAZE_TARGET, 0);
        builder.define(DATA_SPEARS, 1);
        builder.define(DATA_ENRAGED, false);
        builder.define(DATA_LEAP, LEAP_NONE);
        builder.define(DATA_TRANSFORM, 0);
        builder.define(DATA_RUNNING, false);
        builder.define(DATA_BARRAGE, 0);
        builder.define(DATA_DASH, false);
        builder.define(DATA_STOMP, 0);
        builder.define(DATA_BARRAGE_PITCH, 45.0F);
        builder.define(DATA_SLAM_OFFSET, new Vector3f());
    }

    /**
     * Whoever Ember has its spears locked on comes first, unless Glacier is finishing a marked player.
     * Not mid-charge, so the spear goes at whoever it was wound up for.
     * Chase the holder, not whoever poked it last.
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.tickGaze();
        this.tickFreeze();
        if (this.embersAttacker != null && this.tetherTarget == null) {
            if (this.tickCount > this.embersAttackerUntil || !this.canHoldTether(this.embersAttacker)
                    || this.distanceTo(this.embersAttacker) > this.getAttributeValue(Attributes.FOLLOW_RANGE)) {
                this.embersAttacker = null;
            } else {
                this.setTarget(this.embersAttacker);
            }
        }
        if (this.isGlacier() && !this.marked) {
            if (this.tickCount % 5 == 0 || this.embersLock != null && !this.canHoldTether(this.embersLock)) {
                this.embersLock = this.findEmbersLock();
            }
            if (this.embersLock != null) {
                this.setTarget(this.embersLock);
            }
        }
        if (!this.isGlacier() && !this.isEnraged() && this.tickCount % 5 == 0) {
            this.watchForThreats();
        }
        if (!this.isGlacier() && !this.isEnraged() && this.castTick == 0 && this.tickCount % 5 == 0) {
            this.chooseTarget();
        }
        if (this.isGlacier() && this.tetherTarget != null) {
            this.setTarget(this.tetherTarget);
        }
        if (this.isEnraged()) {
            this.updateHunt();
        }
        if (this.slamTick > 0) {
            this.getNavigation().stop();
            this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
        }
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    /** Glacier: set the Ember on whoever just hit it. */
    private void callForHelp(@Nullable Entity attacker) {
        if (this.isGlacier() && !this.level().isClientSide && attacker instanceof LivingEntity living
                && !(living instanceof GolemBoss) && this.canHoldTether(living)) {
            this.level().getEntitiesOfClass(GolemBoss.class, this.getBoundingBox().inflate(GUARD_SEARCH),
                    e -> !e.isGlacier() && e.isAlive() && !e.isEnraged()).forEach(ember -> ember.avenge(living));
        }
    }

    /**
     * Ember: take up the hitter and start charging at once. Later hitters don't pull it off the first.
     *
     * A charge already under way turns to them.
     */
    private void avenge(LivingEntity attacker) {
        if (this.provoker != null && this.canHoldTether(this.provoker)) {
            return;
        }
        this.provoker = attacker;
        this.setTarget(attacker);
        if (this.castTick == 0) {
            this.castCooldown = 0;
        } else if (!this.volley.isEmpty() && this.volley.stream().noneMatch(this::isClose)
                && !this.volley.contains(attacker)) {
            this.volley.set(0, attacker);
        }
    }

    /**
     * The nearest of the Ember's spear targets, sticking with the current one while it is still among them.
     */
    @Nullable
    private LivingEntity findEmbersLock() {
        double range = this.getAttributeValue(Attributes.FOLLOW_RANGE);
        List<LivingEntity> locked = this.level().getEntitiesOfClass(GolemBoss.class,
                        this.getBoundingBox().inflate(GUARD_SEARCH), e -> !e.isGlacier() && e.isAlive() && !e.isEnraged())
                .stream().flatMap(ember -> ember.volley.stream())
                .filter(e -> this.canHoldTether(e) && this.distanceTo(e) <= range).toList();
        if (this.embersLock != null && locked.contains(this.embersLock)) {
            return this.embersLock;
        }
        return locked.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    /**
     * Ember was hit: remember who, and send the Glacier after them.
     *
     * Its own tether holder still comes first.
     */
    private void attacked(@Nullable Entity attacker) {
        if (!this.isGlacier() && !this.isEnraged() && !this.level().isClientSide
                && attacker instanceof LivingEntity living
                && !(living instanceof GolemBoss) && this.canHoldTether(living)) {
            this.addAggressor(living);
            for (GolemBoss glacier : this.level().getEntitiesOfClass(GolemBoss.class,
                    this.getBoundingBox().inflate(GUARD_SEARCH), e -> e.isGlacier() && e.isAlive())) {
                glacier.embersAttacker = living;
                glacier.embersAttackerUntil = glacier.tickCount + AGGRO_MEMORY;
            }
        }
    }

    /** A new threat gets a charge straight away. */
    private void addAggressor(LivingEntity threat) {
        if (this.aggressors.put(threat, this.tickCount) == null && this.castTick == 0) {
            this.castCooldown = 0;
        }
    }

    /**
     * Mobs that have Ember as their target and players aiming at it count as threats before they land a hit.
     */
    private void watchForThreats() {
        for (LivingEntity other : this.level().getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(AGGRO_RANGE), e -> e.isAlive() && !(e instanceof GolemBoss))) {
            boolean threat = other instanceof Mob mob && mob.getTarget() == this
                    || other instanceof Player player && this.isAimedAtBy(player);
            if (threat && this.distanceTo(other) <= AGGRO_RANGE && this.canHoldTether(other)) {
                this.addAggressor(other);
            }
        }
        this.aggressors.entrySet().removeIf(entry -> this.tickCount - entry.getValue() > AGGRO_MEMORY
                || !this.canHoldTether(entry.getKey()) || this.distanceTo(entry.getKey()) > CAST_RANGE);
    }

    /** Drawing a bow or trident, or holding a loaded crossbow, while facing Ember. */
    private boolean isAimedAtBy(Player player) {
        ItemStack held = player.isUsingItem() ? player.getUseItem() : player.getMainHandItem();
        UseAnim use = held.getUseAnimation();
        boolean readied = player.isUsingItem()
                && (use == UseAnim.BOW || use == UseAnim.CROSSBOW || use == UseAnim.SPEAR)
                || held.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(held);
        Vec3 toEmber = this.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
        return readied && player.getViewVector(1.0F).dot(toEmber) > 0.97;
    }

    @Nullable
    LivingEntity nearestAggressor() {
        return this.aggressors.keySet().stream().filter(this::canHoldTether)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    /** Room to step backwards: nothing in the way (a one block step is fine) and ground to land on. */
    boolean canStepBack() {
        AABB behind = this.getBoundingBox().move(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(-1.0));
        return this.level().noCollision(this, behind.move(0.0, 1.05, 0.0))
                && !this.level().noCollision(this, behind.expandTowards(0.0, -2.0, 0.0));
    }


    /**
     * Ember goes for whoever it is punishing, otherwise the closest player it can fight.
     *
     * Whoever is on top of it comes first.
     */
    private void chooseTarget() {
        Player nearest = this.level().getNearestPlayer(TargetingConditions.forCombat()
                .range(this.getAttributeValue(Attributes.FOLLOW_RANGE)).ignoreLineOfSight(), this);
        if (nearest != null && this.isClose(nearest)) {
            this.setTarget(nearest);
            return;
        }
        LivingEntity threat = this.nearestAggressor();
        if (threat != null) {
            this.setTarget(threat);
            return;
        }
        if (this.provoker != null) {
            double distance = this.distanceTo(this.provoker);
            boolean gone = !this.canHoldTether(this.provoker)
                    || distance > this.getAttributeValue(Attributes.FOLLOW_RANGE);
            boolean outrun = distance > NEAR_RANGE && nearest != null && nearest != this.provoker
                    && this.distanceTo(nearest) <= NEAR_RANGE;
            if (!gone && !outrun) {
                this.setTarget(this.provoker);
                return;
            }
            this.provoker = null;
        }
        if (nearest != null) {
            this.setTarget(nearest);
        } else if (this.getTarget() instanceof Player) {
            this.setTarget(null);
        }
    }

    private boolean isClose(LivingEntity entity) {
        return this.distanceTo(entity) <= CLOSE_RANGE;
    }

    private boolean canThrowAt(LivingEntity entity) {
        return this.canHoldTether(entity) && this.distanceTo(entity) <= CAST_RANGE
                && this.getSensing().hasLineOfSight(entity);
    }

    private List<LivingEntity> playersInSight() {
        List<LivingEntity> players = new ArrayList<>();
        for (Player player : this.level().players()) {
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
                .sorted(Comparator.comparingDouble(this::distanceToSqr)).limit(MAX_SPEARS).toList());
        if (!close.isEmpty()) {
            return close;
        }
        List<LivingEntity> threats = new ArrayList<>(this.aggressors.keySet().stream().filter(this::canThrowAt)
                .sorted(Comparator.comparingDouble(this::distanceToSqr)).limit(MAX_SPEARS).toList());
        if (!threats.isEmpty()) {
            return threats;
        }
        int count = 1 + this.random.nextInt(MAX_SPEARS);
        List<LivingEntity> picked = new ArrayList<>();
        if (this.provoker != null && this.canThrowAt(this.provoker)) {
            picked.add(this.provoker);
            players.remove(this.provoker);
        }
        while (picked.size() < count && !players.isEmpty()) {
            picked.add(players.remove(this.random.nextInt(players.size())));
        }
        LivingEntity target = this.getTarget();
        if (picked.isEmpty() && target != null && this.canThrowAt(target)) {
            picked.add(target);
        }
        return picked;
    }

    void aimVolley(List<LivingEntity> targets) {
        this.volley.clear();
        this.volley.addAll(targets);
        this.entityData.set(DATA_SPEARS, targets.size());
    }

    /** How many spears are being charged. */
    public int getSpearCount() {
        return this.entityData.get(DATA_SPEARS);
    }

    /** Only crossbow Piercing gives arrows a pierce level. */
    private static boolean isPiercingArrow(Entity entity) {
        return entity instanceof AbstractArrow arrow && arrow.getType().is(EntityTypeTags.ARROWS)
                && arrow.getPierceLevel() > 0;
    }

    /** Spawning the Glacier by egg, command or dispenser brings its twin along. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        if (this.getType() == ModEntities.GLACIER.get() && (spawnType == MobSpawnType.SPAWN_EGG
                || spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.DISPENSER)) {
            this.twinPending = true; // the twin comes once this one has really joined the world, see BossLimit
        }
        return data;
    }

    /**
     * Three blocks to one side, or the other side, or on the same spot if both are walled in.
     */
    private void spawnTwin(ServerLevelAccessor level, DifficultyInstance difficulty) {
        GolemBoss twin = ModEntities.EMBER.get().create(level.getLevel());
        if (twin == null) {
            return;
        }
        Vec3 side = Vec3.directionFromRotation(0.0F, this.getYRot() + 90.0F).scale(3.0);
        for (Vec3 offset : new Vec3[] {side, side.reverse(), Vec3.ZERO}) {
            twin.moveTo(this.getX() + offset.x, this.getY(), this.getZ() + offset.z, this.getYRot(), 0.0F);
            if (level.noCollision(twin)) {
                break;
            }
        }
        twin.addTag(BossLimit.TWIN_TAG);
        twin.finalizeSpawn(level, difficulty, MobSpawnType.MOB_SUMMONED, null);
        level.addFreshEntity(twin);
    }

    boolean isGlacier() {
        return this.getType() == ModEntities.GLACIER.get();
    }

    /** Glacier, or MarbleFade whichever twin it grew from. */
    private boolean fightsAsGlacier() {
        return this.isGlacier() || this.isEnraged();
    }

    /**
     * A hit starts or moves the eye tether.
     *
     * Projectiles of any kind do nothing, except arrows from a Piercing crossbow.
     * The twins can't hurt each other.
     * Even if the hit does no damage.
     * Nor can Ember's trail burn Glacier.
     * Ember's weakness: it is the only one that projectiles hurt, and fully.
     * Touching Ember costs: only direct melee hits, never anything thrown or shot.
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity direct = source.getDirectEntity();
        if (this.getTransformTicks() > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (source.getEntity() instanceof GolemBoss) {
            return false;
        }
        this.callForHelp(source.getEntity());
        this.attacked(source.getEntity());
        if (this.isGlacier() && (source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE))) {
            this.clearFire();
            return false;
        }
        if (direct != null && this.fightsAsGlacier() && isPiercingArrow(direct)) {
            amount *= PIERCING_ARROW_DAMAGE;
        } else if (this.fightsAsGlacier() && (direct instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypes.FIREWORKS))) {
            return false;
        }
        if (this.fightsAsGlacier()) {
            amount *= HEALTH_SCALE; // 1500 health's worth of fight out of the 1024 the attribute can hold
        }
        float before = this.getHealth();
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide && source.getEntity() instanceof LivingEntity attacker
                && attacker != this && attacker.canBeSeenAsEnemy()) {
            if (this.isGlacier() && !this.isEnraged()) {
                this.recordDamage(attacker, before - this.getHealth());
            }
        }
        if (hurt && !this.fightsAsGlacier() && direct instanceof LivingEntity toucher && toucher == source.getEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
            toucher.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1), this);
            toucher.igniteForSeconds(4.0F);
        }
        return hurt;
    }

    /**
     * Glacier's tether goes to whoever has dealt the most damage since the last reset.
     * Once it has been stolen STEALS_TO_MARK times, the new holder keeps it and takes the next slam.
     */
    private void recordDamage(LivingEntity attacker, float dealt) {
        this.damageDealt.merge(attacker.getUUID(), Math.max(0.0F, dealt), Float::sum);
        if (this.tetherTarget == null) {
            this.giveTether(this.topDamageDealer(attacker));
        } else if (!this.marked && attacker != this.tetherTarget
                && this.damageDealt.get(attacker.getUUID())
                > this.damageDealt.getOrDefault(this.tetherTarget.getUUID(), 0.0F)) {
            this.giveTether(attacker);
            if (++this.tetherSteals >= STEALS_TO_MARK) {
                this.mark(attacker);
            }
        }
    }

    private LivingEntity topDamageDealer(LivingEntity fallback) {
        LivingEntity best = fallback;
        float most = this.damageDealt.getOrDefault(fallback.getUUID(), 0.0F);
        for (var entry : this.damageDealt.entrySet()) {
            if (entry.getValue() > most && this.level() instanceof ServerLevel level
                    && level.getEntity(entry.getKey()) instanceof LivingEntity living && this.canHoldTether(living)) {
                best = living;
                most = entry.getValue();
            }
        }
        return best;
    }

    boolean canHoldTether(LivingEntity entity) {
        return entity.isAlive() && entity.level() == this.level() && entity.canBeSeenAsEnemy();
    }

    private void giveTether(LivingEntity holder) {
        this.tetherTarget = holder;
        this.tetherTicks = 0;
        this.setTarget(holder);
    }

    void mark(LivingEntity holder) {
        this.marked = true;
        this.playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 1.0F, 1.4F);
        if (holder instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.marblefadegolem.marked", this.getDisplayName())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    /**
     * Roots the holder to the spot until the slam lands. They are marked too, so nobody can take the tether.
     */
    private void freeze(LivingEntity victim) {
        this.marked = true;
        this.frozenVictim = victim;
        this.frozenTicks = 0;
        victim.stopRiding();
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance instance = victim.getAttribute(attribute);
            if (instance != null) {
                instance.addOrUpdateTransientModifier(new AttributeModifier(FROZEN, -1.0,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        this.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.GLASS_BREAK,
                this.getSoundSource(), 1.5F, 1.6F);
        if (victim instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.marblefadegolem.frozen", this.getDisplayName())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    private void unfreeze() {
        if (this.frozenVictim == null) {
            return;
        }
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance instance = this.frozenVictim.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(FROZEN);
            }
        }
        this.frozenVictim = null;
    }

    /**
     * Full frost overlay, just short of damage.
     */
    private void tickFreeze() {
        LivingEntity victim = this.frozenVictim;
        if (victim == null) {
            return;
        }
        if (++this.frozenTicks > FREEZE_LIMIT_TICKS && this.slamTick == 0) {
            this.resetTether();
            return;
        }
        victim.setTicksFrozen(victim.getTicksRequiredToFreeze() - 1);
        if (this.level() instanceof ServerLevel level && this.frozenTicks % 4 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                    6, victim.getBbWidth() * 0.4, victim.getBbHeight() * 0.3, victim.getBbWidth() * 0.4, 0.0);
        }
    }

    /**
     * Never leave someone rooted after the golem is gone.
     *
     * Goals don't get to stop themselves once dead.
     * The death show starts.
     */
    @Override
    public void die(DamageSource source) {
        this.unfreeze();
        super.die(source);
        if (this.isDeadOrDying() && !this.level().isClientSide) {
            this.bossEvent.setProgress(0.0F);
            this.entityData.set(DATA_BARRAGE, 0);
            this.entityData.set(DATA_DASH, false);
            this.entityData.set(DATA_STOMP, 0);
            if (this.isEnraged()) {
                this.setNoGravity(true);
                this.playSound(SoundEvents.ENDER_DRAGON_DEATH, 5.0F, 1.0F);
            }
        }
        if (!this.isEnraged() && !this.level().isClientSide && !this.isAlive()) {
            this.level().getEntitiesOfClass(GolemBoss.class, this.getBoundingBox().inflate(RAGE_RANGE),
                    e -> e.getType() != this.getType() && e.isAlive() && !e.isEnraged())
                    .forEach(GolemBoss::startTransform);
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        this.unfreeze();
        super.remove(reason);
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }

    public int getTransformTicks() {
        return this.entityData.get(DATA_TRANSFORM);
    }

    /** How far through the transformation or death show, 0 to 1, or 0 when in neither. */
    public float getShowProgress(float partialTick) {
        if (this.deathTime > 0 && this.isEnraged()) {
            return Math.min(1.0F, (this.deathTime + partialTick) / DEATH_SHOW_TICKS);
        }
        int ticks = this.getTransformTicks();
        return ticks == 0 ? 0.0F : Math.min(1.0F, (ticks + partialTick) / TRANSFORM_TICKS);
    }

    private void startTransform() {
        if (this.getTransformTicks() > 0) {
            return;
        }
        this.resetTether();
        this.getNavigation().stop();
        this.provoker = null;
        this.aggressors.clear();
        this.volley.clear();
        if (this.castTick > 0) {
            this.castTick = 0;
            this.level().broadcastEntityEvent(this, CAST_CANCEL_EVENT);
        }
        this.slamTick = 0;
        this.swipeTick = 0;
        this.entityData.set(DATA_STOMP, 0);
        this.entityData.set(DATA_DASH, false);
        this.entityData.set(DATA_LEAP, LEAP_NONE);
        this.entityData.set(DATA_TRANSFORM, 1);
        this.setNoGravity(true);
        this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5.0F, 0.8F);
    }

    /** Rooted and helpless while changing: no goals run. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || this.getTransformTicks() > 0;
    }

    private void tickTransform(ServerLevel level) {
        int ticks = this.getTransformTicks();
        this.setDeltaMovement(0.0, SHOW_RISE, 0.0);
        this.showBursts(level, ticks);
        if (ticks < TRANSFORM_TICKS) {
            this.entityData.set(DATA_TRANSFORM, ticks + 1);
        } else {
            this.entityData.set(DATA_TRANSFORM, 0);
            this.setNoGravity(false);
            this.enrage();
        }
    }

    /** Small explosions breaking out over the body, more often as the show goes on. */
    private void showBursts(ServerLevel level, int ticks) {
        if (ticks % (ticks < 50 ? 8 : 3) == 0) {
            double x = this.getX() + (this.random.nextDouble() - 0.5) * 3.0;
            double y = this.getY() + this.random.nextDouble() * 3.6;
            double z = this.getZ() + (this.random.nextDouble() - 0.5) * 3.0;
            level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ModEntities.CINDERBLIGHT_PARTICLE.get(), x, y, z, 10, 0.2, 0.2, 0.2, 0.1);
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 4, 0.2, 0.2, 0.2, 0.08);
            level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 0.6F,
                    0.8F + this.random.nextFloat() * 0.6F);
        }
    }

    /**
     * The fused golem goes out like the dragon: it hangs in the air breaking apart in light, then bursts.
     */
    @Override
    protected void tickDeath() {
        if (!this.isEnraged()) {
            super.tickDeath();
            return;
        }
        this.deathTime++;
        this.setDeltaMovement(0.0, SHOW_RISE, 0.0);
        if (this.level() instanceof ServerLevel level) {
            this.showBursts(level, this.deathTime);
            if (this.deathTime >= DEATH_SHOW_TICKS && !this.isRemoved()) {
                this.deathBlast(level);
                this.remove(Entity.RemovalReason.KILLED);
            }
        }
    }

    /** Wide and loud, but it barely hurts and leaves the blocks alone. */
    private void deathBlast(ServerLevel level) {
        double x = this.getX(), y = this.getY() + 1.8, z = this.getZ();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(DEATH_BLAST_RADIUS),
                e -> e.isAlive() && !(e instanceof GolemBoss) && this.distanceTo(e) <= DEATH_BLAST_RADIUS)) {
            if (victim.hurt(this.damageSources().explosion(this, this), DEATH_BLAST_DAMAGE)) {
                Vec3 push = victim.position().subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize().scale(0.8);
                victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, 0.5, push.z));
                victim.hurtMarked = true;
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 6, 3.0, 1.5, 3.0, 0.0);
        level.sendParticles(ModEntities.CINDER_BLAST.get(), x, y, z, 30, 4.0, 1.5, 4.0, 0.0);
        level.sendParticles(ModEntities.CINDERBLIGHT_PARTICLE.get(), x, y, z, 300, 1.0, 1.0, 1.0, 0.6);
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 300, 1.0, 1.0, 1.0, 0.5);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 150, 0.5, 0.5, 0.5, 0.4);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 5.0F, 0.6F);
    }

    /** The last stand: Glacier takes up the Ember's flame for the rest of the fight. */
    private void enrage() {
        float share = this.getHealth() / this.getMaxHealth();
        this.entityData.set(DATA_ENRAGED, true);
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(ATTRIBUTE_HEALTH);
        this.setHealth(share * this.getMaxHealth());
        this.barrageCooldown = BARRAGE_FIRST_WAIT;
        this.bossEvent.setName(this.barName());
        if (this.level() instanceof ServerLevel level) {
            double y = this.getY() + 1.8;
            level.sendParticles(ModEntities.CINDER_BLAST.get(), this.getX(), y, this.getZ(), 12, 1.2, 1.2, 1.2, 0.0);
            level.sendParticles(ModEntities.CINDERBLIGHT_PARTICLE.get(), this.getX(), y, this.getZ(),
                    150, 0.8, 1.4, 0.8, 0.3);
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), y, this.getZ(), 100, 0.8, 1.4, 0.8, 0.2);
            this.playSound(SoundEvents.WITHER_SPAWN, 2.0F, 1.3F);
            this.cry();
            this.playSound(SoundEvents.LAVA_EXTINGUISH, 2.0F, 0.5F);
            for (ServerPlayer player : this.bossEvent.getPlayers()) {
                player.displayClientMessage(Component.translatable("message.marblefadegolem.enraged",
                        this.getDisplayName()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
            }
        }
    }

    public boolean isRunning() {
        return this.entityData.get(DATA_RUNNING);
    }

    /**
     * The closest player, or mob that is after it or has hurt it, other than the one to leave alone.
     * Falls back to that one if there is nobody else.
     */
    @Nullable
    private LivingEntity findPrey(@Nullable LivingEntity leave) {
        this.foes.addAll(this.level().getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(HUNT_RANGE),
                mob -> !(mob instanceof GolemBoss) && (mob.getTarget() == this || mob == this.getLastHurtByMob())));
        this.foes.removeIf(e -> !e.isAlive() || e.isRemoved());
        List<LivingEntity> prey = this.preyWithin(HUNT_RANGE);
        return prey.stream().filter(e -> e != leave).min(Comparator.comparingDouble(this::distanceToSqr))
                .orElse(prey.contains(leave) ? leave : null);
    }

    /** Players, and remembered foes, no further off than this. */
    List<LivingEntity> preyWithin(double range) {
        List<LivingEntity> prey = new ArrayList<>(this.level().players());
        prey.addAll(this.foes);
        prey.removeIf(e -> !this.canHoldTether(e) || this.distanceTo(e) > range);
        return prey;
    }

    public int getBarrageTick() {
        return this.entityData.get(DATA_BARRAGE);
    }

    /** How many of the barrage's spears have left, at this point of the move. */
    public static int spearsThrown(int tick) {
        return tick < BARRAGE_THROW ? 0 : Math.min(BARRAGE_SPEARS, (tick - BARRAGE_THROW) / BARRAGE_INTERVAL + 1);
    }

    /** How steeply the charging star of spears is tipped down at its target, in degrees. */
    public float getBarragePitch() {
        return this.entityData.get(DATA_BARRAGE_PITCH);
    }


    /** How far the barrage has charged, 0 to 1; 0 when not charging. */
    public float getBarrageCharge(float partialTick) {
        int tick = this.getBarrageTick();
        return tick < BARRAGE_CHARGE || tick >= BARRAGE_THROW ? 0.0F
                : (tick + partialTick - BARRAGE_CHARGE) / (BARRAGE_THROW - BARRAGE_CHARGE);
    }

    /**
     * Sparks drawn in to the hanging spears, ice and flame winding up round the body, and a ring bursting
     * outwards as it charges.
     *
     * Two winding streams, more as it builds.
     */
    private void barrageSparks() {
        int tick = this.getBarrageTick();
        if (tick < BARRAGE_CHARGE || tick >= BARRAGE_THROW) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Vec3 spear = this.position().add(barrageSpearOffset(this.yBodyRot, this.getBarragePitch(),
                    this.random.nextInt(BARRAGE_SPEARS)));
            Vec3 from = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian())
                    .normalize();
            this.level().addParticle(ModEntities.CINDERBLIGHT_PARTICLE.get(), spear.x + from.x, spear.y + from.y,
                    spear.z + from.z, -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
        float heat = this.getBarrageCharge(0.0F);
        for (int i = 0; i < 2 + (int) (heat * 4); i++) {
            double angle = tick * 0.45 + Math.PI * i;
            double height = (tick * 0.09 + i * 0.6) % 4.0;
            this.level().addParticle(i % 2 == 0 ? ModEntities.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                    this.getX() + Math.cos(angle) * 1.7, this.getY() + height, this.getZ() + Math.sin(angle) * 1.7,
                    -Math.sin(angle) * 0.08, 0.08, Math.cos(angle) * 0.08);
        }
        if ((tick - BARRAGE_CHARGE) % 20 == 0) {
            for (int i = 0; i < 48; i++) {
                double angle = Math.PI * 2 * i / 48;
                this.level().addParticle(
                        i % 2 == 0 ? ModEntities.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                        this.getX(), this.getY() + 1.8, this.getZ(), Math.cos(angle) * 0.45, 0.0, Math.sin(angle) * 0.45);
            }
        }
    }


    /**
     * One spear of the rain, curving from its place in the formation round to a spot on the ground: every other
     * one where a target stands now, the rest scattered about. Nothing homes, so moving out of the way works.
     *
     * Off outwards from the middle of the formation first (never downwards), then round and down.
     */
    void rainSpear(int index, List<LivingEntity> targets) {
        Vec3 point = targets.get(index / 2 % targets.size()).position();
        if (index % 2 == 1) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double out = 2.5 + this.random.nextDouble() * (BARRAGE_SCATTER - 2.5);
            point = point.add(Math.cos(angle) * out, 0.0, Math.sin(angle) * out);
        }
        Vec3 from = this.position().add(barrageSpearOffset(this.yBodyRot, this.getBarragePitch(), index));
        Vec3 out = from.subtract(this.position().add(barrageHub(this.yBodyRot))).normalize();
        out = new Vec3(out.x, Math.abs(out.y) * 0.4, out.z);
        Vec3 start = out.scale(0.8).add(point.subtract(from).normalize().scale(0.6)).add(0.0, 0.2, 0.0).normalize();
        CinderBolt bolt = new CinderBolt(this, start, this.level());
        bolt.setPos(from);
        bolt.makeSwift();
        bolt.curveTo(point.add(0.0, -0.3, 0.0));
        this.level().addFreshEntity(bolt);
        this.playSound(SoundEvents.TRIDENT_THROW.value(), 2.0F, 0.6F + index * 0.05F);
    }

    public boolean isDashing() {
        return this.entityData.get(DATA_DASH);
    }

    /** The nearest enemy the leap slam left standing. */
    private void pickDashTarget(List<LivingEntity> launched) {
        this.dashTarget = this.preyWithin(DASH_RANGE).stream()
                .filter(e -> !launched.contains(e) && this.hasLineOfSight(e)
                        && e.position().distanceTo(this.slamCentre) > this.slamRadius())
                .min(Comparator.comparingDouble(this::distanceToSqr))
                .orElse(null);
        this.dashWait = this.dashTarget == null ? 0 : 60;
    }

    /** Whether the hunted one is far enough off, and in the open, to be dashed to. */
    boolean worthDashingTo(@Nullable LivingEntity prey) {
        if (prey == null || this.gapDashCooldown > 0 || this.castTick > 0 || !this.onGround()
                || !this.canHoldTether(prey)) {
            return false;
        }
        double distance = this.distanceTo(prey);
        return distance >= GAP_DASH_FROM && distance <= GAP_DASH_TO && this.hasLineOfSight(prey);
    }

    /** Flame and frost left hanging behind the dash. */
    private void dashTrail() {
        for (int i = 0; i < 12; i++) {
            this.level().addParticle(
                    i % 2 == 0 && this.isEnraged() ? ModEntities.CINDERBLIGHT_PARTICLE.get() : ParticleTypes.SNOWFLAKE,
                    this.getRandomX(1.0), this.getRandomY(), this.getRandomZ(1.0), 0.0, 0.02, 0.0);
        }
    }

    public int getStompTick() {
        return this.entityData.get(DATA_STOMP);
    }

    /**
     * Ice bursts out from the stamping foot: everyone close is hurt, tossed and chilled.
     *
     * A burst of frost shooting up, and cold rolling out.
     * Ice spikes and camera shake.
     */
    void stompImpact(ServerLevel level) {
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * STOMP_DAMAGE;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(STOMP_RADIUS, 1.0, STOMP_RADIUS),
                e -> e.isAlive() && !(e instanceof GolemBoss))) {
            if (this.distanceTo(victim) > STOMP_RADIUS || !this.hasLineOfSight(victim)
                    || !victim.hurt(this.damageSources().mobAttack(this), damage)) {
                continue;
            }
            double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 push = victim.position().subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize()
                    .scale(0.9 * strength);
            victim.setDeltaMovement(push.x, 0.6 * strength, push.z);
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this);
            victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 80));
        }
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2 * i / 48;
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.2, this.getZ(),
                    0, Math.cos(angle), 0.05, Math.sin(angle), 0.5);
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                this.getX(), this.getY() + 0.4, this.getZ(), 80, 1.6, 0.3, 1.6, 0.3);
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.3, this.getZ(),
                3, 1.0, 0.1, 1.0, 0.0);
        this.playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2.5F, 0.7F);
        this.playSound(SoundEvents.GLASS_BREAK, 2.0F, 0.5F);
        this.playSound(SoundEvents.TRIDENT_THUNDER.value(), 0.8F, 1.6F);
        this.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 2.5F, 0.5F);
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.4, this.getZ(),
                60, 0.3, 0.2, 0.3, 0.3);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 2.0, this.getZ(),
                150, 0.7, 1.8, 0.7, 0.12);
        level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.3, this.getZ(),
                60, 1.8, 0.2, 1.8, 0.14);
        this.stompSpot = this.position();
        this.waveTick = 1;
        level.broadcastEntityEvent(this, STOMP_EVENT);
    }

    /** A ring of flying ice running outwards from where the foot came down. */
    private void stompWave(ServerLevel level) {
        double radius = (STOMP_RADIUS + 1.0) * this.waveTick / WAVE_TICKS;
        int count = 12 + this.waveTick * 5;
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            double x = this.stompSpot.x + Math.cos(angle) * radius;
            double z = this.stompSpot.z + Math.sin(angle) * radius;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                    x, this.stompSpot.y + 0.2, z, 3, 0.1, 0.2, 0.1, 0.2);
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, this.stompSpot.y + 0.3, z, 1, 0.05, 0.3, 0.05, 0.05);
        }
        if (++this.waveTick > WAVE_TICKS) {
            this.waveTick = 0;
        }
    }

    /** Snow drawn in around the raised foot while a stomp charges. */
    private void stompGather() {
        int tick = this.getStompTick();
        if (tick == 0 || tick >= STOMP_IMPACT) {
            return;
        }
        Vec3 foot = this.position()
                .add(Vec3.directionFromRotation(0.0F, this.yBodyRot + 90.0F).scale(0.45))
                .add(Vec3.directionFromRotation(0.0F, this.yBodyRot).scale(0.8)).add(0.0, 0.7, 0.0);
        for (int i = 0; i < 6; i++) {
            Vec3 from = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian())
                    .normalize().scale(1.6);
            this.level().addParticle(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SNOWFLAKE,
                    foot.x + from.x, foot.y + from.y, foot.z + from.z,
                    -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
    }

    public Vec3 getStompSpot() {
        return this.stompSpot;
    }

    /** Ticks since a stomp last landed, on the client. */
    public float getStompAge(float partialTick) {
        return this.tickCount - this.stompedAt + partialTick;
    }



    /**
     * So it can path after someone that far off.
     * Move on only between attacks, never halfway through one.
     */
    private void updateHunt() {
        AttributeInstance range = this.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null && range.getBaseValue() < HUNT_RANGE) {
            range.setBaseValue(HUNT_RANGE);
        }
        boolean lost = this.huntTarget != null
                && (!this.canHoldTether(this.huntTarget) || this.distanceTo(this.huntTarget) > HUNT_RANGE);
        boolean done = (this.huntAttacks >= HUNT_ATTACKS || ++this.huntIdleTicks > HUNT_PATIENCE)
                && this.slamTick == 0 && this.getLeapPhase() == LEAP_NONE;
        if (lost || done || this.huntTarget == null && this.tickCount % 10 == 0) {
            this.huntTarget = this.findPrey(done ? this.huntTarget : null);
            this.huntAttacks = 0;
            this.huntIdleTicks = 0;
            this.nextJump = this.huntTarget != null && this.distanceTo(this.huntTarget) > 6.0F;
        }
        this.setTarget(this.huntTarget);
    }


    /** The fused golem has its own name. */
    @Override
    protected Component getTypeName() {
        return this.isEnraged()
                ? Component.translatable("entity.marblefadegolem.marblefade") : super.getTypeName();
    }

    private void cry() {
        this.playSound(SoundEvents.GHAST_AMBIENT, 3.0F, 0.7F + this.random.nextFloat() * 0.2F);
    }

    /** Start the contest over: no holder, no damage on record, no mark. */
    private void resetTether() {
        this.unfreeze();
        this.tetherTarget = null;
        this.damageDealt.clear();
        this.tetherTicks = 0;
        this.tetherSteals = 0;
        this.marked = false;
        this.entityData.set(DATA_GAZE_TARGET, 0);
    }

    /**
     * The holder is gone. Others keep the damage they have dealt.
     * Out of range or out of sight only hides the beam, it comes back when the golem sees them again.
     * Slowness II. Glacier's grows a level for every 5 seconds the same holder stays tethered.
     * Short so it wears off almost as soon as the tether breaks.
     */
    private void tickGaze() {
        LivingEntity target = this.tetherTarget;
        if (target != null && (!target.isAlive() || target.level() != this.level()
                || this.isGlacier() && !target.canBeSeenAsEnemy()
                || this.marked && this.distanceToSqr(target) > MARK_RANGE * MARK_RANGE)) {
            this.unfreeze();
            this.damageDealt.remove(target.getUUID());
            if (this.marked) {
                this.marked = false;
                this.tetherSteals = 0;
            }
            this.tetherTarget = target = null;
        }
        boolean gazing = target != null && target.canBeSeenAsEnemy()
                && this.distanceToSqr(target) <= GAZE_RANGE * GAZE_RANGE
                && this.getSensing().hasLineOfSight(target);
        this.entityData.set(DATA_GAZE_TARGET, gazing ? target.getId() : 0);

        if (gazing) {
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            int slowness = this.isGlacier() ? Math.min(1 + this.tetherTicks++ / SLOW_STEP_TICKS, MAX_SLOWNESS) : 1;
            if (this.isGlacier() && this.tetherTicks > FREEZE_AFTER_TICKS && this.frozenVictim == null) {
                this.freeze(target);
            }
            if (this.tickCount % 5 == 0 || !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, slowness), this);
            }
        }
    }

    @Nullable
    public LivingEntity getGazeTarget() {
        int id = this.entityData.get(DATA_GAZE_TARGET);
        return id != 0 && this.level().getEntity(id) instanceof LivingEntity living ? living : null;
    }

    /**
     * Arrows bounce off instead of hitting. Only Piercing crossbow arrows get into Glacier, none into Ember.
     *
     * Ember lets every projectile in.
     * A bounced arrow is still a hit.
     */
    @Override
    public ProjectileDeflection deflection(Projectile projectile) {
        if (!this.fightsAsGlacier() || !projectile.getType().is(EntityTypeTags.ARROWS)
                || isPiercingArrow(projectile)) {
            return super.deflection(projectile);
        }
        return (deflected, deflector, random) -> {
            ProjectileDeflection.REVERSE.deflect(deflected, deflector, random);
            this.callForHelp(projectile.getOwner());
            this.attacked(projectile.getOwner());
            this.playSound(SoundEvents.SHIELD_BLOCK, 1.0F, 1.5F);
        };
    }

    /**
     * Called by the melee goal when in reach. Starts an attack, the damage comes when the arms land.
     *
     * Ember doesn't melee, and MarbleFade's attacks come from its hunt.
     */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!this.isGlacier() || this.isEnraged()) {
            return false;
        }
        if (target != this.tetherTarget) {
            return this.startSwipe(target);
        }
        return this.startSlam();
    }

    boolean startSlam() {
        if (this.slamCooldown > 0 || this.swipeTick > 0 || this.slamTick > 0) {
            return false;
        }
        this.slamCooldown = SLAM_COOLDOWN;
        this.slamTick = 1;
        this.leapSlam = false;
        this.markedSlam = this.marked;
        this.level().broadcastEntityEvent(this, ATTACK_EVENT);
        this.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 0.6F);
        return true;
    }

    private boolean startSwipe(Entity target) {
        if (this.swipeCooldown > 0 || this.slamTick > 0) {
            return false;
        }
        this.swipeCooldown = SWIPE_COOLDOWN;
        this.swipeTick = 1;
        this.swipeVictim = target;
        this.swipeLeft = !this.swipeLeft;
        this.level().broadcastEntityEvent(this, this.swipeLeft ? SWIPE_LEFT_EVENT : SWIPE_RIGHT_EVENT);
        return true;
    }

    /** Hits the target if it is still in reach: damage, frosted screen and 2 seconds of slowness. */
    private void swipeHit(ServerLevel level) {
        Vec3 ahead = this.position().add(Vec3.directionFromRotation(0.0F, this.yBodyRot).scale(1.6));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, ahead.x, ahead.y + 1.4, ahead.z, 3, 0.7, 0.1, 0.7, 0.0);
        level.sendParticles(ParticleTypes.SNOWFLAKE, ahead.x, ahead.y + 1.4, ahead.z, 30, 0.8, 0.3, 0.8, 0.05);
        this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.6F);
        this.swipeStrike(level);
    }

    /**
     * They got away.
     * Shove them straight back, on top of the normal hit knockback.
     * Send the shove to players.
     * Thaws in 2 seconds.
     */
    private void swipeStrike(ServerLevel level) {
        if (!(this.swipeVictim instanceof LivingEntity victim) || !victim.isAlive()
                || !this.getBoundingBox().inflate(1.5).intersects(victim.getBoundingBox())
                || !this.hasLineOfSight(victim)) {
            return;
        }
        float base = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * SWIPE_DAMAGE;
        float damage = base / 2.0F + this.random.nextInt(Math.max(1, (int) base));
        DamageSource source = this.damageSources().mobAttack(this);
        if (victim.hurt(source, damage)) {
            Vec3 away = victim.position().subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize();
            double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            victim.setDeltaMovement(victim.getDeltaMovement().add(away.x * SWIPE_PUSH * strength,
                    SWIPE_LIFT * strength, away.z * SWIPE_PUSH * strength));
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this);
            victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 80));
            this.playSound(SoundEvents.PLAYER_HURT_FREEZE, 1.0F, 1.0F);
            EnchantmentHelper.doPostAttackEffects(level, victim, source);
        }
    }

    private void tickSwipe() {
        if (this.swipeCooldown > 0) {
            this.swipeCooldown--;
        }
        if (this.swipeTick == 0) {
            return;
        }
        if (this.swipeTick == SWIPE_HIT_TICK && this.level() instanceof ServerLevel level && this.isAlive()) {
            this.swipeHit(level);
        }
        if (++this.swipeTick > SWIPE_LENGTH) {
            this.swipeTick = 0;
        }
    }

    /** Ticks into the current arm swipe, 0 when not swiping. */
    public int getSwipeTick() {
        return this.swipeTick;
    }

    public boolean isSwipeLeft() {
        return this.swipeLeft;
    }

    /**
     * The arms are already up, bring them down.
     */
    @Override
    public void handleEntityEvent(byte id) {
        if (id == ATTACK_EVENT) {
            this.slamTick = 1;
            this.leapSlam = false;
        } else if (id == LEAP_LAND_EVENT) {
            this.slamTick = SLAM_IMPACT_TICK - LEAP_SWING_TICKS;
            this.leapSlam = true;
        } else if (id == STOMP_EVENT) {
            this.stompSpot = this.position();
            this.stompedAt = this.tickCount;
        } else if (id == CAST_EVENT) {
            this.castTick = 1;
        } else if (id == CAST_CANCEL_EVENT) {
            this.castTick = 0;
        } else if (id == SWIPE_RIGHT_EVENT || id == SWIPE_LEFT_EVENT) {
            this.swipeTick = 1;
            this.swipeLeft = id == SWIPE_LEFT_EVENT;
        } else {
            super.handleEntityEvent(id);
        }
    }

    /**
     * Too long ago to bother.
     * The fused golem keeps wailing like a ghast.
     * Frost or fire where they walk.
     * Only when the ground under it has changed, and now and then to keep standing frost alive.
     * Only light ground already left behind, never where it stands or is heading.
     * Warning ring under a marked player while the arms are still going up.
     * Leaps and slams take turns.
     * The tether only breaks once a slam catches the holder.
     */
    @Override
    public void aiStep() {
        super.aiStep();
        if (this.twinPending && this.isAlive() && this.level() instanceof ServerLevel twinLevel) {
            this.twinPending = false;
            this.spawnTwin(twinLevel, twinLevel.getCurrentDifficultyAt(this.blockPosition()));
        }
        if (this.level().isClientSide && this.isAlive() && !this.isInvisible()) {
            if (this.getType() == ModEntities.GLACIER.get()) {
                this.frostAroundHead();
                if (this.isEnraged()) {
                    this.chargeSparks();
                    this.fireFlare();
                }
            } else {
                this.fireFlare();
                this.chargeSparks();
                if (this.isEnraged()) {
                    this.frostAroundHead();
                }
            }
        }
        if (this.level() instanceof ServerLevel level && this.isAlive() && this.getTransformTicks() > 0) {
            this.tickTransform(level);
        }
        this.tickSwipe();
        this.tickCast();
        if (this.leapCooldown > 0) {
            this.leapCooldown--;
        }
        if (this.dashWait > 0 && --this.dashWait == 0) {
            this.dashTarget = null;
        }
        if (this.level().isClientSide && this.isAlive() && this.isDashing()) {
            this.dashTrail();
        }
        if (this.level() instanceof ServerLevel level && this.waveTick > 0) {
            this.stompWave(level);
        }
        if (this.level().isClientSide && this.isAlive()) {
            this.stompGather();
        }
        if (this.stompCooldown > 0) {
            this.stompCooldown--;
        }
        if (this.gapDashCooldown > 0) {
            this.gapDashCooldown--;
        }
        if (this.barrageCooldown > 0) {
            this.barrageCooldown--;
        }
        if (this.level().isClientSide && this.isAlive()) {
            this.barrageSparks();
        }
        if (this.groupLeapCooldown > 0) {
            this.groupLeapCooldown--;
        }
        if (!this.level().isClientSide && this.isAlive() && this.isEnraged() && this.tickCount % 80 == 0) {
            this.cry();
        }
        this.tickTrails();
        if (this.slamCooldown > 0) {
            this.slamCooldown--;
        }
        if (this.slamTick == 0) {
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel && this.isAlive()) {
            if (this.markedSlam && this.slamTick < SLAM_IMPACT_TICK && this.tetherTarget != null) {
                this.warningRing(serverLevel, this.tetherTarget);
            }
            int sinceImpact = this.slamTick - SLAM_IMPACT_TICK;
            if (sinceImpact == 0) {
                boolean hitHolder = this.slamImpact(serverLevel);
                if (this.isEnraged()) {
                    this.huntAttacks++;
                    this.huntIdleTicks = 0;
                    this.nextJump = !this.leapSlam;
                }
                if (hitHolder || this.markedSlam) {
                    this.resetTether();
                }
                this.markedSlam = false;
            }
            if (sinceImpact >= 0 && sinceImpact < SHOCKWAVE_TICKS) {
                this.shockwaveRing(serverLevel, this.slamRadius() * (sinceImpact + 1) / SHOCKWAVE_TICKS);
            }
        } else if (this.level().isClientSide && this.isEnraged() && this.slamTick - SLAM_IMPACT_TICK == 2) {
            // The slam's ring of flame, drawn here from where the server says the slam landed
            Vector3f offset = this.getSlamOffset();
            Vec3 centre = this.position().add(offset.x(), offset.y(), offset.z());
            this.flameTrail.addAll(TrailZones.ring(centre, RING_RADIUS, RING_POINTS), this.level().getGameTime());
        }
        if (++this.slamTick > SLAM_LENGTH) {
            this.slamTick = 0;
        }
    }

    /**
     * Frost or fire where it walks. Nothing is placed in the world: the ground it has left is remembered for a
     * while, drawn as particles on the client, and the flame also withers whoever stands in it on the server.
     * Frost goes only where the Glacier walks, flame only where Ember does, and MarbleFade leaves both.
     */
    private void tickTrails() {
        if (!this.isAlive()) {
            return;
        }
        long now = this.level().getGameTime();
        if (this.onGround()) {
            int key = TrailZones.footprintKey(this.getBoundingBox());
            boolean moved = key != this.footprintKey;
            if (this.fightsAsGlacier() && (moved || this.tickCount % 20 == 0)) {
                this.frostTrail.addAll(TrailZones.under(this.getBoundingBox()), now);
            }
            if (moved && (!this.isGlacier() || this.isEnraged())) {
                // Only the ground already left behind, never where it stands or is heading
                Set<BlockPos> footprint = TrailZones.under(this.getBoundingBox());
                this.lastFootprint.removeAll(footprint);
                this.flameTrail.addAll(this.lastFootprint, now);
                this.lastFootprint = footprint;
            }
            this.footprintKey = key;
        }
        this.frostTrail.prune(now);
        this.flameTrail.prune(now);
        if (this.level().isClientSide) {
            this.trailParticles();
        } else if (this.tickCount % FLAME_CHECK_TICKS == 0 && this.level() instanceof ServerLevel level) {
            this.witherInFlames(level);
        }
    }

    /** Snow lying on the frost and flames rising from the fire. */
    private void trailParticles() {
        for (BlockPos pos : this.frostTrail.positions()) {
            if (this.random.nextInt(5) == 0) {
                this.level().addParticle(ParticleTypes.SNOWFLAKE, pos.getX() + this.random.nextDouble(),
                        pos.getY() + 0.05, pos.getZ() + this.random.nextDouble(), 0.0, 0.01, 0.0);
            }
        }
        for (BlockPos pos : this.flameTrail.positions()) {
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(ModEntities.CINDERBLIGHT_PARTICLE.get(), pos.getX() + this.random.nextDouble(),
                        pos.getY() + 0.3 + this.random.nextDouble() * 0.6, pos.getZ() + this.random.nextDouble(),
                        0.0, 0.02, 0.0);
            }
        }
    }

    /** Withers everything but the golems that is standing in the flame. */
    private void witherInFlames(ServerLevel level) {
        if (this.flameTrail.isEmpty()) {
            return;
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, this.flameTrail.bounds(),
                e -> e.isAlive() && !(e instanceof GolemBoss))) {
            if (!this.flameTrail.touches(victim.getBoundingBox())) {
                continue;
            }
            // Only top up a nearly finished effect: renewing it every time would stop it ever dealing damage
            MobEffectInstance current = victim.getEffect(MobEffects.WITHER);
            if (current == null || current.getDuration() < 20) {
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, FLAME_WITHER_TICKS,
                        FLAME_WITHER_AMPLIFIER), this);
            }
        }
    }

    private void warningRing(ServerLevel level, LivingEntity target) {
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2 * i / 16 + this.slamTick * 0.2;
            level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX() + Math.cos(angle) * 1.5,
                    target.getY() + 0.15, target.getZ() + Math.sin(angle) * 1.5, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private double slamRadius() {
        return this.isEnraged() ? RAGE_SLAM_RADIUS : SLAM_RADIUS;
    }

    public boolean isSlamLanded() {
        return this.slamTick >= SLAM_IMPACT_TICK;
    }

    /** Where the slam lands, relative to the golem. */
    public Vector3f getSlamOffset() {
        return this.entityData.get(DATA_SLAM_OFFSET);
    }

    /** Snow drifting down around the ice golem's head. */
    public boolean isLeapSlam() {
        return this.leapSlam;
    }

    public int getLeapPhase() {
        return this.entityData.get(DATA_LEAP);
    }

    /** The fused golem doesn't take fall damage from its own leaps. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return !this.fightsAsGlacier() && super.causeFallDamage(distance, multiplier, source);
    }

    /** Players it can see nearby, and mobs that are after it. */
    List<LivingEntity> leapEnemies() {
        return this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(LEAP_SENSE_RANGE),
                e -> (e instanceof Player || e instanceof Mob mob && mob.getTarget() == this)
                        && !(e instanceof GolemBoss) && this.canHoldTether(e)
                        && this.distanceTo(e) <= LEAP_SENSE_RANGE && this.getSensing().hasLineOfSight(e));
    }


    /**
     * Thicker once fused: the head is where the ice holds on.
     */
    private void frostAroundHead() {
        for (int i = 0; i < (this.isEnraged() ? 6 : 2); i++) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double radius = 0.3 + this.random.nextDouble() * 0.6;
            this.level().addParticle(ParticleTypes.SNOWFLAKE,
                    this.getX() + Math.cos(angle) * radius,
                    this.getEyeY() + 0.2 + this.random.nextDouble() * 0.7,
                    this.getZ() + Math.sin(angle) * radius,
                    0.0, -0.02, 0.0);
        }
    }

    /** Flames streaming off Ember's back and legs, opposite to the way it is moving. */
    private void fireFlare() {
        double dx = this.getX() - this.xo;
        double dz = this.getZ() - this.zo;
        double speed = Math.sqrt(dx * dx + dz * dz);
        if (speed < 0.02) {
            return;
        }
        dx /= speed;
        dz /= speed;
        for (int i = 0; i < 6; i++) {
            double back = 0.7 + this.random.nextDouble() * 0.8;
            double side = (this.random.nextDouble() - 0.5) * 1.2;
            this.level().addParticle(i == 0 ? ParticleTypes.LARGE_SMOKE : ModEntities.CINDERBLIGHT_PARTICLE.get(),
                    this.getX() - dx * back - dz * side,
                    this.getY() + 0.1 + this.random.nextDouble() * 1.4,
                    this.getZ() - dz * back + dx * side,
                    -dx * 0.05, 0.02, -dz * 0.05);
        }
    }

    /** Ticks into the current slam, 0 when not slamming. */
    public int getSlamTick() {
        return this.slamTick;
    }

    /**
     * Hits everything around the spot just in front of the golem's feet, or around a marked player
     * wherever they are. Returns whether the tether holder was hit.
     *
     * No shield, no grace period: the mark always lands.
     * Straight up and floating down, instead of being thrown away.
     * Send the toss to players.
     * Frosted screen, no damage.
     */
    private boolean slamImpact(ServerLevel level) {
        LivingEntity holder = this.tetherTarget;
        LivingEntity markedVictim = this.markedSlam ? holder : null;
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        this.slamCentre = markedVictim != null ? markedVictim.position() : this.position().add(forward.scale(1.5));
        this.entityData.set(DATA_SLAM_OFFSET, this.slamCentre.subtract(this.position()).toVector3f());

        float base = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        AABB area = new AABB(this.slamCentre, this.slamCentre).inflate(this.slamRadius(), 2.0, this.slamRadius());
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> !(e instanceof GolemBoss) && e.isAlive());
        if (markedVictim != null && !victims.contains(markedVictim)) {
            victims.add(markedVictim);
        }

        boolean hitHolder = false;
        List<LivingEntity> launched = new ArrayList<>();
        for (LivingEntity victim : victims) {
            Vec3 away = victim.position().subtract(this.slamCentre).multiply(1.0, 0.0, 1.0);
            if (victim == markedVictim) {
                victim.stopUsingItem();
                victim.invulnerableTime = 0;
            } else if (away.length() > this.slamRadius() || !this.hasLineOfSight(victim)) {
                continue;
            }
            float damage = (int) base > 0 ? base / 2.0F + this.random.nextInt((int) base) : base;
            DamageSource source = this.damageSources().mobAttack(this);
            if (victim.hurt(source, damage)) {
                hitHolder |= victim == holder;
                double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                Vec3 push = away.normalize().scale(SLAM_PUSH * strength);
                double lift = SLAM_LIFT * strength;
                if (this.leapSlam) {
                    victim.setDeltaMovement(0.0, LEAP_LAUNCH_SPEED * strength, 0.0);
                    victim.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, LEAP_SLOW_FALL_TICKS), this);
                    if (strength > 0.0 && launched.size() < MAX_SPEARS) {
                        launched.add(victim);
                    }
                } else {
                    victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, lift, push.z));
                }
                victim.hurtMarked = true;
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 130));
                EnchantmentHelper.doPostAttackEffects(level, victim, source);
            }
        }

        this.slamSound(level, SoundEvents.MACE_SMASH_GROUND_HEAVY, 2.0F, 0.8F);
        this.slamSound(level, SoundEvents.GLASS_BREAK, 1.5F, 0.5F);
        level.sendParticles(ParticleTypes.EXPLOSION, this.slamCentre.x, this.slamCentre.y + 0.2, this.slamCentre.z,
                1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.slamCentre.x, this.slamCentre.y + 0.3, this.slamCentre.z,
                60, 1.0, 0.2, 1.0, 0.15);
        if (!launched.isEmpty()) {
            this.spearTheLaunched(launched);
        }
        if (this.leapSlam && this.isEnraged()) {
            this.pickDashTarget(launched);
        }
        this.glacierBurst(level);
        if (this.isEnraged()) {
            this.emberSlam(level);
        }
        return hitHolder;
    }

    /**
     * What the last stand adds to the slam: crimson fireballs and a ring of Cinderblight left burning.
     *
     * The look of withering: black smoke, ink and dark swirls boiling up out of the impact.
     */
    private void emberSlam(ServerLevel level) {
        double x = this.slamCentre.x, y = this.slamCentre.y, z = this.slamCentre.z;
        level.sendParticles(ModEntities.CINDER_BLAST.get(), x, y + 1.0, z, 8, 1.6, 0.8, 1.6, 0.0);
        level.sendParticles(ModEntities.CINDERBLIGHT_PARTICLE.get(), x, y + 0.5, z, 120, 1.5, 0.4, 1.5, 0.3);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.6, z, 120, 2.2, 0.7, 2.2, 0.06);
        level.sendParticles(ParticleTypes.SQUID_INK, x, y + 0.4, z, 80, 2.0, 0.4, 2.0, 0.12);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF1A0A10),
                x, y + 1.0, z, 150, 2.5, 1.0, 2.5, 1.0);
        this.slamSound(level, SoundEvents.WITHER_BREAK_BLOCK, 1.5F, 0.7F);
        this.flameTrail.addAll(TrailZones.ring(this.slamCentre, RING_RADIUS, RING_POINTS), level.getGameTime());
        this.slamSound(level, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.7F);
        this.slamSound(level, SoundEvents.BUCKET_EMPTY_LAVA, 2.0F, 0.6F);
    }

    /** A column of frost, flying ice and a second layer of sound. */
    private void glacierBurst(ServerLevel level) {
        double x = this.slamCentre.x, y = this.slamCentre.y, z = this.slamCentre.z;
        level.sendParticles(ParticleTypes.EXPLOSION, x, y + 0.5, z, 6, 1.8, 0.3, 1.8, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, x, y + 0.3, z, 50, 1.5, 0.2, 1.5, 0.12);
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 1.5, z, 150, 0.6, 1.6, 0.6, 0.12);
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, x, y + 0.5, z, 80, 2.0, 0.4, 2.0, 0.2);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                x, y + 1.0, z, 120, 1.2, 0.8, 1.2, 0.5);
        level.sendParticles(ParticleTypes.END_ROD, x, y + 0.4, z, 30, 0.3, 0.2, 0.3, 0.18);
        this.slamSound(level, SoundEvents.AMETHYST_BLOCK_BREAK, 2.0F, 0.5F);
        this.slamSound(level, SoundEvents.PLAYER_HURT_FREEZE, 2.0F, 0.6F);
        this.slamSound(level, SoundEvents.TRIDENT_THUNDER.value(), 0.6F, 1.6F);
    }

    /** Played where the slam lands, which for a marked player can be far from the golem. */
    private void slamSound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, this.slamCentre.x, this.slamCentre.y, this.slamCentre.z, sound,
                this.getSoundSource(), volume, pitch);
    }

    /** One ring of the expanding shockwave: chunks of the ground, broken ice and frost. */
    private void shockwaveRing(ServerLevel level, double radius) {
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
        int points = (int) (radius * 10);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = this.slamCentre.x + Math.cos(angle) * radius;
            double z = this.slamCentre.z + Math.sin(angle) * radius;
            double y = this.slamCentre.y;
            BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.2, z));
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                        x, y + 0.1, z, 3, 0.15, 0.1, 0.15, 0.1);
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ice),
                    x, y + 0.2, z, 1, 0.1, 0.1, 0.1, 0.1);
            if (this.isEnraged() && i % 2 == 0) {
                level.sendParticles(ModEntities.CINDERBLIGHT_PARTICLE.get(), x, y + 0.2, z, 1, 0.0, 0.2, 0.0, 0.05);
            }
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.2, z, 1, 0.0, 0.1, 0.0, 0.02);
            }
        }
    }

    /** MarbleFade's follow up to a leap slam: a spear for everyone it threw into the air. */
    private void spearTheLaunched(List<LivingEntity> launched) {
        this.aimVolley(launched);
        this.castTick = 1;
        this.level().broadcastEntityEvent(this, CAST_EVENT);
    }

    /**
     * Someone has stepped in close while it was winding up for those further off: deal with them.
     * Nobody left to throw at.
     */
    private void tickCast() {
        if (this.castCooldown > 0) {
            this.castCooldown--;
        }
        if (this.castTick == 0) {
            return;
        }
        if (!this.level().isClientSide && this.isAlive() && this.castTick <= CAST_THROW_TICK) {
            this.volley.removeIf(target -> !this.canHoldTether(target));
            if (!this.fightsAsGlacier() && this.castTick % 5 == 0 && this.volley.stream().noneMatch(this::isClose)
                    && this.playersInSight().stream().anyMatch(this::isClose)) {
                this.aimVolley(this.pickVolley());
            }
            if (this.volley.isEmpty()) {
                this.castTick = 0;
                this.level().broadcastEntityEvent(this, CAST_CANCEL_EVENT);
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
            this.playSound(SoundEvents.BUCKET_FILL_LAVA, 2.0F, 0.6F);
            this.playSound(SoundEvents.BLAZE_SHOOT, 0.6F, 0.5F);
            this.playSound(SoundEvents.LAVA_AMBIENT, 1.2F, 0.8F);
        }
        if (LAVA_POP_TICKS.contains(tick)) {
            this.playSound(SoundEvents.LAVA_POP, 1.2F + heat, 0.6F + heat);
        }
        if (WHOOSH_TICKS.contains(tick)) {
            this.playSound(SoundEvents.BLAZE_SHOOT, 0.4F + heat * 1.6F, 0.5F + heat * 1.2F);
        }
        if (HUM_TICKS.contains(tick)) {
            this.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8F + heat, 0.6F + heat * 1.1F);
        }
        if (tick == CLIMAX_TICK) {
            this.playSound(SoundEvents.FIRECHARGE_USE, 3.0F, 0.5F);
            this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 1.7F);
            this.playSound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 3.0F, 1.4F);
        }
    }

    /** Ember, before the fusion: kneels and lobs its spears into the sky to rain back around its targets. */
    public boolean isMortar() {
        return !this.fightsAsGlacier();
    }

    /**
     * Dealt round the targets. Each one's first spear is aimed true, the rest land round about.
     * Turning down one after another, so they keep coming.
     */
    private void throwMortar() {
        for (int i = 0; i < MORTAR_SPEARS; i++) {
            LivingEntity target = this.volley.get(i % this.volley.size());
            Vec3 from = this.position().add(mortarOffset(this.yBodyRot, i));
            CinderBolt bolt = new CinderBolt(this, mortarAim(this.yBodyRot, i), this.level());
            bolt.setPos(from);
            bolt.lob(target, MORTAR_DIVE_AFTER + i * MORTAR_STAGGER, i < this.volley.size() ? 0.0 : MORTAR_SCATTER);
            this.level().addFreshEntity(bolt);
        }
        this.playSound(SoundEvents.TRIDENT_THROW.value(), 3.0F, 0.5F);
        this.playSound(SoundEvents.BLAZE_SHOOT, 3.0F, 0.5F);
    }

    /** Where each of the sky-bound spears is held, relative to the feet. */
    public static Vec3 mortarOffset(float bodyYaw, int index) {
        double across = index - (MORTAR_SPEARS - 1) / 2.0;
        Vec3 right = Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F);
        return right.scale(across * 0.75).add(0.0, 3.6 - Math.abs(across) * 0.2, 0.0);
    }

    /** Which way it points: up, leaning a little forward and fanned out. */
    public static Vec3 mortarAim(float bodyYaw, int index) {
        double across = index - (MORTAR_SPEARS - 1) / 2.0;
        return Vec3.directionFromRotation(0.0F, bodyYaw).scale(0.15)
                .add(Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F).scale(across * 0.14))
                .add(0.0, 1.0, 0.0).normalize();
    }

    private void throwVolley() {
        if (this.isMortar()) {
            this.throwMortar();
            return;
        }
        for (int i = 0; i < this.volley.size(); i++) {
            LivingEntity target = this.volley.get(i);
            Vec3 from = this.position().add(this.spearPosition(this.yBodyRot, i));
            Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(from).normalize();
            CinderBolt bolt = new CinderBolt(this, aim, this.level());
            bolt.setPos(from);
            bolt.setHomingTarget(target);
            this.level().addFreshEntity(bolt);
        }
        this.playSound(SoundEvents.TRIDENT_THROW.value(), 2.0F, 0.6F);
        this.playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 0.5F);
    }

    /**
     * Where each spear is held, relative to the feet of a golem facing this way. The first is in the right
     * hand, over the shoulder, and the rest hang in a row above the head.
     */
    public static Vec3 spearOffset(float bodyYaw, int index) {
        Vec3 ahead = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F);
        return ahead.scale(0.4).add(right.scale(0.9 - 0.45 * index)).add(0.0, index == 0 ? 2.95 : 4.0, 0.0);
    }

    /** {@link #spearOffset} for this golem: MarbleFade is the taller, so holds them higher. */
    public Vec3 spearPosition(float bodyYaw, int index) {
        return spearOffset(bodyYaw, index).add(0.0, this.fightsAsGlacier() ? 0.7 : 0.0, 0.0);
    }

    /** Sparks drawn in from all around to the spear while it charges. */
    private void chargeSparks() {
        if (this.castTick == 0 || this.castTick > CAST_THROW_TICK) {
            return;
        }
        Vec3 spear = this.position().add(this.isMortar()
                ? mortarOffset(this.yBodyRot, MORTAR_SPEARS / 2) : this.spearPosition(this.yBodyRot, 0));
        for (int i = 0; i < 1 + this.castTick / 15; i++) {
            Vec3 from = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian())
                    .normalize().scale(1.2);
            this.level().addParticle(ModEntities.CINDERBLIGHT_PARTICLE.get(), spear.x + from.x, spear.y + from.y,
                    spear.z + from.z, -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
    }

    /** Ticks into the current throw, 0 when not throwing. */
    public int getCastTick() {
        return this.castTick;
    }


    /** Boss bar. */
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
        this.bossEvent.setName(this.barName());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Enraged", this.isEnraged());
        tag.putInt("Transform", this.getTransformTicks());
    }

    /**
     * Saved while hanging in a barrage.
     */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_ENRAGED, tag.getBoolean("Enraged"));
        this.entityData.set(DATA_TRANSFORM, tag.getInt("Transform"));
        if (this.isEnraged() && this.getTransformTicks() == 0) {
            this.setNoGravity(false);
        }
        this.bossEvent.setName(this.barName());
    }

    /** Seen from as far off as its barrage darkens the view. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 208.0 * 208.0;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }
}
