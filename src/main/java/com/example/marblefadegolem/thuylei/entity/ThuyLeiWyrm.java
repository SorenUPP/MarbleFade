package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.example.marblefadegolem.thuylei.world.CourtEnd;
import com.example.marblefadegolem.thuylei.world.CrimsonCourt;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector3f;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The great dragon that takes Thuy Lei's place in the second phase. It flies and fights the way the Ender Dragon does,
 * so every one of its moves is the vanilla dragon's, but it is drawn as his own: a long armoured serpent with silk
 * wings, strung along the line it has flown.
 */
public class ThuyLeiWyrm extends EnderDragon {
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    /** The line its body is strung along, and how it feels its flight. */
    private final SerpentTrail trail = new SerpentTrail();
    /** How far out and how high above the ground it circles, and how far round ahead it aims, in radians. */
    private static final double RADIUS = 36.0;
    private static final double HEIGHT = 26.0;
    /** The lowest it ever flies above the ground beneath it. */
    private static final double FLOOR = 5.0;
    private static final double LEAD = 0.55;
    private static final double RANGE = 160.0;
    /** The extra push each tick along the way it flies. */
    private static final double THRUST = 0.035;
    /** The least time it circles before it may dive, the longest a dive lasts, and the time between its fire. */
    private static final int CIRCLE_TIME = 140;
    private static final int DIVE_TIME = 120;
    private static final int FIRE_GAP = 50;
    private boolean diving;
    private boolean clockwise = true;
    private int modeTicks;

