package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.MarbleFadeGolem;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.joml.Vector3f;
import java.util.ArrayDeque;
import java.util.Deque;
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
import net.minecraft.world.phys.Vec3;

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
    /** With his speed: a glitch copy of him runs at them while he slips round behind for the real kick. */
    public static final int ILLUSION = 18;
    /**
     * With his speed: up into the air on a slant, a laser into the ground under them, and its recoil throws him
     * across to the other side for the next, three times over.
     */
    public static final int AIR_LASER = 19;
    /** The tick he leaps on, the ticks each laser fires on, and the tick he lets himself fall. */
    public static final int AIR_LEAP = 6;
    public static final int[] AIR_SHOTS = {20, 38, 56};
    public static final int AIR_FALL = 60;
    /** The highest of the moves, for the events that start them. */
    private static final int LAST_KICK = AIR_LASER;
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
    /** A laser of his has struck the ground, where BLAST_AT says. */
    private static final byte BLAST_EVENT = 101;
    private static final EntityDataAccessor<Vector3f> BLAST_AT =
            SynchedEntityData.defineId(ThuyLei.class, EntityDataSerializers.VECTOR3);
    private int blastTicks = 1000;
    /** From half his health on he moves three times as fast, and the client draws him glitching as he goes. */
    public static final float HASTE_HEALTH = 0.5F;
    private static final ResourceLocation HASTE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "thuy_lei_haste");
    private static final EntityDataAccessor<Boolean> FAST =
            SynchedEntityData.defineId(ThuyLei.class, EntityDataSerializers.BOOLEAN);
    /** Client side: where he has been, newest first, as x, y, z and the turn of his body, for the glitch to trail. */
    private static final int GHOSTS = 14;
    private final Deque<double[]> ghosts = new ArrayDeque<>();
    private static final EntityDataAccessor<Boolean> DRAGON =
            SynchedEntityData.defineId(ThuyLei.class, EntityDataSerializers.BOOLEAN);

    /** Marks his boss bar, so that the client draws its own. */
    public static final String BAR = "marblefadegolem:thuy_lei";

    @Nullable
    private net.minecraft.core.BlockPos home;
    /** The last game time anyone was near him, or -1 before he has looked. */
    private long alone = -1;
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
            case CARTWHEEL_RIGHT, CARTWHEEL_LEFT -> 32;
            case TORNADO_KICK -> 24;
            case SKY_DASH -> 14;
            case SKY_CHASE -> 56;
            case SKY_LASER -> 14;
            case PALM_FAN -> 72;
            case PHASE_SHIFT -> PhaseShift.LENGTH;
            case ILLUSION -> KickGoal.ILLUSION_LENGTH;
            case AIR_LASER -> AIR_FALL + 24;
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

    /** Server side: one of his lasers has struck the ground there. */
    void blastAt(Vec3 at) {
        this.entityData.set(BLAST_AT, at.toVector3f());
        this.level().broadcastEntityEvent(this, BLAST_EVENT);
    }

    public Vec3 blastPos() {
        return new Vec3(this.entityData.get(BLAST_AT));
    }

    public float blastTicks(float partialTick) {
        return this.blastTicks + partialTick;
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
        if (id == BLAST_EVENT) {
            this.blastTicks = 0;
        } else if (id == IMPACT_EVENT) {
            this.impactTicks = 0;
        } else if (id >= FIRST_EVENT && id < FIRST_EVENT + LAST_KICK) {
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
        this.blastTicks = Math.min(this.blastTicks + 1, 1000);
        if (this.kick != NO_KICK && ++this.kickTicks >= length(this.kick)) {
            this.kick = NO_KICK;
        }
        if (this.level().isClientSide) {
            this.trailGhosts();
        } else if (!this.isIllusion() && this.isAlive() && this.level() instanceof ServerLevel level) {
            this.keepCourt(level);
        }
    }

    /**
     * Left alone long enough, with no one near, he gathers himself: whole again, back where he stands, waiting. Kept
     * by the game's clock, so time away from the End counts too.
     */
    private void keepCourt(ServerLevel level) {
        long now = level.getGameTime();
        if (this.alone >= 0 && now - this.alone > com.example.marblefadegolem.thuylei.world.CourtEnd.ALONE
                && this.kick == NO_KICK) {
            this.rest();
            this.alone = now;
        }
        if (this.alone < 0 || com.example.marblefadegolem.thuylei.world.CourtEnd.watched(this)) {
            this.alone = now;
        }
        if (now % 20 == 0) {
            com.example.marblefadegolem.thuylei.world.CourtEnd.track(level, this, this.home());
        }
    }

    /** Whole again and back home, the fight forgotten. */
    public void rest() {
        this.setHealth(this.getMaxHealth());
        this.setTarget(null);
        this.removeAllEffects();
        this.attackers.clear();
        this.setNoGravity(false);
        this.setDeltaMovement(Vec3.ZERO);
        this.fallDistance = 0.0F;
        net.minecraft.core.BlockPos home = this.home();
        if (this.distanceToSqr(Vec3.atBottomCenterOf(home)) > 4.0) {
            this.teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
        }
        this.bossEvent.setProgress(1.0F);
    }

    /** He keeps his court whatever the difficulty. */
    @Override
    public boolean shouldDespawnInPeaceful() {
        return false;
    }

    /** Whether this is only a glitch copy of him. */
    protected boolean isIllusion() {
        return false;
    }

    /** Whether he has his speed: three times as fast, and glitching. */
    public boolean isFast() {
        return this.entityData.get(FAST);
    }

    /** Client side: where he was that many ticks ago, or nothing if that is further back than remembered. */
    @Nullable
    public double[] ghost(int ticksBack) {
        int i = 0;
        for (double[] ghost : this.ghosts) {
            if (i++ == ticksBack) {
                return ghost;
            }
        }
        return null;
    }

    private void trailGhosts() {
        if (!this.isFast() || this.isDragon()) {
            this.ghosts.clear();
            return;
        }
        this.ghosts.addFirst(new double[] {this.getX(), this.getY(), this.getZ(), this.yBodyRot});
        if (this.ghosts.size() > GHOSTS) {
            this.ghosts.removeLast();
        }
        // Stray pixels of crimson and gold shaken off him as he goes, but none while he is hidden
        double[] back = this.ghost(3);
        if (back != null && !this.isInvisible() && this.position().distanceToSqr(back[0], back[1], back[2]) > 0.25) {
            for (int i = 0; i < 3; i++) {
                boolean red = this.random.nextBoolean();
                this.level().addParticle(new DustParticleOptions(red ? GLITCH_RED : GLITCH_GOLD, 0.7F),
                        this.getX() + (this.random.nextDouble() - 0.5) * 1.2, this.getY() + this.random.nextDouble()
                                * 2.4, this.getZ() + (this.random.nextDouble() - 0.5) * 1.2, 0.0, 0.0, 0.0);
            }
        }
    }

    private static final Vector3f GLITCH_RED = new Vector3f(1.0F, 0.12F, 0.2F);
    private static final Vector3f GLITCH_GOLD = new Vector3f(0.92F, 0.66F, 0.18F);

    /** Server side: takes up or lets go of his speed as his health crosses half. */
    private void updateHaste() {
        boolean fast = this.isIllusion()
                || !this.isDragon() && this.getHealth() <= this.getMaxHealth() * HASTE_HEALTH;
        if (fast == this.isFast()) {
            return;
        }
        this.entityData.set(FAST, fast);
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (fast) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(HASTE, 2.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            if (this.level() instanceof ServerLevel level) {
                // The moment it takes him: a jolt of crimson and gold and a crackle
                level.sendParticles(new DustParticleOptions(GLITCH_RED, 1.4F), this.getX(), this.getY() + 1.2,
                        this.getZ(), 40, 0.6, 1.0, 0.6, 0.0);
                level.sendParticles(new DustParticleOptions(GLITCH_GOLD, 1.4F), this.getX(), this.getY() + 1.2,
                        this.getZ(), 40, 0.6, 1.0, 0.6, 0.0);
                level.sendParticles(new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.03F), 1.2F), this.getX(), this.getY() + 1.2, this.getZ(), 30,
                        0.5, 0.9, 0.5, 0.2);
            }
            this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.6F, 0.6F);
            this.playSound(SoundEvents.BEACON_POWER_SELECT, 1.4F, 1.8F);
        } else {
            speed.removeModifier(HASTE);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DRAGON, false);
        builder.define(FAST, false);
        builder.define(BLAST_AT, new Vector3f());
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
        this.home();
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        this.updateHaste();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!this.isIllusion()) {
            this.bossEvent.addPlayer(player);
        }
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

    /** The middle of his arena: wherever he first stood, which the dragon he becomes comes back down to. */
    public net.minecraft.core.BlockPos home() {
        if (this.home == null) {
            this.home = this.blockPosition();
        }
        return this.home;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("Home", this.home().asLong());
        tag.putLong("Alone", this.alone);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Home")) {
            this.home = net.minecraft.core.BlockPos.of(tag.getLong("Home"));
        }
        if (tag.contains("Alone")) {
            this.alone = tag.getLong("Alone");
        }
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
