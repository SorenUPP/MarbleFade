package com.example.marblefadegolem.glacier.entity;

import net.minecraft.world.entity.item.ItemEntity;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;

/**
 * Both golem bosses, Glacier and Ember. Creeper walking speed, ricochets arrows,
 * Glacier is the brawler: it swipes with one arm, tethers its top damage dealer with a guardian style
 * eye beam (see {@link EyeTether}) and slams only the holder.
 * When Ember dies Glacier becomes MarbleFade, which hunts one enemy at a time with slams and leaps.
 * Ember is the guard: it stays by Glacier, throws cinder bolts, ignores all projectiles and
 * withers and burns whoever hits it up close.
 */
public class GolemBoss extends GolemState {
    /** Further than this is worth dashing. */
    private static final double GAP_DASH_FROM = 16.0;
    private static final double GAP_DASH_TO = 40.0;
    static final byte STOMP_EVENT = 105;
    private static final double LEAP_SENSE_RANGE = 16.0;
    static final double SHOW_RISE = 0.03;
    static final double RING_RADIUS = 4.5;
    static final byte ATTACK_EVENT = 4;

    /** A Glacier this near to a dying Ember takes its flame. */
    private static final double RAGE_RANGE = 64.0;

    /** Share of the normal damage. */
    private static final float PIERCING_ARROW_DAMAGE = 0.5F;
    static final byte SWIPE_RIGHT_EVENT = 100;
    static final byte SWIPE_LEFT_EVENT = 101;
    static final byte CAST_CANCEL_EVENT = 103;
    static final int MAX_SPEARS = 5;

    final ServerBossEvent bossEvent = new ServerBossEvent(
            barName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);

    final EyeTether tether = new EyeTether(this);
    final SlamAttack slam = new SlamAttack(this);
    final ArmSwipe swipe = new ArmSwipe(this);
    final SpearVolley spears = new SpearVolley(this);
    final StompShockwave stomp = new StompShockwave(this);
    final SpearRain barrage = new SpearRain(this);
    final LastStand lastStand = new LastStand(this);
    final Targeting threats = new Targeting(this);
    final PreyHunt hunt = new PreyHunt(this);
    final ArenaPost post = new ArenaPost(this);
    final GroundTrails trails = new GroundTrails(this);
    final AmbientParticles particles = new AmbientParticles(this);

    /** The Glacier was spawned by egg, command or dispenser and its twin is still to come. */
    private boolean twinPending;
    int leapCooldown;
    int groupLeapCooldown;
    int barrageCooldown;

    /** Waiting for the slam to finish. */
    LivingEntity dashTarget;
    private int dashWait;
    int gapDashCooldown;
    int stompCooldown = STOMP_COOLDOWN / 2;

    public GolemBoss(EntityType<? extends GolemBoss> type, Level level) {
        super(type, level);
        this.xpReward = 50;
        this.moveControl = new BackpedalControl(this);
    }

