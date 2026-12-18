package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * How she fights once fallen: she backs slowly away, is suddenly beside her target on another side, and drives one
 * hand into the ground, and her copies follow: either two leaping from her sides to do the same after her, or three
 * closing a square round the target and rushing in. Now and then she first blinks about them, loosing a red beam from
 * each place.
 *
 * At a fifth she also rises into the sky and has copies fire down on them (see SeraphSkyfire).
 *
 * At half health she also dashes in to punch them in the face, every other time, and every fifteen seconds shuts
 * them in a cage of red beams. Every so often she takes to the air and brings a barrage of diving copies down on
 * them (see SeraphBarrage).
 */
final class SeraphRageGoal extends Goal {
    /** Time to straighten from her landing before she moves. */
    private static final int FIRST_WAIT = 40;
    private static final int BACK_OFF = 35;
    private static final double BACK_SPEED = 0.07;
    private static final double FAR_ENOUGH = 10.0;
    /** How close to the target she appears to strike. */
    private static final double STRIKE_FROM = 2.2;
    /** When in the punch the hand lands, and when it is over. */
    static final int IMPACT = 14;
    private static final int PUNCH = 30;
    static final double IMPACT_AHEAD = 1.2;
    private static final double IMPACT_RADIUS = 3.0;
    private static final float IMPACT_DAMAGE = 10.0F;
    /** One cycle in this many brings the beams. */
    private static final int BEAM_CHANCE = 3;
    private static final int BEAMS = 3;
    private static final int BEAM_TIME = SeraphBeam.FIRE + 6;
    private static final double BEAM_FROM = 7.0;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.45F, 0.02F, 0.04F), 1.6F);

    /** The dash: ticks to draw back, the most it can last, its speed, and the pause after. */
    static final int WINDUP = 12;
    private static final int DASH_TICKS = 12;
    private static final double DASH_SPEED = 0.85;
    private static final double FIST_REACH = 1.6;
    private static final float FACE_DAMAGE = 12.0F;
    private static final int FOLLOW_THROUGH = 10;
    /** From the end of one cage to the start of the next, and before the first. */
    private static final int CAGE_REST = 300;
    private static final int FIRST_CAGE = 100;
    /** Before her first barrage, and from the end of one to the start of the next. */
    private static final int FIRST_BARRAGE = 200;
    private static final int BARRAGE_REST = 400;
    /** From the end of one volley from the sky to the start of the next. */
    private static final int SKYFIRE_REST = 500;

    private enum Step { WAIT, BACK, BEAM, PUNCH, DASH, CAGE, BARRAGE, SKYFIRE }

    private final Seraph seraph;
    private Step step = Step.WAIT;
    private int ticks;
    private int beams;
    /** These outlast a pause in the fight. */
    private boolean halved;
    private boolean desperate;
    private int skyWait;
    private final SeraphSkyfire skyfire;
    private int cageWait;
    private int barrageWait = FIRST_BARRAGE;
    private final SeraphBarrage barrage;
    /** The copies that repeat her slam. */
    private final SeraphBarrage echoes;
    private boolean dashNext = true;
    /** The way of the dash under way, and when it ended. Zero until then. */
    private Vec3 heading = Vec3.ZERO;
    private int ended;

    SeraphRageGoal(Seraph seraph) {
        this.seraph = seraph;
        this.barrage = new SeraphBarrage(seraph);
        this.echoes = new SeraphBarrage(seraph);
        this.skyfire = new SeraphSkyfire(seraph);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.seraph.getTarget();
        return this.seraph.hasLanded() && target != null && target.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.begin(Step.WAIT);
    }

    @Override
    public void stop() {
        this.barrage.stop();
        this.echoes.stopEcho();
        this.skyfire.stop();
        this.seraph.setAttack(Seraph.RESTING);
    }

    private void begin(Step next) {
        this.step = next;
        this.ticks = 0;
        this.seraph.gliding = false;
        this.seraph.setAttack(Seraph.RESTING);
    }

    @Override
    public void tick() {
        LivingEntity target = this.seraph.getTarget();
        if (target == null) {
            return;
        }
        this.ticks++;
        if (!this.halved && this.seraph.getHealth() <= this.seraph.getMaxHealth() * 0.5F) {
            this.halved = true;
            this.cageWait = FIRST_CAGE;
            this.splash();
            this.sound(SoundEvents.GHAST_SCREAM, 3.0F, 0.5F);
        }
        if (!this.desperate && this.seraph.getHealth() <= this.seraph.getMaxHealth() * 0.2F) {
            this.desperate = true;
            this.skyWait = 0;
            this.splash();
            this.sound(SoundEvents.GHAST_SCREAM, 3.0F, 0.4F);
        }
        if (this.skyWait > 0 && this.step != Step.SKYFIRE) {
            this.skyWait--;
        }
        if (this.cageWait > 0) {
            this.cageWait--;
        }
        if (this.barrageWait > 0 && this.step != Step.BARRAGE) {
            this.barrageWait--;
        }
        this.echoes.echoTick(target);
        switch (this.step) {
            case WAIT -> {
                this.face(target);
                if (this.ticks >= FIRST_WAIT) {
                    this.begin(Step.BACK);
                }
            }
            case BACK -> this.backOff(target);
            case BEAM -> this.beam(target);
            case PUNCH -> this.punch(target);
            case DASH -> this.dash(target);
            case CAGE -> this.cage(target);
            case SKYFIRE -> {
                if (this.skyfire.tick(target)) {
                    this.skyWait = SKYFIRE_REST;
                    this.begin(Step.BACK);
                }
            }
            case BARRAGE -> {
                if (this.barrage.tick(target)) {
                    this.barrage.stop();
                    this.barrageWait = BARRAGE_REST;
                    this.begin(Step.BACK);
                }
            }
        }
    }

    private void backOff(LivingEntity target) {
        this.face(target);
        // Her copies finish before she starts anything else
        boolean waiting = this.echoes.echoing();
        if (!waiting && this.desperate && this.skyWait == 0) {
            this.begin(Step.SKYFIRE);
            if (!this.skyfire.start()) {
                // No room to rise here: try again shortly
                this.skyWait = 100;
                this.begin(Step.BACK);
            }
            return;
        }
        if (!waiting && this.halved && this.cageWait == 0) {
            this.begin(Step.CAGE);
            return;
        }
        if (!waiting && this.barrageWait == 0) {
            this.begin(Step.BARRAGE);
            if (!this.barrage.start()) {
                // No room to rise here: try again shortly
                this.barrageWait = 100;
                this.begin(Step.BACK);
            }
            return;
        }
        Vec3 away = this.seraph.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
        this.seraph.gliding = false;
        if (away.horizontalDistance() < FAR_ENOUGH && away.lengthSqr() > 0.01) {
            Vec3 way = away.normalize();
            if (this.hasFooting(way)) {
                this.seraph.gliding = true;
                this.seraph.setDeltaMovement(way.x * BACK_SPEED, this.seraph.getDeltaMovement().y,
                        way.z * BACK_SPEED);
            }
        }
        if (waiting || this.ticks < BACK_OFF) {
            return;
        }
        boolean dash = this.halved && this.dashNext && this.seraph.hasLineOfSight(target);
        if (this.halved) {
            this.dashNext = !this.dashNext;
        }
        if (dash) {
            this.heading = Vec3.ZERO;
            this.ended = 0;
            this.begin(Step.DASH);
            this.seraph.setAttack(Seraph.DASHING);
            this.sound(SoundEvents.GHAST_WARN, 1.2F, 0.7F);
        } else if (this.seraph.getRandom().nextInt(BEAM_CHANCE) == 0) {
            this.beams = 0;
            this.begin(Step.BEAM);
        } else {
            this.strike(target);
        }
    }

    /** Blinks beside the target and starts the punch, or takes to the beams if there is nowhere to stand. */
    private void strike(LivingEntity target) {
        Vec3 spot = this.spot(target, STRIKE_FROM);
        if (spot == null) {
            this.beams = 0;
            this.begin(Step.BEAM);
            return;
        }
        this.begin(Step.PUNCH);
        this.blink(spot, target);
        this.seraph.setAttack(Seraph.PUNCHING);
        this.sound(SoundEvents.GHAST_WARN, 0.7F, 1.5F);
    }

    private void beam(LivingEntity target) {
        if (this.ticks == 1) {
            Vec3 spot = this.spot(target, BEAM_FROM);
            if (spot != null) {
                this.blink(spot, target);
            }
            this.seraph.setAttack(Seraph.BEAMING);
        }
        if (this.ticks < SeraphBeam.LOCK) {
            this.face(target);
        }
        if (this.ticks == 3) {
            SeraphBeam ray = new SeraphBeam(this.seraph, this.seraph.castingHand(1), target, this.seraph.level());
            ray.redden();
            this.seraph.level().addFreshEntity(ray);
            this.sound(SoundEvents.WARDEN_SONIC_CHARGE, 1.8F, 1.5F);
        }
        if (this.ticks < BEAM_TIME) {
            return;
        }
        if (++this.beams < BEAMS) {
            this.ticks = 0;
        } else {
            this.strike(target);
        }
    }

    /** She keeps the way she faced when she appeared, so the blow can be stepped out of. */
    private void punch(LivingEntity target) {
        if (this.ticks == IMPACT) {
            this.impact();
            // Which way the copies follow is left to chance
            if (this.seraph.getRandom().nextBoolean()) {
                this.echoes.echo(target);
            } else {
                this.echoes.surround(target);
            }
        }
        if (this.ticks >= PUNCH) {
            this.begin(Step.BACK);
        }
    }

    /** Whether there is ground a step this way, not far down. */
    private boolean hasFooting(Vec3 way) {
        Vec3 next = this.seraph.position().add(way.scale(0.8)).add(0.0, 0.5, 0.0);
        double ground = this.seraph.hoverHeight(next);
        return ground != next.y && ground - Seraph.HOVER > this.seraph.getY() - 1.2;
    }

    /** Draws back facing them, then goes straight at where they were: a step aside still beats it. */
    private void dash(LivingEntity target) {
        if (this.ticks < WINDUP) {
            this.face(target);
            return;
        }
        if (this.ticks == WINDUP) {
            this.face(target);
            this.heading = Vec3.directionFromRotation(0.0F, this.seraph.yBodyRot);
            this.sound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.5F, 0.6F);
        }
        this.seraph.gliding = false;
        if (this.ended > 0) {
            if (this.ticks >= this.ended + FOLLOW_THROUGH) {
                this.begin(Step.BACK);
            }
            return;
        }
        Vec3 to = target.position().subtract(this.seraph.position());
        if (to.horizontalDistance() <= FIST_REACH && Math.abs(to.y) < 2.0 && to.dot(this.heading) > 0.0) {
            this.punchFace(target);
            this.ended = this.ticks;
        } else if (this.ticks >= WINDUP + DASH_TICKS || this.seraph.horizontalCollision
                || !this.hasFooting(this.heading)) {
            this.ended = this.ticks;
        } else {
            this.seraph.gliding = true;
            this.seraph.setDeltaMovement(this.heading.x * DASH_SPEED, this.seraph.getDeltaMovement().y,
                    this.heading.z * DASH_SPEED);
            this.splash();
            return;
        }
        this.seraph.setDeltaMovement(0.0, this.seraph.getDeltaMovement().y, 0.0);
    }

    private void punchFace(LivingEntity target) {
        ServerLevel level = (ServerLevel) this.seraph.level();
        if (target.hurt(level.damageSources().mobAttack(this.seraph), FACE_DAMAGE)) {
            target.knockback(1.4, -this.heading.x, -this.heading.z);
            target.hurtMarked = true;
        }
        level.sendParticles(BLOOD, target.getX(), target.getEyeY(), target.getZ(), 45, 0.25, 0.25, 0.25, 0.0);
        SeraphBlood.spill(level, target.position(), 2.5F, this.seraph);
        this.sound(SoundEvents.PLAYER_ATTACK_CRIT, 2.5F, 0.6F);
        this.sound(SoundEvents.MACE_SMASH_AIR, 2.0F, 0.8F);
    }

    /** She holds still with her hands together for as long as it stands. */
    private void cage(LivingEntity target) {
        this.face(target);
        if (this.ticks == 1) {
            this.cageWait = SeraphCage.WARNING + SeraphCage.RED_BURNING + CAGE_REST;
            this.seraph.setAttack(Seraph.CASTING_CAGE);
            SeraphCage cage = new SeraphCage(this.seraph, target, this.seraph.level());
            cage.redden();
            this.seraph.level().addFreshEntity(cage);
            this.sound(SoundEvents.BEACON_ACTIVATE, 2.5F, 0.7F);
        }
        if (this.ticks >= SeraphCage.WARNING + SeraphCage.RED_BURNING) {
            this.begin(Step.BACK);
        }
    }

    private void impact() {
        Vec3 at = this.seraph.position()
                .add(Vec3.directionFromRotation(0.0F, this.seraph.yBodyRot).scale(IMPACT_AHEAD));
        slam(this.seraph, at, IMPACT_RADIUS, IMPACT_DAMAGE);
    }

    /** A fist into the ground: everyone near is hurt and tossed, and blood goes everywhere. No block is touched. */
    static void slam(Seraph by, Vec3 at, double radius, float damage) {
        ServerLevel level = (ServerLevel) by.level();
        AABB reach = new AABB(at, at).inflate(radius, 1.5, radius);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, reach,
                e -> e.isAlive() && !(e instanceof Seraph))) {
            if (victim.position().subtract(at).horizontalDistance() <= radius
                    && victim.hurt(level.damageSources().mobAttack(by), damage)) {
                victim.push(0.0, 0.45, 0.0);
                victim.hurtMarked = true;
            }
        }
        SeraphBlood.spill(level, at, (float) radius * 1.5F, by);
        for (int i = 0; i < 5; i++) {
            double angle = by.getRandom().nextDouble() * Math.PI * 2;
            double out = radius * (0.6 + by.getRandom().nextDouble() * 0.45);
            SeraphBlood.spill(level, at.add(Math.cos(angle) * out, 0.0, Math.sin(angle) * out),
                    0.8F + by.getRandom().nextFloat(), by);
        }
        level.sendParticles(BLOOD, at.x, at.y + 0.3, at.z, 90, radius * 0.37, 0.35, radius * 0.37, 0.0);
        BloodBurst.slam(level, at, radius);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND, by.getSoundSource(), 2.5F, 0.7F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SLIME_BLOCK_BREAK, by.getSoundSource(), 2.5F, 0.5F);
    }

    /** A place this far from the target on another side of them, on the ground with room and a clear line. */
    private Vec3 spot(LivingEntity target, double distance) {
        Vec3 own = this.seraph.position().subtract(target.position());
        double from = Math.atan2(own.z, own.x);
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = from + Math.PI * (0.5 + this.seraph.getRandom().nextDouble());
            Vec3 at = target.position().add(Math.cos(angle) * distance, 1.5, Math.sin(angle) * distance);
            Vec3 there = new Vec3(at.x, this.seraph.hoverHeight(at) - Seraph.HOVER, at.z);
            if (Math.abs(there.y - target.getY()) <= 2.0
                    && this.seraph.level().noCollision(this.seraph,
                            this.seraph.getType().getDimensions().makeBoundingBox(there))
                    && this.seraph.level().clip(new ClipContext(there.add(0.0, 1.8, 0.0),
                            target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                            this.seraph)).getType() == HitResult.Type.MISS) {
                return there;
            }
        }
        return null;
    }

    /** Gone in a burst of blood, and there. */
    private void blink(Vec3 to, LivingEntity target) {
        this.splash();
        this.seraph.teleportTo(to.x, to.y, to.z);
        this.seraph.setDeltaMovement(Vec3.ZERO);
        this.face(target);
        this.splash();
        this.sound(SoundEvents.ENDERMAN_TELEPORT, 1.5F, 0.6F);
    }

    private void splash() {
        ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, this.seraph.getX(), this.seraph.getY() + 1.3,
                this.seraph.getZ(), 35, 0.35, 0.7, 0.35, 0.0);
    }

    private void face(LivingEntity target) {
        float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - this.seraph.getZ(),
                target.getX() - this.seraph.getX())) - 90.0F;
        this.seraph.setYRot(yaw);
        this.seraph.yBodyRot = yaw;
        this.seraph.yHeadRot = yaw;
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.seraph.level().playSound(null, this.seraph.getX(), this.seraph.getY(), this.seraph.getZ(), sound,
                this.seraph.getSoundSource(), volume, pitch);
    }
}
