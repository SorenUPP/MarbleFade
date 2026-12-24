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
    /**
     * How far through its death it is, from the server: a client that loses sight of it and finds it again would
     * otherwise start its death over, drawn at its usual size.
     */
    private static final EntityDataAccessor<Integer> DEATH_TIME =
            SynchedEntityData.defineId(ThuyLeiWyrm.class, EntityDataSerializers.INT);
    /**
     * How far from the middle of the arena it ever goes as it dies: everyone there must keep it in sight, and a server
     * with a view of ten chunks sees no further than 160 blocks.
     */
    private static final double DEATH_REACH = 155.0;
    /** How much higher it swims where it cuts in over a corner of the court, clear over the towers there. */
    private static final double CORNER_LIFT = 55.0;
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
    /**
     * Its death, in ticks from its fall: it vanishes, everyone who fought it is brought to the middle of the arena, and
     * it comes up out of the deep at the side of the arena, bigger and longer than it fought; it swims round the outside
     * of the arena, drops back down beside it and rears up high at its side, turns its head on the middle and gathers
     * its fire, and bursts apart from the tail up before it can loose it.
     */
    public static final int VANISH = 20;
    public static final int EMERGE = 60;
    public static final int FLOAT = 220;
    public static final int DIP = 30;
    public static final int RISE = 310;
    /** Whoever fought it is brought to the middle on this tick, while it is out of sight. */
    private static final int GATHER = 8;
    /** Once its fire goes off: how fast the blast tears down its body, when that is, and how long its pieces fly. */
    public static final float BURST_STEP = 0.45F;
    public static final int HEAD_BURST = 300;
    /** From when it starts to swell, swimming round the arena, until it has reared up. */
    public static final int GROW_FROM = 140;
    public static final int PIECE = 20;
    public static final int GONE = RISE + HEAD_BURST + 2 + (int) Math.ceil(ThuyLeiWyrm.SEGMENTS * BURST_STEP) + PIECE;
    /**
     * How big it is as it dies, against the size it fought at, its body as much longer as it is thicker: bigger as it
     * swims round the arena, and gigantic as it rears up at the end.
     */
    public static final float GIANT = 1.5F;
    public static final float LOOM = 6.0F;
    /** How far below the floor it lies hidden beside the arena, and how far out from the middle. */
    private static final double DEPTH = 35.0;
    private static final double COURT_OUT = 140.0;
    /**
     * How far out from the middle it comes straight up at the end, clear of the court's walls and towers; how high over
     * the floor it climbs, far over their tops; and how far out from the middle its neck has curved in over the arena.
     */
    private static final double RISE_OUT = 150.0;
    private static final double RISE_HIGH = 140.0;
    private static final double RISE_IN = 80.0;
    /** A step this far in one tick is a jump, not flight: its body is laid out again rather than strung across it. */
    private static final double JUMP = 40.0;
    /** How far over the court's floor it swims round the outside of it as a giant, and how far clear of its edges. */
    private static final double COURT_OVER = 40.0;
    private static final double COURT_HALF = 117.5;
    private static final double COURT_CLEAR = 18.0;
    /** From when it turns its head on the middle of the arena, as it comes up at the side. */
    public static final int LOOK = RISE - 25;
    /** Where it hides beside the arena, and how its body goes round there. */
    private Vec3 hide = Vec3.ZERO;
    /** How many segments its body has and where the middle of each lies along it, in blocks at its usual size. */
    public static final int SEGMENTS = 54;
    @Nullable
    private Player killer;
    /** When it next screams its roar as it gathers its fire, in ticks after it began. */
    private int nextScream;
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
        builder.define(DEATH_TIME, 0);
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
        if (this.trail.blank() && this.isDeadOrDying()) {
            // Come into sight partway through its death: laid out hanging down below where it is
            this.trail.reset(new Vec3(0.0, 1.0, 0.0));
        } else if (this.trail.jumped(this.position(), JUMP)) {
            // Moved in one go: dying it hangs straight down out of sight below where it came to, otherwise as it was
            this.trail.reset(this.isDeadOrDying() ? new Vec3(0.0, 1.0, 0.0) : this.trail.heading(1.0F));
        }
        this.trail.push(this.position(), this.flare, null);
        if (this.isDeadOrDying() && this.dragonDeathTime >= LOOK) {
            // Its head turned on the middle of the arena, where those who fought it stand
            Vec3 look = this.deathLook();
            if (look != null) {
                this.trail.face(look.subtract(this.along(-HEAD * this.scale(1.0F), 1.0F)), 0.4F);
            }
        }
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
            float k = this.scale(1.0F);
            Vec3 at = this.along((this.random.nextDouble() * BODY - HEAD) * k, 1.0F)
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
        if (this.isDeadOrDying()) {
            // The vanilla dragon stops following the server once dead and bursts at random about its middle; this one
            // is moved through its whole death, so the client keeps following it
            if (this.level().isClientSide) {
                if (this.lerpSteps > 0) {
                    this.lerpPositionAndRotationStep(this.lerpSteps, this.lerpX, this.lerpY, this.lerpZ, this.lerpYRot,
                            this.lerpXRot);
                    this.lerpSteps--;
                }
            } else {
                this.bossEvent.setProgress(0.0F);
            }
            return;
        }
        Vec3 before = this.position();
        if (!this.level().isClientSide && this.level() instanceof ServerLevel level && this.keepCourt(level)) {
            return;
        }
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

    /** The last game time anyone was near it, or -1 before it has looked. */
    private long alone = -1;

    /**
     * Left alone long enough, with no one near, he gives up this shape: back in his court as himself, whole again.
     * Whether it has; kept by the game's clock, so time away from the End counts too.
     */
    private boolean keepCourt(ServerLevel level) {
        long now = level.getGameTime();
        if (this.alone >= 0 && now - this.alone > CourtEnd.ALONE) {
            BlockPos home = this.getFightOrigin();
            ThuyLei boss = ThuyLeiRegistry.THUY_LEI.get().create(level);
            if (boss != null) {
                boss.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, this.getYRot(), 0.0F);
                boss.setPersistenceRequired();
                level.addFreshEntity(boss);
                CourtEnd.track(level, boss, home);
                this.remove(RemovalReason.DISCARDED);
                return true;
            }
        }
        if (this.alone < 0 || CourtEnd.watched(this)) {
            this.alone = now;
        }
        if (now % 20 == 0) {
            CourtEnd.track(level, this, this.getFightOrigin());
        }
        return false;
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("Alone", this.alone);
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
        if (tag.contains("Alone")) {
            this.alone = tag.getLong("Alone");
        }
    }

    private void fly(Vec3 before) {
        // One brought in without him has no arena of its own: where it first is will do
        if (this.getFightOrigin().equals(BlockPos.ZERO)) {
            this.setFightOrigin(BlockPos.containing(this.getX(), this.groundAt(this.position()), this.getZ()));
        }
        EnderDragonPhase<?> phase = this.getPhaseManager().getCurrentPhase().getPhase();
        if (phase == EnderDragonPhase.DYING) {
            // The vanilla dragon flies to the portal before it dies: this one dies where it is, and its own death
            // takes it from there
            if (this.move != NONE) {
                this.setMove(NONE);
            }
            this.setHealth(0.0F);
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
        this.dragonDeathTime++;
        if (this.level() instanceof ServerLevel level) {
            this.entityData.set(DEATH_TIME, this.dragonDeathTime);
            this.dying(level, this.dragonDeathTime);
        } else {
            // Kept in step with the server, and caught up at once if it was out of sight for a while
            int told = this.entityData.get(DEATH_TIME);
            if (told > 0 && Math.abs(told - this.dragonDeathTime) > 2) {
                this.dragonDeathTime = told;
            }
        }
    }

    /** How big it is drawn at the given tick of its death, against its usual size. */
    public static float deathScale(float t) {
        if (t <= 0.0F) {
            return 1.0F;
        }
        // Swelling steadily from late in its swim round the arena, through its drop beside it, until it has reared up
        return t <= GROW_FROM ? GIANT : GIANT + (LOOM - GIANT) * smooth((t - GROW_FROM) / (RISE - GROW_FROM));
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Out of sight as it vanishes, until it has been moved beside the arena. */
    public boolean hidden(float partialTick) {
        return this.isDeadOrDying() && this.dragonDeathTime - 1 + partialTick < VANISH;
    }

    /** How big it is drawn just now, against its usual size. */
    public float scale(float partialTick) {
        return this.isDeadOrDying() ? deathScale(this.dragonDeathTime - 1 + partialTick) : 1.0F;
    }

    /** Ticks since it began to burst apart, or below 0 before. */
    public float ruin(float partialTick) {
        return this.isDeadOrDying() ? this.dragonDeathTime - 1 + partialTick - RISE : -1.0F;
    }

    /** When each segment bursts, in ticks after it begins to break, from the tail up; -1 is the head, last of all. */
    public static float burstAt(int segment) {
        // The fire goes off in its jaws: its head first, then the blast tears down its body to the tail
        return segment < 0 ? HEAD_BURST : HEAD_BURST + 2 + segment * BURST_STEP;
    }

    /** Where the middle of a segment lies along its body, in blocks at its usual size: must match SerpentModel. */
    public static double segmentArc(int segment) {
        return -HEAD + (5.0 / 16.0 + segment * 10.0 / 16.0) * 2.6;
    }

    /**
     * Moves it along the way it wants to go, eased in, but never into anything: the blocks under its head and ahead of
     * it are looked at, and where it would come too near them it climbs over instead. Its body follows the line its head
     * flies, so where the head goes clear, so does the rest of it.
     */
    private void glideDead(Vec3 wanted, double ease) {
        float k = deathScale(this.dragonDeathTime);
        double clear = 3.2 * k + 2.0;
        Vec3 head = this.along(-HEAD * k, 1.0F);
        Vec3 flat = wanted.multiply(1.0, 0.0, 1.0);
        Vec3 way = flat.lengthSqr() > 1.0E-6 ? flat.normalize() : Vec3.ZERO;
        double need = Double.NEGATIVE_INFINITY;
        for (double ahead : new double[]{0.0, 4.0, 10.0, 18.0, 28.0}) {
            Vec3 at = head.add(way.scale(ahead + flat.length() * SPEED * 4.0));
            need = Math.max(need, this.groundAt(at) + clear);
            need = Math.max(need, this.groundAt(this.position().add(way.scale(ahead))) + clear);
        }
        double low = Math.min(this.getY(), head.y);
        if (low < need) {
            // Up and over: hardly on at all until it is clear
            double climb = Math.max(wanted.y, Math.min(1.6, (need - low) * 0.2 + 0.3));
            wanted = new Vec3(wanted.x * 0.25, climb, wanted.z * 0.25);
        }
        this.velocity = this.velocity.lerp(wanted, ease);
        this.setPos(this.position().add(this.velocity.scale(SPEED)));
        this.setDeltaMovement(this.velocity.scale(SPEED));
    }

    private Vec3 toward(Vec3 goal, double speed) {
        Vec3 to = goal.subtract(this.position());
        double distance = to.length();
        return distance > 1.0E-3 ? to.scale(Math.min(speed, distance * 0.08 + 0.3) / distance) : Vec3.ZERO;
    }

    private Vec3 round(Vec3 centre, double radius, double height, double speed, double climb) {
        Vec3 out = this.position().subtract(centre).multiply(1.0, 0.0, 1.0);
        double distance = out.length();
        out = distance > 1.0E-3 ? out.scale(1.0 / distance) : new Vec3(1.0, 0.0, 0.0);
        Vec3 tangent = this.coilClockwise ? new Vec3(-out.z, 0.0, out.x) : new Vec3(out.z, 0.0, -out.x);
        return tangent.scale(speed)
                .add(out.scale(Mth.clamp((radius - distance) * 0.1, -speed, speed)))
                .add(0.0, Mth.clamp((height - this.getY()) * 0.08, -climb, climb), 0.0);
    }

    /** Where its jaws are at the size it is, a little past the end of its head and below the line of it. */
    private Vec3 deathMouth() {
        return this.deathMouth(1.0F);
    }

    public Vec3 deathMouth(float partialTick) {
        float k = this.scale(partialTick);
        Vec3 way = this.heading(partialTick);
        Vec3 side = way.cross(new Vec3(0.0, 1.0, 0.0));
        Vec3 up = side.lengthSqr() > 1.0E-6 ? side.normalize().cross(way) : new Vec3(0.0, 0.0, 1.0);
        return this.getPosition(partialTick).add(way.scale((HEAD + 2.6) * k)).subtract(up.scale(1.1 * k));
    }

    /** How far its fire reaches round the middle of the ball, slow to kindle and swelling ever faster. */
    public static double fireRadius(float charge, float k) {
        return (0.3 + 4.5 * Math.pow(Mth.clamp(charge, 0.0F, 1.0F), 1.3)) * k;
    }

    /** Where the middle of the ball of fire is, held out ahead of its jaws so that none of it is hidden in them. */
    public Vec3 fireCentre(float charge, float partialTick) {
        return this.deathMouth(partialTick).add(this.heading(partialTick)
                .scale(fireRadius(charge, this.scale(partialTick)) * 0.95 + this.scale(partialTick)));
    }

    /** How far it has gathered its fire, from 0 to 1, or below 0 when it gathers none. */
    public float charge(float partialTick) {
        float ruin = this.ruin(partialTick);
        return ruin < 0.0F || ruin > HEAD_BURST ? -1.0F : ruin / HEAD_BURST;
    }

    /**
     * What it turns its head on at the end: the middle of the arena on the server, and on each client whoever is
     * watching, who has been brought there.
     */
    @Nullable
    private Vec3 deathLook() {
        if (this.level() instanceof ServerLevel) {
            return this.arenaCentre().add(0.0, 1.6, 0.0);
        }
        Player near = this.level().getNearestPlayer(this, 400.0);
        return near == null ? null : near.getEyePosition();
    }

    /**
     * The way round the outside of the court, clear of its square edges: how far out from the middle it should be,
     * the way it lies just now.
     */
    private double around(Vec3 centre, boolean court, double reach) {
        if (!court) {
            return reach + 30.0;
        }
        Vec3 out = this.position().subtract(centre);
        double big = Math.max(Math.abs(out.x), Math.abs(out.z));
        double flat = Math.sqrt(out.x * out.x + out.z * out.z);
        // Out to the square's edge the way it lies, and clear of it
        // Further out the bigger it has grown
        double clear = COURT_HALF + COURT_CLEAR + 2.0 * deathScale(this.dragonDeathTime);
        // But never so far out that those in the middle lose sight of it: past the corners it cuts in over them, as
        // high as it has to be to clear them
        return Math.min(DEATH_REACH, big < 1.0E-3 ? clear : clear * flat / big);
    }

    /** How far it is into cutting over a corner of the court, from 0 along an edge to 1 right over the corner. */
    private double overCorner(Vec3 centre, boolean court) {
        if (!court) {
            return 0.0;
        }
        Vec3 out = this.position().subtract(centre);
        double big = Math.max(Math.abs(out.x), Math.abs(out.z));
        double flat = Math.sqrt(out.x * out.x + out.z * out.z);
        double square = big < 1.0E-3 ? 0.0 : (COURT_HALF + COURT_CLEAR) * flat / big;
        double cut = (square - DEATH_REACH + 25.0) / 40.0;
        cut = Mth.clamp(cut, 0.0, 1.0);
        return cut * cut * (3.0 - 2.0 * cut);
    }

    private void dying(ServerLevel level, int t) {
        Vec3 centre = this.arenaCentre();
        boolean court = this.inCourt();
        double reach = court ? 72.0 : 45.0;
        double out = court ? COURT_OUT : reach + 35.0;
        if (t == 1) {
            this.killer = this.lastHurtByPlayer;
            this.coilClockwise = this.random.nextBoolean();
            this.roar(1.6F);
            this.vanish(level);
            // Gone from where it fell, and laid out hanging straight down out of sight below the side of the arena
            // it was nearest, clear of the corners
            this.hide = centre.add(this.side(centre, court).scale(out)).add(0.0, -DEPTH, 0.0);
            this.setPos(this.hide);
            this.velocity = new Vec3(0.0, 0.4, 0.0);
            this.setDeltaMovement(this.velocity.scale(SPEED));
            this.trail.reset(new Vec3(0.0, 1.0, 0.0));
        }
        if (t == GATHER) {
            this.gather(level, centre);
        }
        if (t < VANISH) {
            // Waiting down there, unseen
            this.glideDead(Vec3.ZERO, 0.3);
        } else if (t <= EMERGE) {
            if (t == VANISH + 6) {
                this.roar(2.0F);
            }
            // Up out of the deep beside the arena, and out over its edge to swim round it
            Vec3 side = this.hide.subtract(centre).multiply(1.0, 0.0, 1.0).normalize();
            Vec3 goal = centre.add(side.scale(this.around(centre, court, reach) + 6.0)).add(0.0, COURT_OVER, 0.0);
            this.glideDead(this.toward(goal, 2.0), 0.15);
        } else if (t <= FLOAT) {
            // Swimming round the outside of the arena on slow waves, and climbing high over its corners where it has to
            // cut in over them
            double height = centre.y + COURT_OVER + 6.0 * Math.sin(t * 0.08) + CORNER_LIFT * this.overCorner(centre, court);
            this.glideDead(this.round(centre, this.around(centre, court, reach), height, 1.3, 1.2), 0.2);
        } else if (t <= RISE) {
            if (t == FLOAT + 1) {
                // It comes up on the side of the arena it is nearest, so it never has to cross it to get there
                this.hide = centre.add(this.side(centre, court).scale(court ? RISE_OUT : out))
                        .add(0.0, -DEPTH, 0.0);
            }
            if (t - FLOAT < DIP) {
                // Down beside the arena
                this.glideDead(this.toward(this.hide, 2.8), 0.2);
            } else {
                if (t - FLOAT == DIP) {
                    this.riseRoar(level);
                }
                // Then straight up beside the arena, far over its towers, and curving in over it toward the middle:
                // chasing a point a little ahead of it along that curve, so its body is laid along it
                float u = Math.min(1.0F, (t - FLOAT - DIP) / (float) (RISE - FLOAT - DIP - 10) + 0.18F);
                this.glideDead(this.toward(this.rearing(centre, court ? RISE_OUT : out, u), 3.2), 0.2);
            }
        } else {
            // Reared up high at the side of the arena and held there, its head on those in the middle, it gathers its
            // fire, but it breaks apart from the tail up before it can loose it
            this.glideDead(Vec3.ZERO, 0.25);
            int ruin = t - RISE;
            if (ruin <= HEAD_BURST) {
                this.charge(level, ruin);
            }
            this.burst(level, ruin, centre);
        }
    }

    /**
     * The curve it rears up along at the end, from 0 down where it lies beside the arena to 1 at its top: straight up
     * outside the arena, bending in over it toward the middle near the top.
     */
    private Vec3 rearing(Vec3 centre, double outside, float u) {
        Vec3 side = this.hide.subtract(centre).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 start = this.hide;
        Vec3 bend = centre.add(side.scale(outside)).add(0.0, RISE_HIGH, 0.0);
        Vec3 top = centre.add(side.scale(RISE_IN)).add(0.0, RISE_HIGH, 0.0);
        double v = 1.0 - u;
        return start.scale(v * v).add(bend.scale(2.0 * v * u)).add(top.scale(u * u));
    }

    /**
     * Its great roar as it rears up gigantic, heard by everyone who fought it as loud as if it were on top of them:
     * sent to each from a little way off toward it, so that it still comes from where it is.
     */
    private void riseRoar(ServerLevel level) {
        Vec3 from = this.position();
        var sound = ThuyLeiRegistry.WYRM_RISE_ROAR;
        long seed = this.random.nextLong();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(from) > 400.0 * 400.0) {
                continue;
            }
            Vec3 ear = player.getEyePosition();
            Vec3 to = from.subtract(ear);
            Vec3 at = to.lengthSqr() > 1.0E-6 ? ear.add(to.normalize().scale(Math.min(12.0, to.length()))) : ear;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(sound,
                    SoundSource.HOSTILE, at.x, at.y, at.z, 2.0F, 1.0F, seed));
        }
    }

    /** The side of the arena it is nearest, out from the middle: in the court, straight out past the middle of an edge. */
    private Vec3 side(Vec3 centre, boolean court) {
        Vec3 away = this.position().subtract(centre).multiply(1.0, 0.0, 1.0);
        away = away.lengthSqr() > 1.0 ? away.normalize() : new Vec3(1.0, 0.0, 0.0);
        if (court) {
            away = Math.abs(away.x) > Math.abs(away.z) ? new Vec3(Math.signum(away.x), 0.0, 0.0)
                    : new Vec3(0.0, 0.0, Math.signum(away.z));
        }
        return away;
    }

    /** A burst of smoke and crimson along its whole body where it fell, as it vanishes from there. */
    private void vanish(ServerLevel level) {
        for (int i = 0; i < SEGMENTS; i += 2) {
            Vec3 at = this.along(segmentArc(i), 1.0F);
            far(level, ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 10, 1.4, 1.4, 1.4, 0.04);
            far(level, RED, at.x, at.y, at.z, 12, 1.4, 1.4, 1.4, 0.0);
            far(level, ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 16, 1.2, 1.2, 1.2, 0.3);
        }
        Vec3 head = this.along(-HEAD, 1.0F);
        far(level, ParticleTypes.EXPLOSION_EMITTER, head.x, head.y, head.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, head.x, head.y, head.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 8.0F, 0.5F);
    }

    /**
     * Everyone who fought it is brought to the middle of the arena as it drops out of sight, facing the way it went,
     * to see what comes up out of the deep.
     */
    private void gather(ServerLevel level, Vec3 centre) {
        double reach = 300.0;
        int n = 0;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive() || player.distanceToSqr(centre) > reach * reach) {
                continue;
            }
            double angle = n++ * 2.39996;
            double spread = n == 1 ? 0.0 : 1.5 + 0.4 * n;
            Vec3 at = centre.add(Math.cos(angle) * spread, 0.0, Math.sin(angle) * spread);
            float yaw = (float) (Mth.atan2(this.hide.z - at.z, this.hide.x - at.x) * Mth.RAD_TO_DEG) - 90.0F;
            player.teleportTo(level, at.x, at.y, at.z, yaw, 0.0F);
            player.fallDistance = 0.0F;
            level.playSound(null, at.x, at.y, at.z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.8F);
        }
    }

    /**
     * Its last breath: crimson fire gathered in its jaws, the colour of its lightning, a ball of it growing and drawing
     * in sparks from all round, crackling louder and louder, meant for those below it. It never comes.
     */
    private void charge(ServerLevel level, int ruin) {
        float k = deathScale(this.dragonDeathTime);
        float build = Mth.clamp(ruin / (float) HEAD_BURST, 0.0F, 1.0F);
        Vec3 mouth = this.fireCentre(build, 1.0F);
        double size = fireRadius(build, k);
        // Drawn in from all round, faster as it builds
        for (int i = 0; i < 10 + (int) (40 * build); i++) {
            Vec3 dir = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-4) {
                continue;
            }
            dir = dir.normalize();
            double from = size * (2.5 + this.random.nextDouble() * 2.0);
            Vec3 at = mouth.add(dir.scale(from));
            Vec3 in = dir.scale(-from * 0.12);
            far(level, ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 0, in.x, in.y, in.z, 1.0);
            far(level, SPARK, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        // The ball itself, a heart of crimson light
        far(level, RED, mouth.x, mouth.y, mouth.z, 14 + (int) (40 * build), size * 0.5, size * 0.5, size * 0.5, 0.0);
        far(level, SPARK, mouth.x, mouth.y, mouth.z, 6 + (int) (20 * build), size * 0.4, size * 0.4, size * 0.4, 0.0);
        if (ruin % 4 == 0) {
            far(level, ParticleTypes.ELECTRIC_SPARK, mouth.x, mouth.y, mouth.z, 6, size, size, size, 0.6);
        }
        // Crackling louder and higher as it builds, with thunder rolling under it
        if (ruin % 5 == 0) {
            this.boom(level, mouth, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.25F + 0.75F * build, 0.5F + 0.9F * build);
        }
        if (ruin % 40 == 0) {
            this.boom(level, mouth, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.3F + 0.6F * build, 0.55F + 0.35F * build);
        }
        if (ruin == 2) {
            this.boom(level, mouth, ThuyLeiRegistry.WYRM_THUNDER.get(), 1.0F, 0.8F);
        }
        // Screaming its roar over and over as it gathers, closer and closer together, louder and wilder
        if (ruin >= this.nextScream) {
            this.boom(level, mouth, ThuyLeiRegistry.WYRM_RISE_ROAR.get(), 0.7F + 0.6F * build,
                    0.85F + 0.25F * build + (this.random.nextFloat() - 0.5F) * 0.2F);
            this.nextScream = ruin + Mth.floor(Mth.lerp(build, 45.0F, 14.0F)) + this.random.nextInt(6);
        }
    }

    /**
     * Particles seen from anywhere round the arena: sent normally they reach only those within 32 blocks, and all of
     * its death is far bigger than that.
     */
    private static void far(ServerLevel level, net.minecraft.core.particles.ParticleOptions type, double x, double y,
                            double z, int count, double dx, double dy, double dz, double speed) {
        for (ServerPlayer player : level.players()) {
            level.sendParticles(player, type, true, x, y, z, count, dx, dy, dz, speed);
        }
    }

    /**
     * The fire going off in its jaws, as bright as the sun: a blinding flash, a ball of explosions as wide as the fire
     * was, a shockwave rolling out from it, and a boom everyone who fought it hears as if it were on top of them.
     */
    private void blast(ServerLevel level) {
        float k = deathScale(this.dragonDeathTime);
        Vec3 at = this.fireCentre(1.0F, 1.0F);
        double r = fireRadius(1.0F, k);
        far(level, ParticleTypes.FLASH, at.x, at.y, at.z, 12, r * 0.3, r * 0.3, r * 0.3, 0.0);
        far(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 40, r * 0.6, r * 0.6, r * 0.6, 0.0);
        far(level, ParticleTypes.EXPLOSION, at.x, at.y, at.z, 120, r, r, r, 0.0);
        far(level, RED, at.x, at.y, at.z, 300, r, r, r, 0.0);
        far(level, ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 200, r * 0.8, r * 0.8, r * 0.8, 2.0);
        far(level, SPARK, at.x, at.y, at.z, 200, r * 0.8, r * 0.8, r * 0.8, 0.0);
        // The shockwave: a ring and a shell of fire and smoke thrown out from the middle
        for (int i = 0; i < 240; i++) {
            Vec3 dir;
            if (i < 120) {
                double a = Mth.TWO_PI * i / 120.0;
                dir = new Vec3(Math.cos(a), 0.0, Math.sin(a));
            } else {
                dir = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
                if (dir.lengthSqr() < 1.0E-4) {
                    continue;
                }
                dir = dir.normalize();
            }
            Vec3 from = at.add(dir.scale(r * 0.5));
            double speed = 2.5 + this.random.nextDouble() * 1.5;
            far(level, i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CAMPFIRE_COSY_SMOKE, from.x, from.y,
                    from.z, 0, dir.x, dir.y, dir.z, speed);
        }
        this.boom(level, at, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.45F);
        this.boom(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, 2.0F, 0.5F);
        this.boom(level, at, SoundEvents.LIGHTNING_BOLT_IMPACT, 2.0F, 0.5F);
        this.boom(level, at, ThuyLeiRegistry.WYRM_THUNDER.get(), 2.0F, 0.7F);
        if (!this.isSilent()) {
            level.globalLevelEvent(1028, this.blockPosition(), 0);
        }
    }

    /** How many smaller blasts go off round the great one, one after another, as the fire in it bursts. */
    public static final int AFTERSHOCKS = 12;

    /** When each of the smaller blasts goes off, in ticks after the great one. */
    public static float aftershockAt(int i) {
        return 3.0F + i * 2.4F;
    }

    /** Where each of the smaller blasts goes off, against the middle of the great one, in its radii. */
    public static Vec3 aftershockSpot(int i) {
        double y = 1.0 - 2.0 * (i + 0.5) / AFTERSHOCKS;
        double ring = Math.sqrt(1.0 - y * y);
        double a = i * 2.39996;
        double reach = 1.2 + 0.9 * (0.5 + 0.5 * Math.sin(i * 3.7));
        return new Vec3(ring * Math.cos(a), y * 0.75, ring * Math.sin(a)).scale(reach);
    }

    /**
     * After the great blast: smaller blasts going off round it one after another, burning embers raining down out of
     * it, and smoke rolling where it was.
     */
    private void afterBlast(ServerLevel level, int since) {
        float k = deathScale(this.dragonDeathTime);
        Vec3 at = this.fireCentre(1.0F, 1.0F);
        double r = fireRadius(1.0F, k);
        for (int i = 0; i < AFTERSHOCKS; i++) {
            if (Mth.floor(aftershockAt(i)) != since) {
                continue;
            }
            Vec3 spot = at.add(aftershockSpot(i).scale(r));
            double spread = r * 0.25;
            far(level, ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y, spot.z, 3, spread, spread, spread, 0.0);
            far(level, ParticleTypes.FLASH, spot.x, spot.y, spot.z, 1, 0.0, 0.0, 0.0, 0.0);
            far(level, SPARK, spot.x, spot.y, spot.z, 40, spread, spread, spread, 0.0);
            far(level, RED, spot.x, spot.y, spot.z, 40, spread, spread, spread, 0.0);
            far(level, ParticleTypes.ELECTRIC_SPARK, spot.x, spot.y, spot.z, 30, spread, spread, spread, 1.2);
            this.boom(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.6F + this.random.nextFloat() * 0.3F);
            this.boom(level, spot, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.0F, 0.6F + this.random.nextFloat() * 0.4F);
        }
        if (since < 40) {
            // Embers thrown out and raining down, and smoke where the fire was
            for (int i = 0; i < 12; i++) {
                Vec3 dir = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() * 0.5 + 0.3,
                        this.random.nextGaussian());
                if (dir.lengthSqr() < 1.0E-4) {
                    continue;
                }
                dir = dir.normalize();
                Vec3 from = at.add(dir.scale(r * (0.5 + this.random.nextDouble())));
                far(level, ParticleTypes.ELECTRIC_SPARK, from.x, from.y, from.z, 0, dir.x, dir.y, dir.z,
                        1.2 + this.random.nextDouble());
                far(level, this.random.nextBoolean() ? RED : SPARK, from.x, from.y, from.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            far(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.x, at.y, at.z, 10, r * 0.7, r * 0.5, r * 0.7, 0.08);
            far(level, ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 16, r * 0.8, r * 0.6, r * 0.8, 0.1);
            far(level, EMBER, at.x, at.y - r * 0.3, at.z, 14, r, r * 0.4, r, 0.0);
        }
    }

    /** A sound everyone who fought it hears loud, sent to each from a little way off toward where it is. */
    private void boom(ServerLevel level, Vec3 from, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        long seed = this.random.nextLong();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(from) > 500.0 * 500.0) {
                continue;
            }
            Vec3 ear = player.getEyePosition();
            Vec3 to = from.subtract(ear);
            Vec3 at = to.lengthSqr() > 1.0E-6 ? ear.add(to.normalize().scale(Math.min(12.0, to.length()))) : ear;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    net.minecraft.core.Holder.direct(sound), SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, seed));
        }
    }

    /** Each segment as it bursts, from the head down to the tail, and then it is gone and those who beat it are rewarded. */
    private void burst(ServerLevel level, int ruin, Vec3 centre) {
        float k = deathScale(this.dragonDeathTime);
        for (int i = 0; i < SEGMENTS; i++) {
            if (Mth.floor(burstAt(i)) != ruin - 1) {
                continue;
            }
            Vec3 at = this.along(segmentArc(i) * k, 1.0F);
            double spread = 1.6 * k;
            if (i % 3 == 0) {
                far(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            far(level, ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, spread, spread, spread, 0.0);
            far(level, RED, at.x, at.y, at.z, 24, spread, spread, spread, 0.0);
            far(level, ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 16, spread, spread, spread, 0.6);
            far(level, SPARK, at.x, at.y, at.z, 8, spread, spread, spread, 0.0);
            if (i % 6 == 0) {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE,
                        10.0F, 0.55F + this.random.nextFloat() * 0.3F);
            }
        }
        if (ruin == HEAD_BURST - 6) {
            this.roar(2.5F);
        }
        if (ruin == HEAD_BURST + 1) {
            this.blast(level);
        } else if (ruin > HEAD_BURST + 1) {
            this.afterBlast(level, ruin - HEAD_BURST - 1);
        }
        if (this.dragonDeathTime >= GONE) {
            if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)) {
                int award = net.neoforged.neoforge.event.EventHooks.getExperienceDrop(this, this.killer, 500);
                net.minecraft.world.entity.ExperienceOrb.award(level, centre.add(0.0, 2.0, 0.0), award);
            }
            // Whoever fought it is left its talisman, and what its breath woke in them is theirs to keep
            TruePotential.victory(level, this, centre);
            CourtEnd.victory(level);
            this.remove(RemovalReason.KILLED);
            this.gameEvent(net.minecraft.world.level.gameevent.GameEvent.ENTITY_DIE);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