    Component barName() {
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
        if (this.getType() == GlacierRegistry.GLACIER.get()) {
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

        if (this.getType() == GlacierRegistry.GLACIER.get()) {
            this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
            this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
    }

    /**
     * Whoever Ember has its spears locked on comes first, unless Glacier is finishing a marked player.
     * Not mid-charge, so the spear goes at whoever it was wound up for.
     * Chase the holder, not whoever poked it last.
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.tether.tickGaze();
        this.tether.tickFreeze();
        this.threats.tickTargets();
        if (this.isGlacier() && this.tether.tetherTarget != null) {
            this.setTarget(this.tether.tetherTarget);
        }
        if (this.isEnraged()) {
            this.hunt.updateHunt();
        }
        if (this.slam.slamTick > 0) {
            this.getNavigation().stop();
            this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
        }
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    /** Room to step backwards: nothing in the way (a one block step is fine) and ground to land on. */
    boolean canStepBack() {
        AABB behind = this.getBoundingBox().move(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(-1.0));
        return this.level().noCollision(this, behind.move(0.0, 1.05, 0.0))
                && !this.level().noCollision(this, behind.expandTowards(0.0, -2.0, 0.0));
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
        if (spawnType == MobSpawnType.STRUCTURE) {
            this.post.claim();
        }
        if (this.getType() == GlacierRegistry.GLACIER.get() && (spawnType == MobSpawnType.SPAWN_EGG
                || spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.DISPENSER)) {
            this.twinPending = true; // the twin comes once this one has really joined the world, see BossLimit
        }
        return data;
    }

    /**
     * Three blocks to one side, or the other side, or on the same spot if both are walled in.
     */
    private void spawnTwin(ServerLevelAccessor level, DifficultyInstance difficulty) {
        GolemBoss twin = GlacierRegistry.EMBER.get().create(level.getLevel());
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
        return this.getType() == GlacierRegistry.GLACIER.get();
    }

    /** Glacier, or MarbleFade whichever twin it grew from. */
    boolean fightsAsGlacier() {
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
        // The magma cracked through its own arena does not burn the one that waits there
        if (this.post.stationed() && source.is(DamageTypes.HOT_FLOOR)) {
            return false;
        }
        this.post.struck(source.getEntity());
        this.threats.callForHelp(source.getEntity());
        this.threats.attacked(source.getEntity());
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
                this.tether.recordDamage(attacker, before - this.getHealth());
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

    boolean canHoldTether(LivingEntity entity) {
        return entity.isAlive() && entity.level() == this.level() && entity.canBeSeenAsEnemy();
    }

    /**
     * Never leave someone rooted after the golem is gone.
     *
     * Goals don't get to stop themselves once dead.
     * The death show starts.
     */
    @Override
    public void die(DamageSource source) {
        this.tether.unfreeze();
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
                    .forEach(twin -> twin.lastStand.startTransform());
        }
    }

    /** MarbleFade, the last of the two, leaves its breast behind. It lies where it fell until someone takes it. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (this.isEnraged()) {
            ItemEntity drop = this.spawnAtLocation(GlacierRegistry.SYMPHONY_OF_EMBER.get());
            if (drop != null) {
                drop.setUnlimitedLifetime();
                drop.setGlowingTag(true);
            }
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        this.tether.unfreeze();
        super.remove(reason);
    }

    /** Rooted and helpless while changing: no goals run. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || this.getTransformTicks() > 0;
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
            this.lastStand.showBursts(level, this.deathTime);
            if (this.deathTime >= DEATH_SHOW_TICKS && !this.isRemoved()) {
                this.lastStand.deathBlast(level);
                this.remove(Entity.RemovalReason.KILLED);
            }
        }
    }

    /** The nearest enemy the leap slam left standing. */
    void pickDashTarget(List<LivingEntity> launched) {
        this.dashTarget = this.hunt.preyWithin(DASH_RANGE).stream()
                .filter(e -> !launched.contains(e) && this.hasLineOfSight(e)
                        && e.position().distanceTo(this.slam.slamCentre) > this.slam.slamRadius())
                .min(Comparator.comparingDouble(this::distanceToSqr))
                .orElse(null);
        this.dashWait = this.dashTarget == null ? 0 : 60;
    }

    /** Whether the hunted one is far enough off, and in the open, to be dashed to. */
    boolean worthDashingTo(@Nullable LivingEntity prey) {
        if (prey == null || this.gapDashCooldown > 0 || this.spears.castTick > 0 || !this.onGround()
                || !this.canHoldTether(prey)) {
            return false;
        }
        double distance = this.distanceTo(prey);
        return distance >= GAP_DASH_FROM && distance <= GAP_DASH_TO && this.hasLineOfSight(prey);
    }

    public Vec3 getStompSpot() {
        return this.stomp.stompSpot;
    }

    /** Ticks since a stomp last landed, on the client. */
    public float getStompAge(float partialTick) {
        return this.tickCount - this.stomp.stompedAt + partialTick;
    }

    /** The fused golem has its own name. */
    @Override
    protected Component getTypeName() {
        return this.isEnraged()
                ? Component.translatable("entity.marblefadegolem.marblefade") : super.getTypeName();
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
            this.threats.callForHelp(projectile.getOwner());
            this.threats.attacked(projectile.getOwner());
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
        if (target != this.tether.tetherTarget) {
            return this.swipe.startSwipe(target);
        }
        return this.slam.startSlam();
    }

    /** Ticks into the current arm swipe, 0 when not swiping. */
    public int getSwipeTick() {
        return this.swipe.swipeTick;
    }

    public boolean isSwipeLeft() {
        return this.swipe.swipeLeft;
    }

    /**
     * The arms are already up, bring them down.
     */
    @Override
    public void handleEntityEvent(byte id) {
        if (id == ATTACK_EVENT) {
            this.slam.slamTick = 1;
            this.slam.leapSlam = false;
        } else if (id == LEAP_LAND_EVENT) {
            this.slam.slamTick = SLAM_IMPACT_TICK - LEAP_SWING_TICKS;
            this.slam.leapSlam = true;
        } else if (id == STOMP_EVENT) {
            this.stomp.stompSpot = this.position();
            this.stomp.stompedAt = this.tickCount;
        } else if (id == CAST_EVENT) {
            this.spears.castTick = 1;
        } else if (id == CAST_CANCEL_EVENT) {
            this.spears.castTick = 0;
        } else if (id == SWIPE_RIGHT_EVENT || id == SWIPE_LEFT_EVENT) {
            this.swipe.swipeTick = 1;
            this.swipe.swipeLeft = id == SWIPE_LEFT_EVENT;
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
            if (this.getType() == GlacierRegistry.GLACIER.get()) {
                this.particles.frostAroundHead();
                if (this.isEnraged()) {
                    this.spears.chargeSparks();
                    this.particles.fireFlare();
                }
            } else {
                this.particles.fireFlare();
                this.spears.chargeSparks();
                if (this.isEnraged()) {
                    this.particles.frostAroundHead();
                }
            }
        }
        if (this.level() instanceof ServerLevel level && this.isAlive() && this.getTransformTicks() > 0) {
            this.lastStand.tickTransform(level);
        }
        this.swipe.tickSwipe();
        this.spears.tickCast();
        if (this.leapCooldown > 0) {
            this.leapCooldown--;
        }
        if (this.dashWait > 0 && --this.dashWait == 0) {
            this.dashTarget = null;
        }
        if (this.level().isClientSide && this.isAlive() && this.isDashing()) {
            this.particles.dashTrail();
        }
        if (this.level() instanceof ServerLevel level && this.stomp.waveTick > 0) {
            this.stomp.stompWave(level);
        }
        if (this.level().isClientSide && this.isAlive()) {
            this.stomp.stompGather();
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
            this.barrage.barrageSparks();
        }
        if (this.groupLeapCooldown > 0) {
            this.groupLeapCooldown--;
        }
        if (!this.level().isClientSide && this.isAlive() && this.isEnraged() && this.tickCount % 80 == 0) {
            this.lastStand.cry();
        }
        this.trails.tickTrails();
        this.slam.tickSlam();
    }

    public boolean isSlamLanded() {
        return this.slam.slamTick >= SLAM_IMPACT_TICK;
    }

    /** Whether the slam under way ended a leap. */
    public boolean isLeapSlam() {
        return this.slam.leapSlam;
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

    /** Ticks into the current slam, 0 when not slamming. */
    public int getSlamTick() {
        return this.slam.slamTick;
    }

    /** Ember, before the fusion: kneels and lobs its spears into the sky to rain back around its targets. */
    public boolean isMortar() {
        return !this.fightsAsGlacier();
    }

    /** {@link #spearOffset} for this golem: MarbleFade is the taller, so holds them higher. */
    public Vec3 spearPosition(float bodyYaw, int index) {
        return spearOffset(bodyYaw, index).add(0.0, this.fightsAsGlacier() ? 0.7 : 0.0, 0.0);
    }

    /** Ticks into the current throw, 0 when not throwing. */
    public int getCastTick() {
        return this.spears.castTick;
    }

    /** Boss bar. */
    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        // One at its post hands its bar out itself
        if (!this.post.stationed()) {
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
        this.bossEvent.setName(this.barName());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Enraged", this.isEnraged());
        this.post.save(tag);
        tag.putInt("Transform", this.getTransformTicks());
    }

    /**
     * Saved while hanging in a barrage.
     */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_ENRAGED, tag.getBoolean("Enraged"));
        this.post.load(tag);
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
