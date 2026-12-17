package com.example.marblefadegolem.harrow.entity;

import net.minecraft.ChatFormatting;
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
 * Harrow, a much weaker Glacier held back by its chains. Fights with its hands and a crystal from its back, and
 * at half health screams and turns: dark red, tearing the long shard from its back to fight with as a great sword.
 */
public class ChainedGolem extends Monster {
    /** Tag on the boss bar name that tells the client to draw the crystal bar. */
    public static final String BAR = "marblefadegolem:crystal_bar";
    /** The same, once he has turned. */
    public static final String CORRUPT_BAR = "marblefadegolem:corrupt_bar";
    private static final EntityDataAccessor<Integer> DATA_MOVE =
            SynchedEntityData.defineId(ChainedGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CORRUPTED =
            SynchedEntityData.defineId(ChainedGolem.class, EntityDataSerializers.BOOLEAN);
    /** How far off players hear its last words. */
    private static final double LAST_WORDS_RANGE = 48.0;
    /** Ticks between two cries, so quick hits don't pile them up. */
    private static final int CRY_EVERY = 30;

    private int nextCry;
    /** Ticks into the current move, counted on both sides. */
    private int moveTick;
    /** Made on first use: the goals ask for it before this class's fields are set up. */
    private HarrowAttacks attacks;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            barName(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);

    public ChainedGolem(EntityType<? extends ChainedGolem> type, Level level) {
        super(type, level);
        this.xpReward = 20;
    }

    private HarrowAttacks attacks() {
        if (this.attacks == null) {
            this.attacks = new HarrowAttacks(this);
        }
        return this.attacks;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 200.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0);
        builder.define(DATA_CORRUPTED, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new HarrowAttackGoal(this, this.attacks()));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    private Component barName() {
        // The bar's field initialiser runs before this entity has its synced data
        String bar = this.entityData != null && this.isCorrupted() ? CORRUPT_BAR : BAR;
        return this.getDisplayName().copy().withStyle(style -> style.withInsertion(bar));
    }

    public HarrowAttacks.Move getMove() {
        return HarrowAttacks.Move.values()[this.entityData.get(DATA_MOVE)];
    }

    public int getMoveTick() {
        return this.moveTick;
    }

    void startMove(HarrowAttacks.Move move) {
        this.moveTick = 0;
        this.entityData.set(DATA_MOVE, move.ordinal());
    }

    public boolean isCorrupted() {
        return this.entityData.get(DATA_CORRUPTED);
    }

    void corrupt() {
        this.entityData.set(DATA_CORRUPTED, true);
        this.bossEvent.setName(this.barName());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_MOVE.equals(key) && this.level().isClientSide) {
            this.moveTick = 0;
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.isAlive()) {
            return;
        }
        if (this.getMove() != HarrowAttacks.Move.NONE) {
            this.moveTick++;
        }
        if (this.level() instanceof ServerLevel level) {
            this.attacks().tick(level);
        } else if (this.isCorrupted()) {
            this.attacks().aura();
        }
    }

    /** Nothing gets through while he screams. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.getMove() == HarrowAttacks.Move.SCREAM && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        this.bossEvent.setProgress(0.0F);
        if (this.level() instanceof ServerLevel level) {
            this.speakLastWords(level);
        }
    }

    private void speakLastWords(ServerLevel level) {
        Component line = Component.translatable("chat.type.text", this.getDisplayName(),
                Component.translatable("entity.marblefadegolem.chained_golem.death_words")
                        .withStyle(ChatFormatting.ITALIC, ChatFormatting.AQUA));
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) <= LAST_WORDS_RANGE * LAST_WORDS_RANGE) {
                player.sendSystemMessage(line);
            }
        }
    }

    /** Whether the shard has left its back and is in its hand, this far into the frame. */
    public boolean hasSword(float partialTick) {
        return this.isCorrupted() && (this.getMove() != HarrowAttacks.Move.SCREAM
                || this.moveTick + partialTick >= HarrowAttacks.SCREAM_DRAW);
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
        this.bossEvent.setName(this.barName());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Corrupted", this.isCorrupted());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_CORRUPTED, tag.getBoolean("Corrupted"));
        this.bossEvent.setName(this.barName());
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
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CHAIN_STEP;
    }

    /** Every hit sounds like something shattering: glass, with crystal breaking under it, and then he mourns. */
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        super.playHurtSound(source);
        this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5F, 0.7F + this.random.nextFloat() * 0.3F);
        if (this.tickCount >= this.nextCry) {
            this.nextCry = this.tickCount + CRY_EVERY;
            // A ghast's sob, dragged down low
            this.playSound(SoundEvents.GHAST_AMBIENT, 2.0F, 0.5F + this.random.nextFloat() * 0.1F);
        }
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }
}
