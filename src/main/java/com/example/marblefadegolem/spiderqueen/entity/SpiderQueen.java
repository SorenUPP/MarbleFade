package com.example.marblefadegolem.spiderqueen.entity;

import com.example.marblefadegolem.spiderqueen.registry.SpiderQueenRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The broodmother. She never bites: she spits web to pin her prey, and calls her young when she is hit. */
public class SpiderQueen extends Monster {
    private static final int HITS_PER_BROOD = 10;
    private static final int CAVE_YOUNG = 3;
    /** Ticks left of rearing up to spit, and of squatting to drop her young. Synced for the animation. */
    private static final EntityDataAccessor<Integer> DATA_AIM =
            SynchedEntityData.defineId(SpiderQueen.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BROOD =
            SynchedEntityData.defineId(SpiderQueen.class, EntityDataSerializers.INT);

    private final ServerBossEvent bossEvent =
            new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    /** Hits taken towards the next brood. */
    private int hits;

    public SpiderQueen(EntityType<? extends SpiderQueen> type, Level level) {
        super(type, level);
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 150.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.STEP_HEIGHT, 1.2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_AIM, 0);
        builder.define(DATA_BROOD, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WebAttackGoal(this));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, Spiderling.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int aiming() {
        return this.entityData.get(DATA_AIM);
    }

    public int brooding() {
        return this.entityData.get(DATA_BROOD);
    }

    void startAiming(int ticks) {
        this.entityData.set(DATA_AIM, ticks);
    }

    void startBrooding(int ticks) {
        this.entityData.set(DATA_BROOD, ticks);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            if (this.aiming() > 0) {
                this.startAiming(this.aiming() - 1);
            }
            if (this.brooding() > 0) {
                this.startBrooding(this.brooding() - 1);
            }
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        }
    }

    /** Hits only count while none of her young are left, so there is never more than one brood about. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && this.isAlive() && this.level() instanceof ServerLevel level
                && source.getEntity() instanceof LivingEntity attacker && attacker != this
                && !(attacker instanceof Spiderling) && !this.hasYoung(level) && ++this.hits >= HITS_PER_BROOD) {
            this.hits = 0;
            this.brood(level, attacker);
        }
        return hurt;
    }

    private boolean hasYoung(ServerLevel level) {
        return !level.getEntitiesOfClass(Spiderling.class, this.getBoundingBox().inflate(48.0),
                young -> young.isAlive() && young.isChildOf(this)).isEmpty();
    }

    /** Small cave spiders at her sides and one armored spider behind her. */
    private void brood(ServerLevel level, LivingEntity attacker) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.yBodyRot);
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        for (int i = 0; i < CAVE_YOUNG; i++) {
            // Right, left, then right again further back
            double side = i % 2 == 0 ? 1.0 : -1.0;
            this.drop(level, SpiderQueenRegistry.SPIDERLING.get(),
                    right.scale(side * 2.0).subtract(forward.scale(i)), attacker);
        }
        this.drop(level, SpiderQueenRegistry.ARMORED_SPIDERLING.get(), forward.scale(-2.8), attacker);
        this.startBrooding(15);
        this.playSound(SoundEvents.TURTLE_EGG_CRACK, 2.0F, 0.7F);
    }

    private void drop(ServerLevel level, EntityType<Spiderling> kind, Vec3 offset, LivingEntity attacker) {
        Spiderling young = kind.create(level);
        if (young == null) {
            return;
        }
        Vec3 at = this.position().add(offset).add(0.0, 0.3, 0.0);
        young.moveTo(at.x, at.y, at.z, this.getYRot(), 0.0F);
        if (!level.noCollision(young)) {
            // No room beside her: it starts under her instead
            young.moveTo(this.getX(), this.getY() + 0.1, this.getZ(), this.getYRot(), 0.0F);
        }
        young.bornTo(this);
        young.setTarget(attacker);
        young.setDeltaMovement(offset.normalize().scale(0.25).add(0.0, 0.3, 0.0));
        level.addFreshEntity(young);
        level.sendParticles(ParticleTypes.POOF, young.getX(), young.getY() + 0.2, young.getZ(), 8,
                0.2, 0.15, 0.2, 0.02);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Hits", this.hits);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.hits = tag.getInt("Hits");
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

    /** Webs never hold their own spinner. */
    @Override
    public void makeStuckInBlock(BlockState state, Vec3 multiplier) {
        if (!state.is(Blocks.COBWEB)) {
            super.makeStuckInBlock(state, multiplier);
        }
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.POISON) && super.canBeAffected(effect);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SPIDER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SPIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SPIDER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F + this.random.nextFloat() * 0.1F;
    }
}
