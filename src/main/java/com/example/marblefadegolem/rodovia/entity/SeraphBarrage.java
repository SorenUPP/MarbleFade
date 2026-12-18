package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Anastasia leaps high over the fight with her fist drawn back. Three copies split off her one after another and dive,
 * each driving a hand into the ground, and then she comes down the same way herself and stays down. Where each blow
 * will land is marked when the dive is called, so it can be run from.
 *
 * Every other time it is the halo instead: eight copies fly out from her into a slowly turning ring round all the
 * players in the fight, and are called down one at a time, each at the next player, before she follows.
 *
 * The same dives also follow her everyday slam, one of two ways: two copies spring up from her sides and do it
 * again (see echo), or three close the other sides of a square round the target, run round it, and rush in one at a
 * time (see surround).
 */
final class SeraphBarrage {
    /** How high above the ground she and her copies hang. */
    private static final double SOAR = 9.0;
    /** How far from her a copy swings out before it dives. */
    private static final double PEEL = 3.0;
    /** Ticks to rise, when the first copy comes, from one to the next, and from the last to herself. */
    private static final int RISE = 25;
    private static final int APART = 22;
    private static final int COPIES = 3;
    private static final int OWN = RISE + APART * COPIES + 6;
    /**
     * A dive, counted from when it is called: how long hers and a copy's hang before they go, and when the fist
     * lands. A copy swings out slowly and then goes down like a shot, there a moment before the blow is dealt.
     */
    private static final int LEAVE = 6;
    private static final int COPY_LEAVE = 8;
    private static final int COPY_THERE = 12;
    private static final int LAND = SeraphRageGoal.IMPACT;
    private static final int GONE_AFTER = 10;
    private static final int RECOVER = 24;
    private static final double COPY_RADIUS = 3.0;
    private static final float COPY_DAMAGE = 8.0F;
    private static final double OWN_RADIUS = 4.0;
    private static final float OWN_DAMAGE = 14.0F;
    private static final DustColorTransitionOptions SURGE = new DustColorTransitionOptions(
            new Vector3f(1.0F, 0.15F, 0.15F), new Vector3f(0.2F, 0.0F, 0.02F), 1.5F);
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.55F, 0.02F, 0.04F), 1.6F);

    /**
     * The echo of her slam: how far to her side a copy appears and how much further and higher it leaps, when it is at
     * the top, starts down, is there and strikes, and how long after the first the second springs. They are far
     * enough apart that the first blow's grace does not shield anyone from the second.
     */
    private static final double BESIDE = 1.6;
    private static final double LEAP_OUT = 1.4;
    private static final double LEAP_UP = 5.0;
    private static final int LEAP_TOP = 14;
    private static final int LEAP_DROP = 22;
    private static final int LEAP_THERE = 26;
    private static final int LEAP_LANDS = 28;
    private static final int SECOND_AFTER = 12;

    /**
     * The square: how far from the target its sides are (or nearer, against a wall), how far a waiting copy runs in a
     * tick and the most it moves to keep up with a target on the move, when the first copy rushes, the
     * least between one and the next and how much more that may be, and from setting off to aim, leaving the ground,
     * arriving and striking. The gap keeps one blow's grace from shielding anyone from the next.
     */
    private static final double SIDE = 8.0;
    private static final double SIDE_CLOSE = 4.0;
    private static final double RUN = 0.75;
    private static final double RUN_MOST = 1.2;
    /** How much of the way to a target on the move the circle's middle goes each tick, so it does not jerk about. */
    private static final double FOLLOW = 0.25;
    private static final int FIRST_RUSH = 34;
    private static final int RUSH_APART = 13;
    private static final int RUSH_UNEVEN = 6;
    private static final int RUSH_AIM = 2;
    private static final int RUSH_THERE = 10;
    private static final int RUSH_LANDS = 12;

    /** One dive, hers or a copy's. */
    private static final class Dive {
        private final Seraph who;
        private final Vec3 from;
        /** Where it swings out to before diving: for her own, where she already is. */
        private Vec3 peel;
        private Vec3 to;
        private Vec3 spot;
        private int ticks;
        /** When it starts down, and when it is there. */
        private int leave = LEAVE;
        private int there = LAND;
        /** When it starts down after hanging where it swung out to, if it hangs at all, and when the blow is dealt. */
        private int drop = LEAVE;
        private int lands = LAND;
        /** One of the square, standing until its turn: it has no aim until then. */
        private boolean rushes;
        private boolean aimed = true;
        /** Where on the circle it has run to, and which way round it goes. */
        private double angle;
        private int way;
        /** The middle of its circle, and the point its rush curves through. */
        private Vec3 centre;
        private Vec3 bend;

        private Dive(Seraph who, Vec3 from, Vec3 peel, Vec3 to, Vec3 spot) {
            this.who = who;
            this.from = from;
            this.peel = peel;
            this.to = to;
            this.spot = spot;
        }
    }

    private static final int WAVE_TICKS = 7;

    /** The halo: how many, when they leave her and how fast they reach their places, and when they are called. */
    private static final int HALO = 8;
    private static final int HALO_GATHER = 10;
    private static final int HALO_CALL = RISE + HALO * 2 + HALO_GATHER + 4;
    private static final int HALO_APART = 10;
    private static final int HALO_OWN = HALO_CALL + HALO_APART * (HALO - 1) + SeraphRageGoal.IMPACT + 6;
    private static final double HALO_HEIGHT = 5.0;
    private static final double HALO_NARROW = 7.0;
    private static final double HALO_WIDE = 12.0;
    private static final double HALO_TURN = 0.02;
    /** How far off a player can be and still be taken into the ring. */
    private static final double HALO_REACH = 24.0;
    /** Less than the three get, there being so many more. */
    private static final float HALO_DAMAGE = 6.0F;

    /** A copy holding its place in the ring until it is called. */
    private static final class Waiting {
        private final Seraph who;
        private final Vec3 from;
        private final double angle;
        private int ticks;

        private Waiting(Seraph who, Vec3 from, double angle) {
            this.who = who;
            this.from = from;
            this.angle = angle;
        }
    }

    private final List<Waiting> ring = new ArrayList<>();
    private Vec3 centre = Vec3.ZERO;
    private double wide;
    private boolean halo;
    private boolean haloNext;

    private static final class Wave {
        private final Vec3 at;
        private final double radius;
        private int age;

        private Wave(Vec3 at, double radius) {
            this.at = at;
            this.radius = radius;
        }
    }

    private final List<Wave> waves = new ArrayList<>();
    private final Seraph seraph;
    private final List<Dive> copies = new ArrayList<>();
    private Dive own;
    private double height;
    private int ticks;
    /** Ticks until the second echo springs. */
    private int second;

    SeraphBarrage(Seraph seraph) {
        this.seraph = seraph;
    }

    /** Takes off. False if there is no room overhead for it. */
    boolean start() {
        double clear = 0.0;
        while (clear < SOAR && this.seraph.level().noCollision(this.seraph,
                this.seraph.getBoundingBox().move(0.0, clear + 1.0, 0.0))) {
            clear += 1.0;
        }
        if (clear < 2.0) {
            return false;
        }
        this.halo = this.haloNext;
        this.haloNext = !this.haloNext;
        this.ticks = 0;
        this.own = null;
        this.height = this.seraph.getY() + clear;
        this.seraph.setNoGravity(true);
        this.seraph.setAttack(Seraph.SOARING);
        ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, this.seraph.getX(), this.seraph.getY() + 0.2,
                this.seraph.getZ(), 120, 1.6, 0.1, 1.6, 0.0);
        this.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2.5F, 0.5F);
        this.sound(SoundEvents.GHAST_SCREAM, 3.0F, 0.7F);
        return true;
    }

    /** True once she is back on her feet. */
    boolean tick(LivingEntity target) {
        this.ticks++;
        ServerLevel level = (ServerLevel) this.seraph.level();
        this.seraph.gliding = true;
        this.ripple(level);
        for (Dive dive : this.copies) {
            if (dive.who.isAlive()) {
                this.advance(dive, COPY_RADIUS, this.halo ? HALO_DAMAGE : COPY_DAMAGE);
                if (dive.ticks >= dive.lands + GONE_AFTER) {
                    dive.who.burst();
                }
            }
        }

        if (this.own == null) {
            this.seraph.setDeltaMovement(0.0, (this.height - this.seraph.getY()) * 0.15, 0.0);
            this.face(this.seraph, target.position());
            this.charge(level);
            if (this.halo) {
                this.haloTick(level, target);
            } else {
                int since = this.ticks - RISE;
                if (since >= 0 && since % APART == 0 && since / APART < COPIES) {
                    this.sendCopy(target, since / APART);
                }
            }
            if (this.ticks >= (this.halo ? HALO_OWN : OWN)) {
                Vec3 spot = this.under(target);
                this.own = new Dive(this.seraph, this.seraph.position(), this.seraph.position(),
                        this.standing(this.seraph, spot, this.seraph.position()), spot);
                this.face(this.seraph, spot);
                this.seraph.setAttack(Seraph.PUNCHING);
                this.sound(SoundEvents.GHAST_WARN, 2.0F, 0.6F);
            }
            return false;
        }
        this.seraph.setDeltaMovement(Vec3.ZERO);
        this.advance(this.own, OWN_RADIUS, OWN_DAMAGE);
        if (this.own.ticks == LAND) {
            this.seraph.setNoGravity(false);
            this.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 3.0F, 0.6F);
        }
        return this.own.ticks >= LAND + RECOVER;
    }

    /** Called off, or over: nothing is left in the air. */
    void stop() {
        for (Dive dive : this.copies) {
            if (dive.who.isAlive()) {
                dive.who.burst();
            }
        }
        for (Waiting waiting : this.ring) {
            if (waiting.who.isAlive()) {
                waiting.who.burst();
            }
        }
        this.ring.clear();
        this.copies.clear();
        this.waves.clear();
        this.own = null;
        this.seraph.setNoGravity(false);
        this.seraph.gliding = false;
    }

    /** Her slam has landed: a copy springs from her right now, and one from her left shortly after. */
    void echo(LivingEntity target) {
        this.spring(target, -1);
        this.second = SECOND_AFTER;
    }

    /** Carries the echoes on, whatever she has moved on to. */
    void echoTick(LivingEntity target) {
        ServerLevel level = (ServerLevel) this.seraph.level();
        this.ripple(level);
        if (this.second > 0 && --this.second == 0) {
            this.spring(target, 1);
        }
        for (Dive dive : this.copies) {
            if (!dive.who.isAlive()) {
                continue;
            }
            if (dive.rushes) {
                this.ready(dive, target);
            }
            this.advance(dive, COPY_RADIUS, COPY_DAMAGE);
            if (!dive.rushes && dive.ticks == LEAP_DROP) {
                // Out of the leap and into the punch, fist first
                dive.who.setAttack(Seraph.PUNCHING);
            } else if (!dive.rushes && dive.ticks < LEAP_TOP) {
                level.sendParticles(BLOOD, dive.who.getX(), dive.who.getY() + 0.5, dive.who.getZ(), 8,
                        0.25, 0.4, 0.25, 0.0);
            }
            if (dive.ticks >= dive.lands + GONE_AFTER) {
                dive.who.burst();
            }
        }
        this.copies.removeIf(dive -> !dive.who.isAlive());
    }

    /**
     * Three copies appear on three sides of a square round the target, she herself holding the fourth, and rush in to
     * slam one at a time in no set order.
     */
    void surround(LivingEntity target) {
        Vec3 centre = this.under(target);
        Vec3 own = this.seraph.position().subtract(centre);
        double facing = Math.atan2(own.z, own.x);
        List<Integer> sides = new ArrayList<>(List.of(1, 2, 3));
        int when = FIRST_RUSH - RUSH_APART;
        // All three run the same way round, so they stay spread out
        int way = this.seraph.getRandom().nextBoolean() ? 1 : -1;
        while (!sides.isEmpty()) {
            int side = sides.remove(this.seraph.getRandom().nextInt(sides.size()));
            double angle = facing + side * Math.PI / 2;
            Seraph copy = this.seraph.copy();
            copy.setFallState(Seraph.FALLEN);
            Vec3 at = this.sideOf(copy, centre, angle, SIDE);
            if (at == null) {
                at = this.sideOf(copy, centre, angle, SIDE_CLOSE);
            }
            if (at == null) {
                continue;
            }
            when += RUSH_APART + this.seraph.getRandom().nextInt(RUSH_UNEVEN);
            copy.setPos(at);
            this.face(copy, centre);
            this.seraph.level().addFreshEntity(copy);
            Dive dive = new Dive(copy, at, at, at, centre);
            dive.rushes = true;
            dive.aimed = false;
            dive.angle = angle;
            dive.way = way;
            dive.centre = centre;
            dive.leave = 0;
            dive.drop = when;
            dive.there = when + RUSH_THERE;
            dive.lands = when + RUSH_LANDS;
            this.copies.add(dive);
            ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, at.x, at.y + 1.3, at.z, 45,
                    0.4, 0.8, 0.4, 0.0);
        }
        this.sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2.0F, 0.5F);
    }

    /** On the ground that far out from the centre, or null if there is no standing there. */
    private Vec3 sideOf(Seraph who, Vec3 centre, double angle, double out) {
        Vec3 above = centre.add(Math.cos(angle) * out, 1.5, Math.sin(angle) * out);
        Vec3 at = new Vec3(above.x, this.seraph.hoverHeight(above) - Seraph.HOVER, above.z);
        return Math.abs(at.y - centre.y) <= 2.0
                && this.seraph.level().noCollision(who, who.getType().getDimensions().makeBoundingBox(at)) ? at : null;
    }

    /** A copy of the square runs round the target until its turn, then fixes where it will strike and goes. */
    private void ready(Dive dive, LivingEntity target) {
        int next = dive.ticks + 1;
        if (next > dive.drop) {
            return;
        }
        this.run(dive, target);
        if (next == dive.drop - RUSH_AIM) {
            // It runs on as the fist goes up
            dive.spot = this.under(target);
            dive.aimed = true;
            dive.who.setAttack(Seraph.PUNCHING);
            this.sound(SoundEvents.GHAST_WARN, 1.0F, 1.5F);
        }
        if (next == dive.drop) {
            // Off the circle in a curve that starts the way it was already running
            double out = dive.angle + dive.way * Math.PI / 2;
            dive.peel = dive.who.position();
            dive.bend = dive.peel.add(Math.cos(out) * RUN * RUSH_THERE / 2, 0.0, Math.sin(out) * RUN * RUSH_THERE / 2);
            dive.to = this.standing(dive.who, dive.spot, dive.bend);
        }
    }

    /** A tick's running along the circle, facing the way it goes. It holds still where there is no ground for it. */
    private void run(Dive dive, LivingEntity target) {
        dive.centre = dive.centre.lerp(this.under(target), FOLLOW);
        Vec3 centre = dive.centre;
        double angle = dive.angle + dive.way * RUN / SIDE;
        Vec3 next = this.sideOf(dive.who, centre, angle, SIDE);
        if (next == null) {
            next = this.sideOf(dive.who, centre, angle, SIDE_CLOSE);
        }
        dive.angle = angle;
        if (next == null) {
            this.face(dive.who, centre);
            return;
        }
        Vec3 step = next.subtract(dive.who.position());
        if (step.length() > RUN_MOST) {
            step = step.normalize().scale(RUN_MOST);
        }
        Vec3 to = dive.who.position().add(step);
        this.face(dive.who, to);
        dive.who.setPos(to);
        ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, to.x, to.y + 0.3, to.z, 3, 0.2, 0.2, 0.2, 0.0);
    }

    /** Whether any copy is still to strike or to go. */
    boolean echoing() {
        return this.second > 0 || !this.copies.isEmpty();
    }

    void stopEcho() {
        for (Dive dive : this.copies) {
            if (dive.who.isAlive()) {
                dive.who.burst();
            }
        }
        this.copies.clear();
        this.waves.clear();
        this.second = 0;
    }

    /** A copy leaps up from one side of her, hangs, and comes down on where the target stood as it left. */
    private void spring(LivingEntity target, int hand) {
        Vec3 spot = this.under(target);
        Vec3 ahead = Vec3.directionFromRotation(0.0F, this.seraph.yBodyRot);
        Vec3 side = new Vec3(ahead.z, 0.0, -ahead.x).scale(hand);
        Seraph copy = this.seraph.copy();
        copy.setFallState(Seraph.FALLEN);
        Vec3 from = this.seraph.position().add(side.scale(BESIDE));
        if (!this.seraph.level().noCollision(copy, copy.getType().getDimensions().makeBoundingBox(from))) {
            from = this.seraph.position();
        }
        // As high as there is room for
        Vec3 top = from.add(side.scale(LEAP_OUT)).add(0.0, LEAP_UP, 0.0);
        for (double up = LEAP_UP; up > 0.0
                && !this.seraph.level().noCollision(copy, copy.getType().getDimensions().makeBoundingBox(top));
             up -= 1.0) {
            top = from.add(0.0, up - 1.0, 0.0);
        }
        copy.setPos(from);
        this.face(copy, spot);
        copy.setAttack(Seraph.SOARING);
        this.seraph.level().addFreshEntity(copy);
        Dive dive = new Dive(copy, from, top, this.standing(copy, spot, top), spot);
        dive.leave = LEAP_TOP;
        dive.drop = LEAP_DROP;
        dive.there = LEAP_THERE;
        dive.lands = LEAP_LANDS;
        this.copies.add(dive);
        ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, from.x, from.y + 0.2, from.z, 45,
                0.5, 0.1, 0.5, 0.0);
        this.sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2.0F, 0.6F);
        this.sound(SoundEvents.GHAST_WARN, 1.0F, 1.2F);
    }

    /** One of her splits off: out to a side of her, or above, and from there down at the target. */
    private void sendCopy(LivingEntity target, int index) {
        Vec3 spot = this.under(target);
        Vec3 from = this.seraph.position();
        Seraph copy = this.seraph.copy();
        copy.setFallState(Seraph.FALLEN);
        Vec3 ahead = Vec3.directionFromRotation(0.0F, this.seraph.yBodyRot);
        Vec3 side = new Vec3(ahead.z, 0.0, -ahead.x);
        // Her right, then her left, then over her head
        Vec3 out = index == 2 ? new Vec3(0.0, PEEL, 0.0)
                : side.scale(index == 0 ? -PEEL : PEEL).add(0.0, 0.5, 0.0);
        Vec3 peel = from.add(out);
        if (!this.seraph.level().noCollision(copy,
                copy.getType().getDimensions().makeBoundingBox(peel))) {
            peel = from;
        }
        copy.setPos(from);
        this.face(copy, spot);
        copy.setAttack(Seraph.PUNCHING);
        this.seraph.level().addFreshEntity(copy);
        Dive dive = new Dive(copy, from, peel, this.standing(copy, spot, peel), spot);
        dive.leave = dive.drop = COPY_LEAVE;
        dive.there = COPY_THERE;
        this.copies.add(dive);
        ((ServerLevel) this.seraph.level()).sendParticles(BLOOD, from.x, from.y + 1.3, from.z, 40,
                0.4, 0.8, 0.4, 0.0);
        this.sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2.0F, 0.6F);
    }

    /** Everyone the ring closes round and the copies come down on: whoever she is after first, then other players. */
    private List<LivingEntity> victims(LivingEntity target) {
        List<LivingEntity> found = new ArrayList<>();
        found.add(target);
        for (Player player : this.seraph.level().players()) {
            if (player != target && player.isAlive() && !player.isCreative() && !player.isSpectator()
                    && player.distanceTo(this.seraph) <= HALO_REACH) {
                found.add(player);
            }
        }
        return found;
    }

    private void haloTick(ServerLevel level, LivingEntity target) {
        List<LivingEntity> victims = this.victims(target);
        if (this.ticks == RISE) {
            // The ring is set here and stays, round the middle of them all
            Vec3 middle = Vec3.ZERO;
            for (LivingEntity victim : victims) {
                middle = middle.add(this.under(victim));
            }
            this.centre = middle.scale(1.0 / victims.size());
            double spread = 0.0;
            for (LivingEntity victim : victims) {
                spread = Math.max(spread, victim.position().subtract(this.centre).horizontalDistance());
            }
            this.wide = Math.min(HALO_WIDE, Math.max(HALO_NARROW, spread + 4.0));
        }
        int since = this.ticks - RISE;
        if (since >= 0 && since % 2 == 0 && since / 2 < HALO) {
            Seraph copy = this.seraph.copy();
            copy.setFallState(Seraph.FALLEN);
            copy.setPos(this.seraph.position());
            copy.setAttack(Seraph.SOARING);
            level.addFreshEntity(copy);
            this.ring.add(new Waiting(copy, this.seraph.position(), since / 2 * Math.PI * 2 / HALO));
            this.sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.5F, 0.5F + since * 0.05F);
        }
        for (Waiting waiting : this.ring) {
            if (waiting.who.isAlive() && waiting.ticks >= 0) {
                waiting.ticks++;
                double share = Math.min(1.0, (double) waiting.ticks / HALO_GATHER);
                waiting.who.setPos(waiting.from.lerp(this.place(waiting), share * (2.0 - share)));
                this.face(waiting.who, this.centre);
            }
        }
        // The halo drawn out in blood between them
        if (this.ticks >= RISE + HALO_GATHER) {
            for (int i = 0; i < 48; i++) {
                double angle = i * Math.PI / 24 + this.ticks * HALO_TURN;
                level.sendParticles(SURGE, this.centre.x + Math.cos(angle) * this.wide,
                        this.centre.y + HALO_HEIGHT + 1.5, this.centre.z + Math.sin(angle) * this.wide,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        int called = this.ticks - HALO_CALL;
        if (called >= 0 && called % HALO_APART == 0 && called / HALO_APART < HALO) {
            this.call(called / HALO_APART, victims.get(called / HALO_APART % victims.size()));
        }
    }

    private Vec3 place(Waiting waiting) {
        double angle = waiting.angle + this.ticks * HALO_TURN;
        return this.centre.add(Math.cos(angle) * this.wide, HALO_HEIGHT, Math.sin(angle) * this.wide);
    }

    /** One leaves the ring for a victim. A popped one's turn passes with nothing. */
    private void call(int index, LivingEntity victim) {
        if (index >= this.ring.size() || !this.ring.get(index).who.isAlive()) {
            return;
        }
        Seraph copy = this.ring.get(index).who;
        // It is the dive's to move from here
        this.ring.set(index, new Waiting(copy, copy.position(), 0.0));
        this.ring.get(index).ticks = -1;
        Vec3 spot = this.under(victim);
        Vec3 from = copy.position();
        this.face(copy, spot);
        copy.setAttack(Seraph.PUNCHING);
        Dive dive = new Dive(copy, from, from, this.standing(copy, spot, from), spot);
        dive.leave = dive.drop = COPY_LEAVE;
        dive.there = COPY_THERE;
        this.copies.add(dive);
        this.sound(SoundEvents.GHAST_WARN, 1.0F, 1.4F);
    }

    /**
     * What gathers round her while she hangs there: two strands of blood winding up about her, drops falling in on
     * her from all round, a swelling knot at her fist, and rings thrown out with a heartbeat that quickens.
     */
    private void charge(ServerLevel level) {
        double x = this.seraph.getX(), y = this.seraph.getY(), z = this.seraph.getZ();
        double built = Math.min(1.0, (double) this.ticks / (this.halo ? HALO_OWN : OWN));
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < 6; i++) {
                double climb = ((this.ticks * 0.9 + i * 0.5) % 12.0) / 12.0;
                double angle = this.ticks * 0.35 + i * 0.25 + strand * Math.PI;
                double wide = 1.8 - climb;
                level.sendParticles(SURGE, x + Math.cos(angle) * wide, y - 0.5 + climb * 4.0,
                        z + Math.sin(angle) * wide, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        // Closing in from a shell, again and again
        double reach = 3.5 - (this.ticks % 10) * 0.3;
        for (int i = 0; i < 14; i++) {
            double around = i * 2.39996 + this.ticks / 10;
            double up = 1.0 - (i + 0.5) / 7.0;
            double flat = Math.sqrt(1.0 - up * up);
            level.sendParticles(BLOOD, x + Math.cos(around) * flat * reach, y + 1.6 + up * reach,
                    z + Math.sin(around) * flat * reach, 1, 0.0, 0.0, 0.0, 0.0);
        }
        level.sendParticles(SURGE, x, y + 3.2, z, 3 + (int) (built * 14), 0.1 + built * 0.25, 0.1 + built * 0.25,
                0.1 + built * 0.25, 0.0);
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, x, y + 3.2, z, 1, 0.3, 0.3, 0.3, 0.02);
        // The beat: a ring running outward, quicker as it fills
        int beat = built < 0.5 ? 14 : built < 0.8 ? 10 : 7;
        int since = this.ticks % beat;
        if (since < 5) {
            double wide = 0.8 + since * 0.8;
            for (int i = 0; i < 28; i++) {
                double angle = i * Math.PI / 14;
                level.sendParticles(BLOOD, x + Math.cos(angle) * wide, y + 1.4, z + Math.sin(angle) * wide,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        if (since == 0) {
            this.sound(SoundEvents.WARDEN_HEARTBEAT, 3.0F, 0.8F + (float) built * 0.7F);
        }
        // And blood drawn up off the ground beneath her
        Vec3 ground = this.under(this.seraph);
        for (int i = 0; i < 5; i++) {
            double lift = ((this.ticks + i * 4) % 20) / 20.0;
            double angle = i * Math.PI * 0.4 - this.ticks * 0.1;
            level.sendParticles(BLOOD, ground.x + Math.cos(angle) * 2.0 * (1.0 - lift),
                    ground.y + (y - ground.y) * lift, ground.z + Math.sin(angle) * 2.0 * (1.0 - lift),
                    1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    /** Where to stand so the fist comes down on the spot. On the spot itself if that would be inside something. */
    private Vec3 standing(Seraph who, Vec3 spot, Vec3 from) {
        Vec3 way = spot.subtract(from).multiply(1.0, 0.0, 1.0);
        Vec3 back = way.lengthSqr() < 0.01 ? spot : spot.subtract(way.normalize().scale(SeraphRageGoal.IMPACT_AHEAD));
        return this.seraph.level().noCollision(who, who.getType().getDimensions().makeBoundingBox(back)) ? back : spot;
    }

    private void advance(Dive dive, double radius, float damage) {
        dive.ticks++;
        ServerLevel level = (ServerLevel) this.seraph.level();
        if (dive.ticks < dive.lands && dive.aimed) {
            // The rim of what the blow will reach
            for (int i = 0; i < 10; i++) {
                double angle = (i + dive.ticks * 0.13) * Math.PI / 5;
                level.sendParticles(BLOOD, dive.spot.x + Math.cos(angle) * radius, dive.spot.y + 0.1,
                        dive.spot.z + Math.sin(angle) * radius, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        if (dive.ticks <= dive.leave) {
            double share = (double) dive.ticks / dive.leave;
            // Quick out, slowing as it gets there
            dive.who.setPos(dive.from.lerp(dive.peel, share * (2.0 - share)));
        } else if (dive.ticks > dive.drop && dive.ticks <= dive.there) {
            double share = (double) (dive.ticks - dive.drop) / (dive.there - dive.drop);
            if (dive.rushes) {
                Vec3 next = dive.peel.lerp(dive.bend, share).lerp(dive.bend.lerp(dive.to, share), share);
                this.face(dive.who, share < 1.0 ? next : dive.spot);
                dive.who.setPos(next);
            } else {
                dive.who.setPos(dive.peel.lerp(dive.to, share * share));
            }
            level.sendParticles(BLOOD, dive.who.getX(), dive.who.getY() + 1.3, dive.who.getZ(), 10,
                    0.3, 0.6, 0.3, 0.0);
        }
        if (dive.ticks == dive.lands) {
            SeraphRageGoal.slam(this.seraph, dive.spot, radius, damage);
            this.blast(level, dive.spot, radius);
            this.waves.add(new Wave(dive.spot, radius));
        }
    }

    /** A diving blow lands harder than a slam: a geyser goes up with it. All sight and sound: nothing is broken. */
    private void blast(ServerLevel level, Vec3 at, double radius) {
        double x = at.x, y = at.y, z = at.z;
        BloodBurst.ring(level, at.add(0.0, 0.04, 0.0), radius * 2.0);
        for (int i = 1; i <= 3; i++) {
            BloodBurst.splash(level, at.add(0.0, i * 1.3, 0.0), radius * (1.2 - i * 0.2));
        }
        BloodBurst.spray(level, at.add(0.0, 0.5, 0.0), 45, 0.2, 1.4);
        // A column of blood thrown up
        level.sendParticles(SURGE, x, y + 2.0, z, 90, 0.35, 1.5, 0.35, 0.0);
        // Chunks of whatever she hit
        BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.1, z));
        if (ground.getRenderShape() != RenderShape.INVISIBLE) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.2, z, 120,
                    radius * 0.35, 0.2, radius * 0.35, 0.4);
        }
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), this.seraph.getSoundSource(),
                3.0F, 0.8F);
    }

    /** The shock running out over the ground after each blow. */
    private void ripple(ServerLevel level) {
        for (Wave wave : this.waves) {
            wave.age++;
            double wide = wave.age * wave.radius / 4.0;
            for (int i = 0; i < 48; i++) {
                double angle = i * Math.PI / 24;
                double x = wave.at.x + Math.cos(angle) * wide, z = wave.at.z + Math.sin(angle) * wide;
                level.sendParticles(SURGE, x, wave.at.y + 0.2, z, 1, 0.0, 0.15, 0.0, 0.0);
                if (i % 3 == 0) {
                    level.sendParticles(ParticleTypes.POOF, x, wave.at.y + 0.2, z, 1, 0.1, 0.1, 0.1, 0.02);
                }
            }
        }
        this.waves.removeIf(wave -> wave.age >= WAVE_TICKS);
    }

    /** The ground beneath the target, or where they are if there is none in reach. */
    private Vec3 under(LivingEntity target) {
        Vec3 above = target.position().add(0.0, 0.5, 0.0);
        double hover = this.seraph.hoverHeight(above);
        return new Vec3(target.getX(), hover == above.y ? target.getY() : hover - Seraph.HOVER, target.getZ());
    }

    private void face(Seraph who, Vec3 at) {
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - who.getZ(), at.x - who.getX())) - 90.0F;
        who.setYRot(yaw);
        who.yBodyRot = yaw;
        who.yHeadRot = yaw;
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.seraph.level().playSound(null, this.seraph.getX(), this.seraph.getY(), this.seraph.getZ(), sound,
                this.seraph.getSoundSource(), volume, pitch);
    }
}
