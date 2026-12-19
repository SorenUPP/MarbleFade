package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Seraph, a blindfolded angel. She never walks: she hangs in the air a little above the ground and glides level
 * from place to place. In a fight she throws halos of light, calls down spears and
 * detonates circles of light on the ground. At half health she brings out the arm she keeps behind her back, at two fifths three shields
 * rise to circle her, and at a fifth she turns serious. The blow that should kill her starts her fall instead, and
 * she comes down again with her wings broken and bleeding, on her own two feet, as Anastasia, who fights with blood.
 */
public class Seraph extends Monster {
    /** Marks her boss bar, so the client draws her own in its place. */
    public static final String BAR = "marblefadegolem:seraph_bar";
    /** The same once she has fallen. */
    public static final String FALLEN_BAR = "marblefadegolem:seraph_fallen_bar";
    /** How high her toes hang above the ground. */
    public static final double HOVER = 1.2;
    /** How far down she looks for ground to hover over. */
    private static final int GROUND_SEARCH = 12;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.barName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);

    /** What her free arm is doing. */
    public static final int RESTING = 0;
    public static final int THROWING_HALO = 1;
    public static final int CALLING_SPEARS = 2;
    public static final int CHARGING_SIGIL = 3;
    public static final int CASTING_CAGE = 4;
    public static final int BEAMING = 5;
    public static final int PUNCHING = 6;
    public static final int DASHING = 7;
    public static final int SOARING = 8;
    private static final EntityDataAccessor<Integer> DATA_ATTACK =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.INT);

    /** Half health has been reached, and both her hands are free. */
    private static final EntityDataAccessor<Boolean> DATA_UNBOUND =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.BOOLEAN);

    /** A fifth of her health is left: she no longer laughs, and her eyes stay lit. */
    private static final EntityDataAccessor<Boolean> DATA_SERIOUS =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.BOOLEAN);

    /** Which of her three shields still stand, one bit each. */
    private static final EntityDataAccessor<Integer> DATA_SHIELDS =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.INT);
    /** How much each shield takes before it shatters. */
    private static final float SHIELD_HEALTH = 20.0F;
    /** How far round from its middle a shield guards, and how fast they circle, in radians. */
    private static final double SHIELD_GUARD = Math.toRadians(50.0);
    private static final double SHIELD_SPIN = 0.05;
    /** Server side only. They rise once and never come back. */
    private final float[] shieldHealth = new float[3];
    private boolean shieldsRaised;

    /** How far through her fall she is. */
    static final int FIGHTING = 0;
    static final int RINGING = 1;
    static final int GONE = 2;
    static final int PLUNGING = 3;
    static final int FALLEN = 4;
    private static final EntityDataAccessor<Integer> DATA_FALL =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.INT);
    private final SeraphFall fall = new SeraphFall(this);
    /** Ticks since she landed, kept on the client. Large for one already down when first seen. */
    private int landed = 1000;

    /** She is one of the copies summoned for the blinking beams, not the real one. */
    private static final EntityDataAccessor<Boolean> DATA_COPY =
            SynchedEntityData.defineId(Seraph.class, EntityDataSerializers.BOOLEAN);
    /** A copy's maker, server side only. */
    private Seraph maker;

    /** The middle of her tower, for the one who waits in one. Null for one called any other way. Server side only. */
    private BlockPos home;
    /** How far from there she roams in a fight, and how far she may be left before she is simply back. */
    static final double ROAM = 18.0;
    private static final double STRAYED = 26.0;
    /** How near the middle of the arena a player is before her health bar shows. */
    private static final double BAR_REACH = 29.0;

    /** How far the bound arm has come out, eased on the client. */
    private float freed;
    private float lastFreed;

    /** How far into each attack's pose she is, eased on the client, and ticks since the spear call began. */
    private float cast;
    private float lastCast;
    private float call;
    private float lastCall;
    private int callTicks;
    private float mark;
    private float lastMark;
    private int markTicks;
    private float clasp;
    private float lastClasp;

    private float punch;
    private float lastPunch;
    private int punchTicks;
    private float dash;
    private float lastDash;
    private int dashTicks;
    private float soar;
    private float lastSoar;
    /** How dark it has grown round her while she hangs in the air, on the client. Slower than the pose. */
    private float gloom;
    private float lastGloom;

    /** The follow-through of her loose parts, kept up on the client. */
    public final SeraphSway sway = new SeraphSway();
    /** The drift goal is steering her this tick. */
    boolean gliding;

    public Seraph(EntityType<? extends Seraph> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 40;
    }

    /** One that the world built her tower round remembers where the middle of it is. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        if (reason == MobSpawnType.STRUCTURE) {
            this.home = this.blockPosition();
            // Loading her out of the tower's plan would otherwise leave her with weight
            this.setNoGravity(true);
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Nullable
    BlockPos home() {
        return this.home;
    }

    /** Waiting in her tower: the bar is for those who have come up to her, and a lost fight brings her back. */
    private void keepHome() {
        if (this.home == null) {
            return;
        }
        Vec3 middle = Vec3.atBottomCenterOf(this.home);
        if (this.tickCount % 10 == 0) {
            for (ServerPlayer player : ((ServerLevel) this.level()).players()) {
                boolean near = player.getY() > middle.y - 5.0
                        && player.position().subtract(middle).horizontalDistance() < BAR_REACH;
                if (near || player == this.getTarget()) {
                    this.bossEvent.addPlayer(player);
                } else {
                    this.bossEvent.removePlayer(player);
                }
            }
        }
        if (this.getTarget() == null && !this.hasFallen() && this.entityData.get(DATA_ATTACK) == RESTING
                && this.position().distanceTo(middle) > STRAYED) {
            this.teleportTo(middle.x, middle.y, middle.z);
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private Component barName() {
        String bar = this.hasLanded() ? FALLEN_BAR : BAR;
        return this.getDisplayName().copy().withStyle(style -> style.withInsertion(bar));
    }

    /** Fallen, she goes by her own name. */
    @Override
    protected Component getTypeName() {
        return this.hasLanded() ? Component.translatable("entity.marblefadegolem.anastasia") : super.getTypeName();
    }

    /** On the ground and fighting as Anastasia. */
    public boolean hasLanded() {
        return this.entityData.get(DATA_FALL) == FALLEN;
    }

    private void dressBar() {
        this.bossEvent.setName(this.barName());
        this.bossEvent.setColor(this.hasLanded() ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
    }

    public float punchAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastPunch, this.punch);
    }

    public float gloomAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastGloom, this.gloom);
    }

    public float soarAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastSoar, this.soar);
    }

    public float dashAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastDash, this.dash);
    }

    public float dashTicks(float partialTick) {
        return this.dashTicks + partialTick;
    }

    public float punchTicks(float partialTick) {
        return this.punchTicks + partialTick;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 250.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ATTACK, RESTING);
        builder.define(DATA_UNBOUND, false);
        builder.define(DATA_SERIOUS, false);
        builder.define(DATA_COPY, false);
        builder.define(DATA_SHIELDS, 0);
        builder.define(DATA_FALL, FIGHTING);
    }

    void setFallState(int state) {
        this.entityData.set(DATA_FALL, state);
    }

    /** Her angel days are over, or ending: she no longer fights as she did. */
    public boolean hasFallen() {
        return this.entityData.get(DATA_FALL) != FIGHTING;
    }

    /** In the middle of the change, where nothing can touch her. */
    private boolean isFalling() {
        int state = this.entityData.get(DATA_FALL);
        return state != FIGHTING && state != FALLEN;
    }

    public boolean isPlunging() {
        return this.entityData.get(DATA_FALL) == PLUNGING;
    }

    /** True once she wears her fallen shape. */
    public boolean looksFallen() {
        return this.entityData.get(DATA_FALL) >= PLUNGING;
    }

    public float landedTicks(float partialTick) {
        return this.landed + partialTick;
    }

    /** The blow that would have killed her leaves her a breath, and starts the fall. */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, amount);
        if (!this.isCopy() && !this.hasFallen() && this.getHealth() <= 0.0F
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.setHealth(1.0F);
            this.setFallState(RINGING);
            this.entityData.set(DATA_SHIELDS, 0);
            this.shieldsRaised = true;
            this.fall.begin();
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return this.isFalling() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || super.isInvulnerableTo(source);
    }

    /** She is on the ground: whole again for what comes next, and no longer held up by anything. */
    void finishFall() {
        this.setFallState(FALLEN);
        this.setNoGravity(false);
        this.setInvisible(false);
        this.removeAllEffects();
        this.setHealth(this.getMaxHealth());
        this.dressBar();
    }

    public boolean hasShield(int index) {
        return (this.entityData.get(DATA_SHIELDS) & 1 << index) != 0;
    }

    /** Where a shield is on its round, in radians from east. By the world's clock, so both sides agree. */
    public double shieldAngle(int index, float partialTick) {
        return (this.level().getGameTime() % 100000L + partialTick) * SHIELD_SPIN + index * Math.PI * 2 / 3;
    }

    private void raiseShields() {
        this.shieldsRaised = true;
        java.util.Arrays.fill(this.shieldHealth, SHIELD_HEALTH);
        this.entityData.set(DATA_SHIELDS, 7);
        this.playSound(SoundEvents.BEACON_ACTIVATE, 3.0F, 1.6F);
        this.playSound(SoundEvents.ARMOR_EQUIP_GOLD.value(), 3.0F, 0.8F);
    }

    /** A blow from the side a shield is on lands on the shield instead. True if one took it. */
    private boolean shieldTakes(DamageSource source, float amount) {
        Vec3 from = source.getSourcePosition();
        if (from == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || amount <= 0.0F) {
            return false;
        }
        double toward = Math.atan2(from.z - this.getZ(), from.x - this.getX());
        for (int i = 0; i < 3; i++) {
            double off = Math.IEEEremainder(toward - this.shieldAngle(i, 0.0F), Math.PI * 2);
            if (!this.hasShield(i) || Math.abs(off) > SHIELD_GUARD) {
                continue;
            }
            this.shieldHealth[i] -= amount;
            boolean broke = this.shieldHealth[i] <= 0.0F;
            if (broke) {
                this.entityData.set(DATA_SHIELDS, this.entityData.get(DATA_SHIELDS) & ~(1 << i));
            }
            Vec3 at = this.position().add(Math.cos(toward) * 2.0, 1.8, Math.sin(toward) * 2.0);
            ((ServerLevel) this.level()).sendParticles(SeraphHalo.LIGHT, at.x, at.y, at.z, broke ? 80 : 15,
                    broke ? 0.5 : 0.2, broke ? 0.7 : 0.3, broke ? 0.5 : 0.2, 0.0);
            this.playSound(broke ? SoundEvents.GLASS_BREAK : SoundEvents.SHIELD_BLOCK, 2.0F, broke ? 0.8F : 1.5F);
            return true;
        }
        return false;
    }

    public boolean isCopy() {
        return this.entityData.get(DATA_COPY);
    }

    /** A likeness of her that only does as it is told. Not yet in the world. */
    Seraph copy() {
        Seraph copy = new Seraph(RodoviaRegistry.SERAPH.get(), this.level());
        copy.entityData.set(DATA_COPY, true);
        copy.entityData.set(DATA_UNBOUND, true);
        copy.entityData.set(DATA_SERIOUS, true);
        copy.maker = this;
        copy.setNoAi(true);
        copy.setSilent(true);
        return copy;
    }

    /** A copy bursts at the first blow. Her own magic passes it by. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.isCopy()) {
            if (!this.level().isClientSide && this.isAlive() && !(source.getEntity() instanceof Seraph)
                    && this.shieldTakes(source, amount)) {
                return false;
            }
            return super.hurt(source, amount);
        }
        if (this.level().isClientSide || source.getEntity() instanceof Seraph) {
            return false;
        }
        this.burst();
        return true;
    }

    /** A copy goes out in a puff of light. */
    void burst() {
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(SeraphHalo.LIGHT, this.getX(), this.getY() + 1.5, this.getZ(), 40, 0.5, 0.9, 0.5, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.5, this.getZ(), 15,
                    0.2, 0.6, 0.2, 0.05);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE,
                    this.getSoundSource(), 1.5F, 1.9F);
        }
        this.discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return !this.isCopy() && super.shouldBeSaved();
    }

    public boolean isSerious() {
        return this.entityData.get(DATA_SERIOUS);
    }

    public boolean isUnbound() {
        return this.entityData.get(DATA_UNBOUND);
    }

    public float freedAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastFreed, this.freed);
    }

    private void turnSerious() {
        this.entityData.set(DATA_SERIOUS, true);
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 2.0, this.getZ(), 2, 0.3, 0.3, 0.3, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.6, this.getZ(), 90,
                    0.3, 0.5, 0.3, 0.3);
        }
        this.playSound(SoundEvents.BEACON_DEACTIVATE, 3.0F, 0.6F);
        this.playSound(SoundEvents.TRIDENT_THUNDER.value(), 2.0F, 1.4F);
    }

    /** Ticks a circle of hers charges before it goes off. */
    public int sigilCharge() {
        return this.isUnbound() ? SeraphSigil.UNBOUND_CHARGE : SeraphSigil.CHARGE;
    }

    /** The turn of the fight, marked so it is not missed. */
    private void unbind() {
        this.entityData.set(DATA_UNBOUND, true);
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 2.0, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(SeraphHalo.LIGHT, this.getX(), this.getY() + 1.6, this.getZ(), 120, 0.9, 1.2, 0.9, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.6, this.getZ(), 60,
                    0.2, 0.3, 0.2, 0.2);
        }
        this.playSound(SoundEvents.BEACON_POWER_SELECT, 3.0F, 0.8F);
        this.playSound(RodoviaRegistry.SERAPH_LAUGH.get(), 3.0F, 0.9F);
    }

    void setAttack(int attack) {
        this.entityData.set(DATA_ATTACK, attack);
    }

    public float castAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastCast, this.cast);
    }

    public float callAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastCall, this.call);
    }

    public float callTicks(float partialTick) {
        return this.callTicks + partialTick;
    }

    public float markAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastMark, this.mark);
    }

    public float markTicks(float partialTick) {
        return this.markTicks + partialTick;
    }

    /** How far her hands have come together. */
    public float claspAmount(float partialTick) {
        return Mth.lerp(partialTick, this.lastClasp, this.clasp);
    }

    /** Where a raised hand is: shoulder high, out in front, and to her left (side 1) or right (side -1). */
    Vec3 castingHand(int side) {
        Vec3 ahead = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        Vec3 left = new Vec3(ahead.z, 0.0, -ahead.x);
        // Stooped, her hand is lower
        return this.position().add(0.0, this.hasLanded() ? 1.7 : 2.2, 0.0).add(ahead.scale(1.15)).add(left.scale(0.35 * side));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new SeraphFightGoal(this));
        this.goalSelector.addGoal(3, new SeraphRageGoal(this));
        this.goalSelector.addGoal(5, new SeraphDriftGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** The height she would hang at over this spot, or the spot's own if there is no ground below it. */
    double hoverHeight(Vec3 at) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        for (int down = 0; down < GROUND_SEARCH; down++) {
            BlockState state = this.level().getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                return pos.getY() + 1 + HOVER;
            }
            if (!state.getCollisionShape(this.level(), pos).isEmpty()) {
                return pos.getY() + state.getCollisionShape(this.level(), pos).max(net.minecraft.core.Direction.Axis.Y)
                        + HOVER;
            }
            pos.move(0, -1, 0);
        }
        return at.y;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.isCopy() && (this.maker == null || !this.maker.isAlive())) {
            this.discard();
        }
        // While attacking, her body stays square to where she faces, so the arm points true
        int attack = this.entityData.get(DATA_ATTACK);
        // A copy turns all of a piece, or its body would trail behind it round a circle
        if (attack != RESTING || this.isCopy()) {
            this.yBodyRot = this.yHeadRot;
        }
        if (this.level().isClientSide) {
            if (this.isPlunging()) {
                this.landed = 0;
            } else if (this.looksFallen() && this.landed < 1000) {
                this.landed++;
            }
            this.lastFreed = this.freed;
            this.freed += ((this.isUnbound() ? 1.0F : 0.0F) - this.freed) * 0.12F;
            // A copy arrives with both arms already free
            if (this.isCopy()) {
                this.freed = 1.0F;
                this.lastFreed = 1.0F;
            }
            this.lastCast = this.cast;
            this.cast += ((attack == THROWING_HALO || attack == BEAMING ? 1.0F : 0.0F) - this.cast) * 0.3F;
            this.lastCall = this.call;
            this.call += ((attack == CALLING_SPEARS ? 1.0F : 0.0F) - this.call) * 0.25F;
            // Holds its last count while the pose eases away
            if (attack == CALLING_SPEARS) {
                this.callTicks++;
            } else if (this.call < 0.02F) {
                this.callTicks = 0;
            }
            this.lastPunch = this.punch;
            this.punch += ((attack == PUNCHING ? 1.0F : 0.0F) - this.punch) * 0.3F;
            if (attack == PUNCHING) {
                this.punchTicks++;
            } else if (this.punch < 0.02F) {
                this.punchTicks = 0;
            }
            // Her copies hang in the air too, but only she brings the dark
            this.lastGloom = this.gloom;
            this.gloom = Mth.clamp(this.gloom + (attack == SOARING && !this.isCopy() ? 0.04F : -0.1F), 0.0F, 1.0F);
            this.lastSoar = this.soar;
            this.soar += ((attack == SOARING ? 1.0F : 0.0F) - this.soar) * 0.25F;
            this.lastDash = this.dash;
            this.dash += ((attack == DASHING ? 1.0F : 0.0F) - this.dash) * 0.35F;
            if (attack == DASHING) {
                this.dashTicks++;
            } else if (this.dash < 0.02F) {
                this.dashTicks = 0;
            }
            this.lastClasp = this.clasp;
            this.clasp += ((attack == CASTING_CAGE ? 1.0F : 0.0F) - this.clasp) * 0.2F;
            this.lastMark = this.mark;
            this.mark += ((attack == CHARGING_SIGIL ? 1.0F : 0.0F) - this.mark) * 0.25F;
            if (attack == CHARGING_SIGIL) {
                this.markTicks++;
            } else if (this.mark < 0.02F) {
                this.markTicks = 0;
            }
            this.sway.tick(new Vec3(this.getX() - this.xo, this.getY() - this.yo, this.getZ() - this.zo),
                    this.yBodyRot, Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
        }
    }

    /** Holds her at hover height, moving or not. At rest it also lets any sideways drift die away. */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        this.keepHome();
        if (this.isFalling()) {
            this.fall.tick();
            return;
        }
        if (this.hasFallen()) {
            // Unless she is stepping back, she stands her ground
            if (!this.gliding) {
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.6, 1.0, 0.6));
            }
            return;
        }
        // Between attacks, so none changes under way
        if (!this.isUnbound() && this.getHealth() <= this.getMaxHealth() * 0.5F
                && this.entityData.get(DATA_ATTACK) == RESTING && this.isAlive()) {
            this.unbind();
        }
        if (!this.shieldsRaised && this.getHealth() <= this.getMaxHealth() * 0.4F && this.isAlive()) {
            this.raiseShields();
        }
        if (!this.isSerious() && this.getHealth() <= this.getMaxHealth() * 0.2F
                && this.entityData.get(DATA_ATTACK) == RESTING && this.isAlive()) {
            this.turnSerious();
        }
        Vec3 motion = this.getDeltaMovement();
        // Look a little ahead, so she is already rising when she reaches a step
        double wanted = Math.max(this.hoverHeight(this.position()),
                this.hoverHeight(this.position().add(motion.x * 10.0, 1.5, motion.z * 10.0)));
        double rise = Math.max(-0.08, Math.min(0.08, (wanted - this.getY()) * 0.1));
        double drag = this.gliding ? 1.0 : 0.9;
        this.setDeltaMovement(motion.x * drag, motion.y * 0.5 + rise * 0.5, motion.z * drag);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    /** Killed for good, she leaves her blade behind: lit up, and waiting however long it takes. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!this.isCopy() && this.hasLanded()) {
            ItemEntity blade = this.spawnAtLocation(new ItemStack(RodoviaRegistry.BLADE_OF_RODOVIA.get()), 0.5F);
            if (blade != null) {
                blade.setUnlimitedLifetime();
                blade.setGlowingTag(true);
            }
        }
    }

    /** Fallen, she does not just tip over and go: she bursts. */
    @Override
    protected void tickDeath() {
        if (!this.hasLanded()) {
            super.tickDeath();
            return;
        }
        this.deathTime++;
        if (!this.level().isClientSide) {
            SeraphDeath.tick(this, this.deathTime);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        this.setAttack(RESTING);
        this.bossEvent.setProgress(0.0F);
        // She falls when she dies
        this.setNoGravity(false);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        // Only the real one has a health bar, and one in her tower hands it out herself
        if (!this.isCopy() && this.home == null) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.dressBar();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Unbound", this.isUnbound());
        if (this.home != null) {
            tag.putLong("Home", this.home.asLong());
        }
        tag.putInt("Fall", this.entityData.get(DATA_FALL));
        tag.putBoolean("Serious", this.isSerious());
        tag.putBoolean("ShieldsRaised", this.shieldsRaised);
        for (int i = 0; i < 3; i++) {
            tag.putFloat("Shield" + i, this.hasShield(i) ? this.shieldHealth[i] : 0.0F);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_UNBOUND, tag.getBoolean("Unbound"));
        this.home = tag.contains("Home") ? BlockPos.of(tag.getLong("Home")) : null;
        this.entityData.set(DATA_SERIOUS, tag.getBoolean("Serious"));
        this.shieldsRaised = tag.getBoolean("ShieldsRaised");
        int standing = 0;
        for (int i = 0; i < 3; i++) {
            this.shieldHealth[i] = tag.getFloat("Shield" + i);
            standing |= this.shieldHealth[i] > 0.0F ? 1 << i : 0;
        }
        this.entityData.set(DATA_SHIELDS, standing);
        int state = tag.getInt("Fall");
        if (state != FIGHTING) {
            // Saved part way through the change: it is simply done
            float health = this.getHealth();
            this.finishFall();
            if (state == FALLEN) {
                this.setHealth(health);
            }
        }
        this.dressBar();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return this.hasFallen() ? SoundEvents.GHAST_AMBIENT : SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }
}