    /** How far ahead of the middle of its body the head is drawn, in blocks: the body follows the line behind it. */
    public static final double HEAD = 5.6;
    /** How far past the head its jaws are, and how high the line of its body rests over the ground. */
    private static final double MOUTH = 8.0;
    private static final double REST = 3.0;
    /** How much faster than the vanilla flight it moves, in everything it does. */
    private static final double SPEED = 2.0;
    /** Its moves, as the client is told of them. */
    public static final int NONE = 0;
    public static final int ROAR_RISE = 1;
    public static final int ROAR = 2;
    public static final int BOLTS = 3;
    public static final int STORM_LAND = 4;
    public static final int STORM_SPIN = 5;
    public static final int SKY = 6;
    public static final int BREATH = 7;
    public static final int BREATH_FIRE = 8;
    /** How long it sweeps its breath once it has turned on the half it means to corrupt, after the warning. */
    public static final int BREATH_TIME = ThuyLeiBlight.WARN + ThuyLeiBlight.GROW + 15;
    /** The roar: how long it coils before it is done, the tick it roars, how far it carries and how long it binds. */
    public static final int ROAR_TIME = 72;
    public static final int ROAR_AT = 42;
    public static final double ROAR_REACH = 96.0;
    private static final int BIND = 200;
    /** How tight it coils on the ground in the middle of the arena. */
    private static final double CURL = 12.0;
    /** The bolts: how long the volley lasts, the ticks it throws them and how long each is marked before. */
    public static final int BOLT_TIME = 100;
    public static final int[] BOLT_SHOTS = {20, 30, 40, 50, 60, 70, 80, 88};
    private static final int BOLT_WARN = 10;
    /** The storm: how long it spins on the ground, then how long it breathes into the sky and the tick it comes down. */
    public static final int SPIN_TIME = 80;
    public static final int SKY_TIME = 92;
    public static final int SKY_STRIKE = 60;
    private static final int ELECTRIFY = 220;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.9F, 0.04F, 0.08F), 2.0F);
    private static final DustParticleOptions SPARK = new DustParticleOptions(new Vector3f(0.85F, 0.04F, 0.08F), 0.6F);
    private static final EntityDataAccessor<Integer> MOVE =
            SynchedEntityData.defineId(ThuyLeiWyrm.class, EntityDataSerializers.INT);
    private int move = NONE;
    private int moveTicks;
    /** Ticks of the fight before which it does nothing but circle and dive, and when each move may come again. */
    private int nextMove = 200;
    private int nextRoar;
    private int nextBolts;
    private int nextStorm = 500;
    private int nextBreath = 600;
    /** The half it breathes on: the way it lies from the middle, and how far out it reaches. */
    private Vec3 breathToward = new Vec3(1.0, 0.0, 0.0);
    private double breathReach = 45.0;
    /** Whether it has cursed the whole arena yet, as it does once at half its health, and whether it is at it now. */
    private boolean cursed;
    private boolean cursing;
    /** Where it hovers or coils round, and which way. */
    private Vec3 spot = Vec3.ZERO;
    private Vec3 velocity = Vec3.ZERO;
    /** Its single bolts as it circles: how many times it has thrown, the spot marked and the ticks until it strikes. */
    private int volleys;
    @Nullable
    private Vec3 soloMark;
    private int soloIn;
    private int nextRoarSound;
    private boolean coilClockwise;
    @Nullable
    private Vec3 marked;
    private boolean landed;
    /** Whoever the roar caught, held until this tick. */
    private final List<LivingEntity> bound = new ArrayList<>();
    private int boundUntil;
    /** Client side: the move it is in and the ticks since it began. */
    private int clientMove;
    private int clientMoveTicks;
    /**
     * Client side: whether it has touched down for its storm and the ticks since, and how far it is flaring its wings
     * to land, down on the ground with them folded, and sat up in its coils, each eased.
     */
    private boolean touchedDown;
    private int landTicks = 1000;
    private float flare;
    private float grounded;
    private float seated;
    /** How high it lifts its chest and head off the ground when it sits up, in blocks. */
    public static final double SIT_RISE = 9.3;
    private static final byte LAND_EVENT = 90;
    /** About how long its body is, in blocks, and the embers that drift off it. */
    private static final double BODY = 85.0;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1.0F, 0.12F, 0.1F), 1.3F);

    /**
     * What can be struck of it, strung along its body from its jaws to the end of its tail, every few blocks: the
     * Ender Dragon's own parts are laid out for its shape, not this one's.
     */
    private static final double PART_GAP = 3.5;
    private static final double PART_FROM = -HEAD - 7.0;
    private static final double TAIL_END = 83.0;
    private final EnderDragonPart[] parts;
    private final double[] partArcs;

    public ThuyLeiWyrm(EntityType<? extends EnderDragon> type, Level level) {
        super(type, level);
        int count = (int) Math.ceil((TAIL_END - PART_FROM) / PART_GAP) + 1;
        this.parts = new EnderDragonPart[count];
        this.partArcs = new double[count];
        for (int i = 0; i < count; i++) {
            double arc = Math.min(TAIL_END, PART_FROM + i * PART_GAP);
            // As thick as the body is there: the head, the broad chest, tapering down the tail
            float size = arc < -HEAD ? 4.0F
                    : (float) Mth.lerp(Math.pow(Mth.clamp((arc + HEAD) / (TAIL_END + HEAD), 0.0, 1.0), 1.2), 5.0, 1.6);
            this.partArcs[i] = arc;
            this.parts[i] = new EnderDragonPart(this, arc < -HEAD ? "head" : "body", size, size);
        }
        // Room among the ids for all of its parts, which take those just after its own
        this.setId(ENTITY_COUNTER.getAndAdd(count + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        // Called by the Ender Dragon before its parts are made
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return this.parts;
    }

    /** Struck anywhere along it, the blow counts in full, as one to the head of the Ender Dragon does. */
    @Override
    public boolean hurt(EnderDragonPart part, net.minecraft.world.damagesource.DamageSource source, float damage) {
        return super.hurt(this.head, source, damage);
    }

    /** Puts each of its parts on its body where it is now, lifted with its chest when it sits up. */
    private void placeParts() {
        float sit = this.level().isClientSide ? this.seated
                : this.move == SKY && this.moveTicks < SKY_TIME - 4 ? Math.min(1.0F, this.moveTicks / 12.0F) : 0.0F;
        Vec3 here = this.position();
        for (int i = 0; i < this.parts.length; i++) {
            EnderDragonPart part = this.parts[i];
            double arc = this.partArcs[i];
            Vec3 at = this.trail.along(here, arc, 1.0F);
            if (sit > 0.0F) {
                double rest = Mth.clamp(1.0 - Math.max(0.0, arc + HEAD) / 16.0, 0.0, 1.0);
                at = at.add(0.0, sit * SIT_RISE * rest * rest * (3.0 - 2.0 * rest), 0.0);
            }
            double x = part.getX();
            double y = part.getY();
            double z = part.getZ();
            part.setPos(at.x, at.y - part.getBbHeight() * 0.5, at.z);
            part.xo = x;
            part.yo = y;
            part.zo = z;
            part.xOld = x;
            part.yOld = y;
            part.zOld = z;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return EnderDragon.createAttributes().add(Attributes.MAX_HEALTH, 300.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOVE, NONE);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            int now = this.entityData.get(MOVE);
            if (now != this.clientMove) {
                this.clientMove = now;
                this.clientMoveTicks = 0;
                if (now != STORM_SPIN && now != SKY) {
                    this.touchedDown = false;
                }
            } else {
                this.clientMoveTicks++;
            }
            this.landTicks = Math.min(this.landTicks + 1, 1000);
            this.ease();
            this.embers();
        }
        // Both sides keep the line of its body: the client to draw it, the server for what can be struck of it
        this.trail.push(this.position(), this.flare, null);
        this.placeParts();
    }

    /**
     * Where it is the given number of blocks along its body from the middle of it, on the line it has flown: negative
     * is ahead of it, and past what it remembers the body runs straight back.
     */
    public Vec3 along(double arc, float partialTick) {
        return this.trail.along(this.getPosition(partialTick), arc, partialTick);
    }

    public float wingPhase(float partialTick) {
        return this.trail.cycle(partialTick);
    }

    public float climb() {
        return this.trail.climb();
    }

    public float glide() {
        return this.trail.glide();
    }

    /**
     * Client side: crimson embers drift up off its body all the time, with sparks crackling along it, and far more of
     * both while its storm is on it.
     */
    private void embers() {
        if (this.trail.isEmpty()) {
            return;
        }
        boolean storm = this.clientMove == SKY || this.clientMove == STORM_SPIN || this.clientMove == BOLTS
                || this.clientMove == BREATH_FIRE;
        int count = storm ? 6 : 2;
        for (int i = 0; i < count; i++) {
            Vec3 at = this.along(this.random.nextDouble() * BODY - HEAD, 1.0F)
                    .add(this.random.nextGaussian() * 1.4, this.random.nextGaussian() * 1.0, this.random.nextGaussian() * 1.4);
            if (this.random.nextInt(storm ? 2 : 4) == 0) {
                this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z,
                        this.random.nextGaussian() * 0.15, this.random.nextGaussian() * 0.15, this.random.nextGaussian() * 0.15);
            } else {
                this.level().addParticle(EMBER, at.x, at.y, at.z, 0.0, 0.04, 0.0);
            }
        }
    }

    private void ease() {
        boolean down = this.clientMove == SKY || this.clientMove == STORM_SPIN && this.touchedDown;
        this.grounded += ((down ? 1.0F : 0.0F) - this.grounded) * 0.15F;
        boolean sit = this.clientMove == SKY && this.clientMoveTicks < SKY_TIME - 4;
        this.seated += ((sit ? 1.0F : 0.0F) - this.seated) * 0.08F;
        double above = this.getY() - this.level().getHeight(Heightmap.Types.MOTION_BLOCKING,
                this.getBlockX(), this.getBlockZ());
        boolean landing = this.clientMove == STORM_SPIN && !this.touchedDown && above < 14.0;
        this.flare += ((landing ? 1.0F : 0.0F) - this.flare) * 0.2F;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == LAND_EVENT) {
            this.touchedDown = true;
            this.landTicks = 0;
        } else {
            super.handleEntityEvent(id);
        }
    }

    public float flare() {
        return this.flare;
    }

    public float grounded() {
        return this.grounded;
    }

    public float seated() {
        return this.seated;
    }

    public float dive() {
        return this.trail.dive();
    }

    /** The way it faces, between the last tick and this one. */
    public Vec3 heading(float partialTick) {
        return this.trail.heading(partialTick);
    }

    /**
     * The Ender Dragon's own brain only knows the End: it flies between points laid out round the middle of the world,
     * low over the ground, and with no fight of the End to keep it up it lands. So the wyrm decides for itself where to
     * fly, and the vanilla flight only carries it there: it circles high over whoever it fights, now and then dives on
     * them, and spits fire at them as it goes round.
     */
    @Override
    public void aiStep() {
        Vec3 before = this.position();
        super.aiStep();
        // The dragon's aiStep never reaches the usual server AI hook, so the bar is kept here
        if (!this.level().isClientSide) {
            if (this.move == NONE && !this.isDeadOrDying()) {
                // Half as far again as the vanilla flight carried it
                this.setPos(this.position().add(this.position().subtract(before).scale(SPEED - 1.0)));
            }
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
            this.fly(before);
        }
    }

    /** Client side: the move it is in, and how long it has been at it. */
    public int move() {
        return this.clientMove;
    }

    public float moveTicks(float partialTick) {
        return this.clientMoveTicks + partialTick;
    }

    private void setMove(int move) {
        this.move = move;
        this.moveTicks = 0;
        if (move != NONE && this.velocity == Vec3.ZERO) {
            this.velocity = this.getDeltaMovement();
        }
        if (move == NONE) {
            this.velocity = Vec3.ZERO;
        }
        this.entityData.set(MOVE, move);
    }

    /** Its roar, from its jaws: the louder, the farther it carries. */
    private void roar(float loud) {
        if (!(this.level() instanceof ServerLevel level) || this.isSilent()) {
            return;
        }
        Vec3 at = this.mouth(1.0);
        level.playSound(null, at.x, at.y, at.z, ThuyLeiRegistry.WYRM_ROAR.get(), SoundSource.HOSTILE, 8.0F * loud,
                0.92F + this.random.nextFloat() * 0.12F);
    }

    /** A single bolt thrown as it circles, at where someone stood a moment ago, the spot marked first. */
    private void solo() {
        if (this.soloIn <= 0 || this.soloMark == null || !(this.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 mouth = this.mouth(0.5);
        if (--this.soloIn == 0) {
            Vec3 down = this.soloMark.subtract(mouth).normalize();
            ThuyLeiBolt.strike(level, this, mouth, this.soloMark.add(down.scale(1.5)), 6.0F, 50, 1.1F);
            this.soloMark = null;
            return;
        }
        this.warn(level, this.soloMark, mouth);
    }

    private void warn(ServerLevel level, Vec3 mark, Vec3 mouth) {
        for (int i = 0; i < 10; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            level.sendParticles(RED, mark.x + Math.cos(angle) * 1.6, mark.y + 0.15, mark.z + Math.sin(angle) * 1.6, 1,
                    0.0, 0.0, 0.0, 0.0);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mouth.x, mouth.y, mouth.z, 4, 0.5, 0.5, 0.5, 0.2);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("Arena", this.getFightOrigin().asLong());
        tag.putBoolean("Cursed", this.cursed);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Arena")) {
            this.setFightOrigin(BlockPos.of(tag.getLong("Arena")));
        }
        this.cursed = tag.getBoolean("Cursed");
    }

    private void fly(Vec3 before) {
        // One brought in without him has no arena of its own: where it first is will do
        if (this.getFightOrigin().equals(BlockPos.ZERO)) {
            this.setFightOrigin(BlockPos.containing(this.getX(), this.groundAt(this.position()), this.getZ()));
        }
        EnderDragonPhase<?> phase = this.getPhaseManager().getCurrentPhase().getPhase();
        if (phase == EnderDragonPhase.DYING) {
            if (this.move != NONE) {
                this.setMove(NONE);
            }
            return;
        }
        this.keepBound();
        Player target = this.level().getNearestPlayer(this.getX(), this.getY(), this.getZ(), RANGE,
                EntitySelector.NO_CREATIVE_OR_SPECTATOR);
        if (!this.cursed && this.move == NONE && target != null && this.getHealth() <= this.getMaxHealth() * 0.5F) {
            this.curse(target);
            return;
        }
        if (this.move != NONE) {
            this.moveTicks++;
            this.perform(before, target);
            return;
        }
        this.modeTicks++;
        this.solo();
        // Now and then it roars as it goes round, for no reason but to be heard
        if (this.tickCount >= this.nextRoarSound) {
            this.nextRoarSound = this.tickCount + 160 + this.random.nextInt(160);
            if (this.tickCount > 40) {
                this.roar(0.7F);
            }
        }
        Vec3 centre = target != null ? target.position() : Vec3.atBottomCenterOf(this.getFightOrigin());
        double ground = this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(centre)).getY();
        ground = Math.max(ground, centre.y);
        Vec3 aim;
        if (this.diving && target != null) {
            aim = target.position().add(0.0, 1.0, 0.0);
            double reach = this.position().subtract(aim).horizontalDistance();
            if (reach < 7.0 || this.modeTicks > DIVE_TIME) {
                // Through them and back up into the sky, turning the other way round
                this.diving = false;
                this.modeTicks = 0;
                this.clockwise = !this.clockwise;
            }
        } else {
            this.diving = false;
            double angle = Math.atan2(this.getZ() - centre.z, this.getX() - centre.x)
                    + (this.clockwise ? LEAD : -LEAD);
            // Never a flat circle: it weaves in and out and swoops up and down on long, slow curves
            double weave = RADIUS + Math.sin(this.tickCount * 0.021) * 12.0 + Math.sin(this.tickCount * 0.047) * 5.0;
            double height = ground + HEIGHT + Math.sin(this.tickCount * 0.019) * 9.0
                    + Math.sin(this.tickCount * 0.053 + 1.7) * 3.5;
            aim = new Vec3(centre.x + Math.cos(angle) * weave, height, centre.z + Math.sin(angle) * weave);
            if (target != null && this.modeTicks > CIRCLE_TIME && this.tickCount >= this.nextMove
                    && this.random.nextInt(40) == 0 && this.choose(target)) {
                return;
            } else if (target != null && this.modeTicks > CIRCLE_TIME && this.random.nextInt(60) == 0) {
                this.diving = true;
                this.modeTicks = 0;
                this.roar(0.8F);
            } else if (target != null && this.modeTicks > 40 && this.modeTicks % FIRE_GAP == 0) {
                // Mostly lightning as it goes round, now and then its fire
                if (++this.volleys % 3 == 0) {
                    this.spit(target);
                } else if (this.soloIn <= 0) {
                    this.soloMark = target.position();
                    this.soloIn = BOLT_WARN;
                    ((ServerLevel) this.level()).playSound(null, this.soloMark.x, this.soloMark.y, this.soloMark.z,
                            SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 2.0F, 1.4F);
                }
            }
        }
        // Never closer than FLOOR to the ground under it, or just ahead of it, dive or not
        Vec3 ahead = this.position().add(this.getDeltaMovement().multiply(6.0, 0.0, 6.0));
        double below = Math.max(this.groundAt(this.position()), this.groundAt(ahead));
        double floor = below + FLOOR;
        aim = new Vec3(aim.x, Math.max(aim.y, floor + 1.0), aim.z);
        if (!this.diving && this.getY() < ground + 8.0) {
            // Never left skimming the ground: straight back up
            aim = new Vec3(aim.x, Math.max(aim.y, ground + HEIGHT), aim.z);
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, 0.08, 0.0));
        }
        // The vanilla flight barely climbs or sinks, so the wyrm steers its own height: steep in a dive, easier round
        double rise = Mth.clamp((aim.y - this.getY()) * (this.diving ? 0.08 : 0.04), this.diving ? -0.9 : -0.4, 0.5);
        Vec3 motion = this.getDeltaMovement();
        double lift = 0.2;
        if (this.getY() < floor) {
            // Too low: pulled straight up, harder the deeper it sank
            rise = Math.max(rise, 0.25 + (floor - this.getY()) * 0.3);
            lift = 0.6;
            if (this.diving) {
                this.diving = false;
                this.modeTicks = 0;
                this.clockwise = !this.clockwise;
            }
        }
        // A push along the way it already flies, on top of the vanilla thrust: it is faster than the Ender Dragon
        Vec3 along = new Vec3(motion.x, 0.0, motion.z);
        Vec3 push = along.lengthSqr() > 1.0E-4 ? along.normalize().scale(THRUST) : Vec3.ZERO;
        this.setDeltaMovement(motion.x + push.x, motion.y + (rise - motion.y) * lift, motion.z + push.z);
        if (phase != EnderDragonPhase.CHARGING_PLAYER) {
            this.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
        }
        this.getPhaseManager().getPhase(EnderDragonPhase.CHARGING_PLAYER).setTarget(aim);
    }

    /** Picks one of its moves that is ready, if any is, and sets out on it. */
    private boolean choose(Player target) {
        List<Integer> ready = new ArrayList<>();
        if (this.tickCount >= this.nextRoar) {
            ready.add(ROAR_RISE);
        }
        if (this.tickCount >= this.nextBolts) {
            ready.add(BOLTS);
        }
        if (this.tickCount >= this.nextStorm) {
            ready.add(STORM_LAND);
        }
        if (this.tickCount >= this.nextBreath) {
            ready.add(BREATH);
        }
        if (ready.isEmpty()) {
            return false;
        }
        int pick = ready.get(this.random.nextInt(ready.size()));
        this.diving = false;
        this.modeTicks = 0;
        if (pick == ROAR_RISE) {
            // High over the middle of the arena, so that its roar comes from there and the buildings round it
            // stand between it and whoever takes cover behind them
            this.spot = this.arenaCentre().add(0.0, 28.0, 0.0);
            this.nextRoar = this.tickCount + 520;
            this.roar(0.9F);
        } else if (pick == BOLTS) {
            this.spot = target.position();
            this.nextBolts = this.tickCount + 150;
        } else if (pick == BREATH) {
            // The half they stand on
            this.spot = this.arenaCentre();
            Vec3 toward = target.position().subtract(this.spot).multiply(1.0, 0.0, 1.0);
            this.breathToward = toward.lengthSqr() > 1.0 ? toward.normalize()
                    : new Vec3(Math.cos(this.random.nextDouble() * Math.PI * 2.0), 0.0,
                    Math.sin(this.random.nextDouble() * Math.PI * 2.0));
            this.breathReach = this.inCourt() ? 72.0 : 45.0;
            this.nextBreath = this.tickCount + 900;
            this.roar(1.0F);
        } else {
            this.spot = this.arenaCentre();
            this.nextStorm = this.tickCount + 760;
            this.landed = false;
            this.roar(1.0F);
        }
        this.coilClockwise = this.random.nextBoolean();
        this.marked = null;
        this.setMove(pick);
        return true;
    }

    /**
     * At half its health, once: it rises over the middle of the arena and breathes on all of it, every way round, and
     * the whole of it is cursed. Its breath wakes something in those it falls on.
     */
    private void curse(Player target) {
        this.cursed = true;
        this.cursing = true;
        this.diving = false;
        this.modeTicks = 0;
        this.spot = this.arenaCentre();
        Vec3 toward = target.position().subtract(this.spot).multiply(1.0, 0.0, 1.0);
        this.breathToward = toward.lengthSqr() > 1.0 ? toward.normalize() : new Vec3(1.0, 0.0, 0.0);
        this.breathReach = this.inCourt() ? 72.0 : 45.0;
        this.nextBreath = Math.max(this.nextBreath, this.tickCount + 900);
        this.coilClockwise = this.random.nextBoolean();
        this.marked = null;
        this.roar(1.6F);
        this.setMove(BREATH);
    }

    /** The middle of the arena: the middle of the court, or else where Thuy Lei first stood. */
    private boolean inCourt() {
        if (this.level() instanceof ServerLevel server && server.dimension() == Level.END) {
            BlockPos court = CrimsonCourt.centre(server);
            return court != null && court.distSqr(this.blockPosition()) < 300.0 * 300.0;
        }
        return false;
    }

    private Vec3 arenaCentre() {
        if (this.level() instanceof ServerLevel server && server.dimension() == Level.END) {
            BlockPos court = CrimsonCourt.centre(server);
            if (court != null && court.distSqr(this.blockPosition()) < 300.0 * 300.0) {
                return new Vec3(court.getX() + 0.5, court.getY() + 1.0, court.getZ() + 0.5);
            }
        }
        // Anywhere else, the middle of his arena: where Thuy Lei first stood before he became the dragon
        return Vec3.atBottomCenterOf(this.getFightOrigin());
    }

    private void perform(Vec3 before, @Nullable Player target) {
        ServerLevel level = (ServerLevel) this.level();
        switch (this.move) {
            case ROAR_RISE -> {
                this.flyTo(before, this.spot, 1.3);
                if (this.position().distanceTo(this.spot) < 7.0 || this.moveTicks > 140) {
                    this.setMove(ROAR);
                }
            }
            case ROAR -> this.roar(before, level);
            case BOLTS -> this.bolts(before, level, target);
            case STORM_LAND -> {
                Vec3 above = this.spot.add(0.0, 16.0, 0.0);
                this.flyTo(before, above, 1.5);
                if (this.position().subtract(above).horizontalDistance() < 12.0 || this.moveTicks > 200) {
                    this.setMove(STORM_SPIN);
                }
            }
            case STORM_SPIN -> this.spin(before, level);
            case SKY -> this.sky(before, level);
            case BREATH -> {
                // Out over the middle on the far side, to come in over the line facing the half it means to burn
                Vec3 start = this.breathStart();
                this.flyTo(before, start, 1.3);
                if (this.position().distanceTo(start) < 8.0 || this.moveTicks > 160) {
                    this.setMove(BREATH_FIRE);
                    if (this.cursing) {
                        ThuyLeiBlight.spawnWhole(level, this, this.spot, this.breathToward, this.breathReach);
                        for (Player player : this.level().players()) {
                            if (player instanceof ServerPlayer server && !player.isSpectator() && player.isAlive()
                                    && player.distanceToSqr(this.spot) < Math.pow(this.breathReach + 48.0, 2.0)) {
                                TruePotential.grant(server, this);
                            }
                        }
                        this.roar(1.6F);
                    } else {
                        ThuyLeiBlight.spawn(level, this, this.spot, this.breathToward, this.breathReach);
                        this.roar(1.3F);
                    }
                }
            }
            case BREATH_FIRE -> this.breathe(before, level);
            default -> this.finish(40);
        }
    }

    private void finish(int rest) {
        this.setMove(NONE);
        this.modeTicks = 0;
        this.nextMove = this.tickCount + rest;
        this.clockwise = !this.clockwise;
    }

    /** Takes over from the vanilla flight for this tick: it moves by this much, turned the way it goes. */
    private void steer(Vec3 before, Vec3 velocity) {
        this.velocity = velocity;
        this.setPos(before.add(velocity.scale(SPEED)));
        this.setDeltaMovement(velocity.scale(SPEED));
        Vec3 flat = velocity.multiply(1.0, 0.0, 1.0);
        if (flat.lengthSqr() < 1.0E-4) {
            float yaw = this.getYRot() * Mth.DEG_TO_RAD;
            flat = new Vec3(Mth.sin(yaw), 0.0, -Mth.cos(yaw));
        }
        if (this.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.CHARGING_PLAYER) {
            this.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
        }
        this.getPhaseManager().getPhase(EnderDragonPhase.CHARGING_PLAYER)
                .setTarget(this.position().add(flat.normalize().scale(30.0)));
    }

    /** Straight for a point, easing in to it. */
    private void flyTo(Vec3 before, Vec3 goal, double speed) {
        Vec3 to = goal.subtract(this.position());
        double distance = to.length();
        Vec3 wanted = distance > 1.0E-3 ? to.scale(Math.min(speed, distance * 0.08 + 0.3) / distance) : Vec3.ZERO;
        this.steer(before, this.velocity.lerp(wanted, 0.1));
    }

    /**
     * Round and round a point at the given radius and height: the body follows the line it flies, so it lies in
     * coils round itself.
     */
    private void coil(Vec3 before, Vec3 centre, double radius, double speed, double height, double climb) {
        Vec3 out = this.position().subtract(centre).multiply(1.0, 0.0, 1.0);
        double distance = out.length();
        out = distance > 1.0E-3 ? out.scale(1.0 / distance) : new Vec3(1.0, 0.0, 0.0);
        Vec3 tangent = this.coilClockwise ? new Vec3(-out.z, 0.0, out.x) : new Vec3(out.z, 0.0, -out.x);
        Vec3 wanted = tangent.scale(speed)
                .add(out.scale(Mth.clamp((radius - distance) * 0.2, -speed, speed)))
                .add(0.0, Mth.clamp((height - this.getY()) * 0.1, -climb, climb), 0.0);
        this.steer(before, this.velocity.lerp(wanted, 0.2));
    }

    /** The way it faces, flat. */
    private Vec3 facing() {
        Vec3 flat = this.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        if (flat.lengthSqr() < 1.0E-4) {
            float yaw = this.getYRot() * Mth.DEG_TO_RAD;
            flat = new Vec3(Mth.sin(yaw), 0.0, -Mth.cos(yaw));
        }
        return flat.normalize();
    }

    /** About where its jaws are, the given height over the line of its body. */
    private Vec3 mouth(double up) {
        return this.position().add(this.facing().scale(HEAD + MOUTH)).add(0.0, up, 0.0);
    }

    private List<Player> players(Vec3 around, double reach) {
        List<Player> found = new ArrayList<>();
        for (Player player : this.level().players()) {
            if (EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(player) && player.isAlive()
                    && player.distanceToSqr(around) < reach * reach) {
                found.add(player);
            }
        }
        return found;
    }

    /**
     * Roar of the Bound: it coils in the air drawing crimson into its jaws, then roars a red shockwave out across the
     * court. Whoever it reaches in the open is bound as he binds them in his change, slowed, pinned and unable to jump;
     * a roof, a wall or a gate between them and its jaws keeps it off.
     */
    private void roar(Vec3 before, ServerLevel level) {
        int t = this.moveTicks;
        this.coil(before, this.spot, 10.0, 0.55, this.spot.y + t * 0.04, 0.3);
        Vec3 mouth = this.mouth(0.8);
        if (t < ROAR_AT) {
            double radius = 6.0 * (1.0 - (double) t / ROAR_AT) + 0.5;
            for (int i = 0; i < 6; i++) {
                Vec3 dir = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
                Vec3 at = mouth.add(dir.normalize().scale(radius));
                level.sendParticles(RED, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            if (t == ROAR_AT - 34) {
                level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE,
                        5.0F, 0.6F);
            }
        } else if (t == ROAR_AT) {
            this.roar(1.4F);
            level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 6.0F,
                    0.55F);
            level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 6.0F, 0.5F);
            level.sendParticles(ParticleTypes.SONIC_BOOM, mouth.x, mouth.y, mouth.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(RED, mouth.x, mouth.y, mouth.z, 120, 3.0, 3.0, 3.0, 0.2);
            for (Player player : this.players(mouth, ROAR_REACH)) {
                if (!this.sheltered(player, mouth)) {
                    this.bind(level, player);
                }
            }
        }
        if (t >= ROAR_TIME) {
            this.finish(60);
        }
    }

    /** Whether something solid stands between its jaws and both their head and their body. */
    private boolean sheltered(LivingEntity victim, Vec3 from) {
        Vec3[] aims = {victim.getEyePosition(), victim.position().add(0.0, victim.getBbHeight() * 0.4, 0.0)};
        for (Vec3 aim : aims) {
            HitResult hit = this.level().clip(new ClipContext(from, aim, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            if (hit.getType() == HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }

    private void bind(ServerLevel level, LivingEntity victim) {
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BIND, 9, false, false, false));
        victim.addEffect(new MobEffectInstance(MobEffects.JUMP, BIND, PhaseShift.BIND_JUMP, false, false, false));
        victim.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, BIND, 4, false, false, false));
        victim.hurt(this.damageSources().mobAttack(this), 4.0F);
        level.sendParticles(SPARK, victim.getX(), victim.getY() + 0.6, victim.getZ(), 40, 0.6, 0.5, 0.6, 0.05);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CHAIN.defaultBlockState()),
                victim.getX(), victim.getY() + 0.5, victim.getZ(), 20, 0.5, 0.3, 0.5, 0.1);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.CHAIN_PLACE,
                SoundSource.HOSTILE, 2.0F, 0.6F);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND,
                SoundSource.HOSTILE, 0.8F, 0.6F);
        if (!this.bound.contains(victim)) {
            this.bound.add(victim);
        }
        this.boundUntil = this.tickCount + BIND;
    }

    /** Those the roar caught stay where they stand until it lets them go. */
    private void keepBound() {
        if (this.bound.isEmpty()) {
            return;
        }
        if (this.tickCount >= this.boundUntil) {
            this.bound.clear();
            return;
        }
        for (LivingEntity victim : this.bound) {
            if (!victim.isAlive()) {
                continue;
            }
            victim.setDeltaMovement(0.0, Math.min(victim.getDeltaMovement().y, 0.0), 0.0);
            victim.hurtMarked = true;
            if (this.tickCount % 4 == 0 && victim.level() instanceof ServerLevel level) {
                level.sendParticles(SPARK, victim.getX(), victim.getY() + 0.2, victim.getZ(), 2, 0.5, 0.1, 0.5, 0.0);
            }
        }
    }

    /**
     * Red lightning from its jaws: it circles them and throws bolt after bolt, each at where someone stood a moment
     * before, the spot marked in crimson and crackling first so that they can get out of the way.
     */
    private void bolts(Vec3 before, ServerLevel level, @Nullable Player target) {
        int t = this.moveTicks;
        if (target != null) {
            this.spot = this.spot.lerp(target.position(), 0.05);
        }
        double ground = Math.max(this.groundAt(this.spot), this.spot.y);
        this.coil(before, this.spot, 24.0, 0.9, ground + 17.0, 0.4);
        Vec3 mouth = this.mouth(0.5);
        for (int shot : BOLT_SHOTS) {
            if (t == shot - BOLT_WARN) {
                List<Player> near = this.players(this.position(), RANGE);
                if (!near.isEmpty()) {
                    this.marked = near.get(this.random.nextInt(near.size())).position();
                    level.playSound(null, this.marked.x, this.marked.y, this.marked.z,
                            SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 2.0F, 1.4F);
                }
            } else if (t == shot && this.marked != null) {
                Vec3 down = this.marked.subtract(mouth).normalize();
                ThuyLeiBolt.strike(level, this, mouth, this.marked.add(down.scale(1.5)), 7.0F, 60, 1.2F);
                this.marked = null;
            }
        }
        if (this.marked != null) {
            this.warn(level, this.marked, mouth);
        }
        if (t >= BOLT_TIME) {
            this.finish(50);
        }
    }

    /**
     * The storm, first half: it comes down in the middle of the court and spins there in tight coils round itself,
     * faster and faster, crimson and sparks thrown off the floor.
     */
    private void spin(Vec3 before, ServerLevel level) {
        int t = this.moveTicks;
        double rest = this.spot.y + REST;
        double speed = 0.5 + 0.7 * Math.min(1.0, t / 30.0);
        // Down fast, then easing the last few blocks as it flares to land
        this.coil(before, this.spot, CURL, speed, rest, this.getY() - rest > 6.0 ? 0.7 : 0.22);
        if (!this.landed && this.getY() < rest + 0.8) {
            this.landed = true;
            level.broadcastEntityEvent(this, LAND_EVENT);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.HOSTILE, 4.0F, 0.6F);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE,
                    3.0F, 0.5F);
            BlockPos floor = BlockPos.containing(this.spot.x, this.spot.y - 1.0, this.spot.z);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(floor)),
                    this.spot.x, this.spot.y + 0.2, this.spot.z, 200, 6.0, 0.3, 6.0, 0.2);
        }
        if (this.landed && t % 2 == 0) {
            level.sendParticles(RED, this.getX(), rest - 1.2, this.getZ(), 6, 1.5, 0.2, 1.5, 0.0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), rest - 1.0, this.getZ(), 4, 1.5, 0.3, 1.5,
                    0.3);
        }
        if (t == SPIN_TIME - 20) {
            this.roar(1.0F);
        }
        if (t >= SPIN_TIME) {
            this.setMove(SKY);
        }
    }

    /**
     * The storm, second half: coiled on the ground with its head thrown back, it breathes red lightning up into the
     * sky, and the sky throws it back down on every player in the court, leaving them electrified.
     */
    private void sky(Vec3 before, ServerLevel level) {
        int t = this.moveTicks;
        // Slowing to a stop in its own coils, then sat there
        double speed = Math.max(0.0, 0.7 * (1.0 - t / 16.0));
        if (speed > 0.0) {
            this.coil(before, this.spot, CURL, speed, this.spot.y + REST, 0.3);
        } else {
            this.steer(before, this.velocity.scale(0.6));
        }
        // Sat up with its head thrown back: the jaws point at the sky, high over its coils
        Vec3 mouth = this.position().add(this.facing().scale(HEAD + 2.7)).add(0.0, SIT_RISE + 8.0, 0.0);
        if (t == 8) {
            // The crackling thunder of its voice as it breathes lightning into the sky
            level.playSound(null, mouth.x, mouth.y, mouth.z, ThuyLeiRegistry.WYRM_THUNDER.get(), SoundSource.HOSTILE,
                    12.0F, 1.0F);
        }
        // The storm answers: bolts out of the sky all over the court while it breathes
        if (t >= 20 && t < SKY_STRIKE && t % 5 == 0) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double reach = 10.0 + this.random.nextDouble() * 35.0;
            Vec3 at = this.spot.add(Math.cos(angle) * reach, 0.0, Math.sin(angle) * reach);
            at = new Vec3(at.x, this.groundAt(at), at.z);
            ThuyLeiBolt.strike(level, this, at.add(this.random.nextDouble() * 6.0 - 3.0, 50.0,
                    this.random.nextDouble() * 6.0 - 3.0), at.subtract(0.0, 1.0, 0.0), 4.0F, 40, 1.3F);
        }
        if (t >= 14 && t < SKY_STRIKE + 12 && t % 2 == 0) {
            Vec3 up = mouth.add(this.random.nextDouble() * 14.0 - 7.0, 60.0 + this.random.nextDouble() * 25.0,
                    this.random.nextDouble() * 14.0 - 7.0);
            ThuyLeiBolt bolt = ThuyLeiBolt.strike(level, this, mouth, up, 0.0F, 0, 1.8F);
            if (t % 8 != 0) {
                bolt.quiet();
            }
        }
        if (t == SKY_STRIKE) {
            level.playSound(null, this.spot.x, this.spot.y, this.spot.z, SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.HOSTILE, 12.0F, 0.6F);
            for (Player player : this.level().players()) {
                if (player.isSpectator() || !player.isAlive() || player.distanceToSqr(this.spot) > 128.0 * 128.0) {
                    continue;
                }
                Vec3 feet = player.position();
                Vec3 from = feet.add(this.random.nextDouble() * 6.0 - 3.0, 45.0, this.random.nextDouble() * 6.0 - 3.0);
                // Drawn straight down to them through whatever is over them: the storm finds everyone
                ThuyLeiBolt.strike(level, this, from, feet, 0.0F, 0, 1.5F).quiet();
                player.hurt(this.damageSources().indirectMagic(this, this), 4.0F);
                player.addEffect(new MobEffectInstance(ThuyLeiRegistry.ELECTRIFIED, ELECTRIFY, 0));
                level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE,
                        2.0F, 0.9F);
            }
        }
        if (t >= SKY_TIME) {
            this.finish(80);
        }
    }

    private Vec3 breathStart() {
        if (this.cursing) {
            // High over the very middle, to breathe on all of it
            return this.spot.add(0.0, 30.0, 0.0);
        }
        return this.spot.add(this.breathToward.scale(-26.0)).add(0.0, 24.0, 0.0);
    }

    /**
     * Its breath on half of the arena: it glides in slowly over the line, facing the half, while that half is marked;
     * then sweeps a storm of red lightning and fire across it from side to side, and the ground it falls on is left
     * corrupted.
     */
    private void breathe(Vec3 before, ServerLevel level) {
        int t = this.moveTicks;
        Vec3 start = this.breathStart();
        if (this.cursing) {
            // Round and round over the middle, breathing out on every side
            this.coil(before, this.spot, 9.0, 0.45, start.y, 0.3);
        } else {
            Vec3 wanted = this.breathToward.scale(0.12)
                    .add(0.0, Mth.clamp((start.y - this.getY()) * 0.1, -0.3, 0.3), 0.0);
            this.steer(before, this.velocity.lerp(wanted, 0.15));
        }
        Vec3 mouth = this.mouth(0.0);
        int b = t - ThuyLeiBlight.WARN;
        if (b < 0) {
            // Fire and lightning gathering in its jaws
            for (int i = 0; i < 4; i++) {
                Vec3 dir = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
                Vec3 at = mouth.add(dir.normalize().scale(5.0 * (1.0 + b / (double) ThuyLeiBlight.WARN) + 0.5));
                this.burst(level, i % 2 == 0 ? ParticleTypes.FLAME : RED, at, 1, 0.0, 0.0, 0.0, 0.0);
            }
            if (t == 4) {
                level.playSound(null, mouth.x, mouth.y, mouth.z, ThuyLeiRegistry.WYRM_THUNDER.get(),
                        SoundSource.HOSTILE, 12.0F, 0.9F);
            }
        } else if (b < ThuyLeiBlight.GROW) {
            // Swept from one side of the half to the other
            double sweep = this.cursing ? Math.PI * 2.0 * b / ThuyLeiBlight.GROW : -1.25 + 2.5 * b / ThuyLeiBlight.GROW;
            double cos = Math.cos(sweep);
            double sin = Math.sin(sweep);
            Vec3 aim = new Vec3(this.breathToward.x * cos - this.breathToward.z * sin, 0.0,
                    this.breathToward.x * sin + this.breathToward.z * cos);
            double spread = (b + 1.0) / ThuyLeiBlight.GROW;
            for (int i = 0; i < 2; i++) {
                double reach = 6.0 + this.random.nextDouble() * this.breathReach * (0.4 + 0.6 * spread);
                Vec3 at = this.spot.add(aim.scale(reach)).add(this.random.nextGaussian() * 3.0, 0.0,
                        this.random.nextGaussian() * 3.0);
                at = new Vec3(at.x, Math.max(this.groundAt(at), this.spot.y - 8.0), at.z);
                ThuyLeiBolt bolt = ThuyLeiBolt.strike(level, this, mouth, at.subtract(0.0, 1.0, 0.0), 5.0F, 40, 1.5F);
                if ((b + i) % 4 != 0) {
                    bolt.quiet();
                }
            }
            // The fire: a roaring stream along the same way
            Vec3 far = this.spot.add(aim.scale(this.breathReach * 0.6));
            Vec3 stream = far.subtract(mouth).normalize();
            for (int i = 0; i < 14; i++) {
                Vec3 dir = stream.add(this.random.nextGaussian() * 0.08, this.random.nextGaussian() * 0.08,
                        this.random.nextGaussian() * 0.08);
                this.burst(level, i % 4 == 0 ? RED : ParticleTypes.FLAME, mouth, 0, dir.x, dir.y, dir.z,
                        1.4 + this.random.nextDouble() * 1.4);
            }
            if (b % 8 == 0) {
                level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.HOSTILE,
                        6.0F, 0.6F);
                level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 5.0F, 0.5F);
            }
            // Whoever the stream passes over is set alight
            for (Player player : this.players(this.spot, this.breathReach + 4.0)) {
                Vec3 off = player.position().subtract(this.spot).multiply(1.0, 0.0, 1.0);
                if (off.lengthSqr() > 1.0 && off.normalize().dot(aim) > 0.96) {
                    player.igniteForSeconds(4.0F);
                }
            }
        }
        if (t >= BREATH_TIME) {
            this.cursing = false;
            this.finish(60);
        }
    }

    /** Particles seen across the arena, not only by those close to them. */
    private void burst(ServerLevel level, net.minecraft.core.particles.ParticleOptions particle, Vec3 at, int count,
                       double dx, double dy, double dz, double speed) {
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            if (player.distanceToSqr(at) < 160.0 * 160.0) {
                level.sendParticles(player, particle, true, at.x, at.y, at.z, count, dx, dy, dz, speed);
            }
        }
    }

    /** Client side: how hard its roar and its storm shake the camera of someone standing here. */
    public float shake(Vec3 camera, float partialTick) {
        float t = this.moveTicks(partialTick);
        float land = this.landTicks + partialTick;
        if (land < 12.0F) {
            double near = 1.0 - this.position().distanceTo(camera) / 60.0;
            return near > 0.0 ? 2.4F * (float) near * (1.0F - land / 12.0F) : 0.0F;
        }
        if (this.clientMove == ROAR && t >= ROAR_AT && t < ROAR_AT + 20) {
            double near = 1.0 - this.position().distanceTo(camera) / (ROAR_REACH * 1.3);
            return near > 0.0 ? 2.2F * (float) near * (1.0F - (t - ROAR_AT) / 20.0F) : 0.0F;
        }
        if (this.clientMove == SKY && t >= SKY_STRIKE && t < SKY_STRIKE + 14) {
            return 1.6F * (1.0F - (t - SKY_STRIKE) / 14.0F);
        }
        if (this.clientMove == SKY && t >= 14 && t < SKY_STRIKE) {
            double near = 1.0 - this.position().distanceTo(camera) / 40.0;
            return near > 0.0 ? 0.35F * (float) near : 0.0F;
        }
        return 0.0F;
    }

    private double groundAt(Vec3 at) {
        return this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at)).getY();
    }

    /** A ball of its fire from the head, at where they stand. */
    private void spit(Player target) {
        Vec3 ahead = this.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        ahead = ahead.lengthSqr() > 1.0E-4 ? ahead.normalize() : Vec3.ZERO;
        Vec3 mouth = this.position().add(ahead.scale(HEAD + MOUTH)).add(0.0, 1.5, 0.0);
        Vec3 to = target.position().add(0.0, 1.0, 0.0).subtract(mouth);
        if (to.lengthSqr() > 90.0 * 90.0 || !this.hasLineOfSight(target)) {
            return;
        }
        DragonFireball ball = new DragonFireball(this.level(), this, to.normalize());
        ball.moveTo(mouth.x, mouth.y, mouth.z, 0.0F, 0.0F);
        this.level().addFreshEntity(ball);
        if (!this.isSilent()) {
            this.level().levelEvent(null, 1017, this.blockPosition(), 0);
        }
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

    /** The name carries Thuy Lei's mark, so that the client draws his bar for it. */
    @Override
    public Component getDisplayName() {
        return super.getDisplayName().copy().withStyle(style -> style.withInsertion(ThuyLei.BAR));
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    /** The Ender Dragon's constructor takes no type but its own, so it has to be said again here. */
    @Override
    public EntityType<?> getType() {
        return ThuyLeiRegistry.THUY_LEI_WYRM.get();
    }

    /** Wingless: nothing to beat. */
    @Override
    public void onFlap() {
    }

    /**
     * Its only voice is its own roar, sent from the server: on the client it is kept silent, so that the Ender
     * Dragon's growls never play over it.
     */
    @Override
    public boolean isSilent() {
        return this.level().isClientSide || super.isSilent();
    }

    @Nullable
    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return null;
    }

    /** As he finally falls in his court, the End opens for those who beat him. */
    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        // Gone without being beaten: what its breath woke goes with it
        if (!this.level().isClientSide && reason.shouldDestroy()) {
            TruePotential.revoke(this);
        }
    }

    @Override
    protected void tickDeath() {
        if (this.dragonDeathTime == 0) {
            this.roar(1.6F);
        }
        super.tickDeath();
        if (this.dragonDeathTime == 1 && this.level() instanceof ServerLevel server) {
            // Whoever fought it is left its talisman, and what its breath woke in them is theirs to keep
            TruePotential.victory(server, this, this.arenaCentre());
        }
        if (this.dragonDeathTime == 200 && this.level() instanceof ServerLevel server) {
            CourtEnd.victory(server);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
