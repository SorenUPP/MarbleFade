package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything he does with his legs: a short slide, a leaping kick, a hop in and flip out, a string of four kicks,
 * cartwheels aside, a kick that spins him level through the air, a flip that brings his heel down hard, and a kick
 * that sends his target into the sky for him to follow and slam down.
 */
class KickGoal extends Goal {
    /** How far off he will start an attack from. */
    private static final double REACH = 11.0;
    /** Inside this he fights foot to foot. */
    private static final double CLOSE = 3.5;
    /** How near a foot has to come to land. */
    private static final double TOUCH = 1.3;
    /** The ticks on which the four kicks of the string land. */
    private static final int[] STRING = {6, 11, 19, 29};
    /**
     * The furthest off each kick is started from: near enough that it lands, given how far it carries him. Inside
     * reach but further than this he walks in closer first.
     */
    private static double kickReach(int move) {
        return switch (move) {
            case ThuyLei.COMBO -> 2.8;
            case ThuyLei.HOP_FLIP -> 3.5;
            case ThuyLei.TORNADO_KICK -> 4.0;
            case ThuyLei.SLIDE_KICK -> 4.5;
            case ThuyLei.FLYING_KICK, ThuyLei.HEEL_SLAM -> 6.0;
            default -> Double.MAX_VALUE;
        };
    }

    /** The tick of the twisting flip he is at the top of it, upside down, and sends a dragon from there. */
    private static final int RUSH_TICK = 15;
    /** How far off the rush into the launch can start from. */
    private static final double DASH_REACH = 8.0;
    /** How many of his last moves he will not go back to yet. */
    private static final int REMEMBERED = 3;
    /** What he chooses from up close and from further off, each with how much he favours it. */
    private static final int[][] NEAR_MOVES = {{ThuyLei.COMBO, 25}, {ThuyLei.SKY_DASH, 20}, {ThuyLei.HEEL_SLAM, 15},
            {ThuyLei.TORNADO_KICK, 15}, {ThuyLei.HOP_FLIP, 15}, {ThuyLei.CARTWHEEL_RIGHT, 10}, {ThuyLei.PALM_FAN, 14}, {ThuyLei.DRAGON_DIVE, 24}, {ThuyLei.DRAGON_SEIZE, 26}, {ThuyLei.DRAGON_BARRAGE, 24}, {ThuyLei.SKY_LASER, 24}};
    private static final int[][] FAR_MOVES = {{ThuyLei.FLYING_KICK, 22}, {ThuyLei.HEEL_SLAM, 20},
            {ThuyLei.SKY_DASH, 20}, {ThuyLei.TORNADO_KICK, 16}, {ThuyLei.SLIDE_KICK, 12},
            {ThuyLei.CARTWHEEL_RIGHT, 10}, {ThuyLei.PALM_FAN, 26}, {ThuyLei.DRAGON_DIVE, 24}, {ThuyLei.DRAGON_SEIZE, 26}, {ThuyLei.DRAGON_BARRAGE, 24}, {ThuyLei.SKY_LASER, 24}};
    /** The ticks his three palm strikes land on, how wide each fan opens either side in degrees, and how far it runs. */
    private static final int[] PALMS = {14, 30, 54};
    /** The tick he leaps on, and the tick the recoil of the strike in the air throws him back into a flip. */
    private static final int PALM_LEAP = 19;
    private static final int PALM_RECOIL = 31;
    private static final double[] PALM_HALF = {10.0, 20.0, 32.0};
    private static final double[] PALM_RANGE = {15.0, 15.0, 15.0};

    /** The least ticks between one dragon and the next. */
    private static final int DRAGON_REST = 400;
    private static final int SEIZE_REST = 300;
    private static final int BARRAGE_REST = 500;
    private static final int LASER_REST = 500;
    private static final double HOVER = 6.0;
    /** How far off a player can be and still have a dragon sent for them. */
    private static final double SEIZE_RANGE = 32.0;

    private final ThuyLei boss;
    private boolean seized;
    /** Whoever he kicked up last to burn. */
    private LivingEntity marked;
    private boolean woken;
    private final SkyCombo sky;
    private final DragonDive dive;
    /** Ticks before he can take the dragon shape again. */
    private int dragonRest;
    private boolean woken40;
    /** Ticks before he sends the seizers again. */
    private int seizeRest;
    private boolean woken30;
    private int barrageRest;
    private boolean woken50;
    private int laserRest;
    /** The height he left the ground from, while hovering. */
    private double hoverFrom;
    /** The newest last. Either cartwheel is kept as the right one. */
    private final Deque<Integer> recent = new ArrayDeque<>();
    private final Set<LivingEntity> struck = new HashSet<>();
    private final GroundWave wave;
    private final PalmFan palms;
    private final PhaseShift shift;
    private boolean shifted;
    /** The height of the ground he struck the first palm from. */
    private double palmGround;
    private Vec3 heading = Vec3.ZERO;
    private double leapSpeed;
    private boolean landed;
    private int rest;

    KickGoal(ThuyLei boss) {
        this.boss = boss;
        this.wave = new GroundWave(boss);
        this.palms = new PalmFan(boss);
        this.shift = new PhaseShift(boss);
        this.sky = new SkyCombo(boss);
        this.dive = new DragonDive(boss);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.boss.getTarget();
        return target != null && target.isAlive();
    }

    /** An attack under way is seen through, even if the target falls to it. */
    @Override
    public boolean canContinueToUse() {
        return this.boss.kick() != ThuyLei.NO_KICK || this.canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.boss.getNavigation().stop();
        this.wave.stop();
        this.palms.stop();
        this.shift.stop();
        this.dive.stop();
        // Never left hanging
        this.boss.setNoGravity(false);
    }

    @Override
    public void tick() {
        this.wave.tick();
        this.palms.tick();
        this.dragonRest = Math.max(0, this.dragonRest - 1);
        this.seizeRest = Math.max(0, this.seizeRest - 1);
        this.barrageRest = Math.max(0, this.barrageRest - 1);
        this.laserRest = Math.max(0, this.laserRest - 1);
        LivingEntity target = this.boss.getTarget();
        if (this.boss.kick() != ThuyLei.NO_KICK) {
            this.boss.getNavigation().stop();
            this.attack(target);
            return;
        }
        if (target == null) {
            return;
        }
        this.boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distance = this.boss.distanceTo(target);
        if (distance > 2.5) {
            this.boss.getNavigation().moveTo(target, 1.0);
        } else {
            this.boss.getNavigation().stop();
        }
        if (this.rest > 0) {
            this.rest--;
        } else if (distance <= REACH && this.boss.onGround() && this.boss.hasLineOfSight(target)
                // He leaves be whoever a dragon of his still has in the air
                && !target.hasEffect(ThuyLeiRegistry.LAUNCHED)) {
            this.begin(target, distance);
        }
    }

    private void begin(LivingEntity target, double distance) {
        // The first chance he has once worn down, the dragon comes at once
        boolean waking = !this.woken && this.worn();
        boolean seizing = !this.woken40 && this.nearlyDone() && distance <= DASH_REACH;
        boolean rising = !this.woken30 && this.failing();
        // Not before the dragon has first shown itself
        boolean burning = this.woken && !this.woken50 && this.halfway() && distance <= DASH_REACH;
        boolean changing = !this.shifted && this.last();
        int which = changing ? ThuyLei.PHASE_SHIFT : rising ? ThuyLei.DRAGON_BARRAGE : seizing ? ThuyLei.DRAGON_SEIZE
                : burning ? ThuyLei.SKY_LASER : waking ? ThuyLei.DRAGON_DIVE : this.choose(distance);
        if (which == ThuyLei.NO_KICK) {
            // Nothing of his lands from here: he keeps closing in
            return;
        }
        if (which == ThuyLei.PHASE_SHIFT) {
            this.shifted = true;
        }
        if (which == ThuyLei.SKY_LASER) {
            this.woken50 = true;
            this.laserRest = LASER_REST;
        }
        if (which == ThuyLei.DRAGON_BARRAGE) {
            this.woken30 = true;
            this.barrageRest = BARRAGE_REST;
        }
        if (which == ThuyLei.DRAGON_SEIZE) {
            this.woken40 = true;
            this.seizeRest = SEIZE_REST;
        }
        if (which == ThuyLei.DRAGON_DIVE) {
            this.woken = true;
            this.dragonRest = DRAGON_REST;
        }
        this.recent.addLast(which);
        if (this.recent.size() > REMEMBERED) {
            this.recent.removeFirst();
        }
        if (which == ThuyLei.CARTWHEEL_RIGHT && this.boss.getRandom().nextBoolean()) {
            which = ThuyLei.CARTWHEEL_LEFT;
        }
        this.struck.clear();
        this.landed = false;
        this.face(target);
        this.boss.startKick(which);
        // The move first ticks one tick on, so where he stands is taken now
        if (which == ThuyLei.PHASE_SHIFT) {
            this.shift.start();
        }
        if (which == ThuyLei.PALM_FAN) {
            this.palmGround = this.boss.getY();
        }
        // Out of a cartwheel he strikes almost at once
        this.rest = which == ThuyLei.CARTWHEEL_RIGHT || which == ThuyLei.CARTWHEEL_LEFT ? 2 : 18;
    }

    /** One of the moves that suit the distance and that he has not just used. */
    private int choose(double distance) {
        int[][] moves = distance < CLOSE ? NEAR_MOVES : FAR_MOVES;
        int total = 0;
        for (int[] move : moves) {
            total += this.weight(move, distance);
        }
        if (total == 0) {
            return ThuyLei.NO_KICK;
        }
        int roll = this.boss.getRandom().nextInt(total);
        for (int[] move : moves) {
            roll -= this.weight(move, distance);
            if (roll < 0) {
                return move[0];
            }
        }
        throw new IllegalStateException("No move to choose");
    }

    private int weight(int[] move, double distance) {
        boolean tooFar = move[0] == ThuyLei.SKY_DASH && distance > DASH_REACH
                || move[0] == ThuyLei.DRAGON_DIVE && (!this.worn() || this.dragonRest > 0)
                || move[0] == ThuyLei.DRAGON_SEIZE
                        && (!this.nearlyDone() || this.seizeRest > 0 || distance > DASH_REACH)
                || move[0] == ThuyLei.PALM_FAN && !this.last()
                || move[0] == ThuyLei.DRAGON_BARRAGE && (!this.failing() || this.barrageRest > 0)
                || move[0] == ThuyLei.SKY_LASER
                        && (!this.halfway() || this.laserRest > 0 || distance > DASH_REACH);
        tooFar = tooFar || distance > kickReach(move[0]);
        return tooFar || this.recent.contains(move[0]) ? 0 : move[1];
    }

    private boolean worn() {
        return this.boss.getHealth() <= this.boss.getMaxHealth() * ThuyLei.DRAGON_HEALTH;
    }

    private boolean halfway() {
        return this.boss.getHealth() <= this.boss.getMaxHealth() * ThuyLei.LASER_HEALTH;
    }

    private boolean nearlyDone() {
        return this.boss.getHealth() <= this.boss.getMaxHealth() * ThuyLei.SEIZE_HEALTH;
    }

    private boolean last() {
        return this.boss.getHealth() <= this.boss.getMaxHealth() * ThuyLei.PALM_HEALTH;
    }

    private boolean failing() {
        return this.boss.getHealth() <= this.boss.getMaxHealth() * ThuyLei.BARRAGE_HEALTH;
    }

    /** Turns all of him toward the target and takes that as the line of the attack. */
    private void face(LivingEntity target) {
        Vec3 to = target.position().subtract(this.boss.position()).multiply(1.0, 0.0, 1.0);
        if (to.lengthSqr() > 1.0E-4) {
            this.heading = to.normalize();
        }
    }

    private void holdFacing() {
        float yaw = (float) Math.toDegrees(Math.atan2(-this.heading.x, this.heading.z));
        this.boss.setYRot(yaw);
        this.boss.yBodyRot = yaw;
        this.boss.yHeadRot = yaw;
    }

    /** Carries him along the line of the attack, leaving his rise and fall to gravity. */
    private void drive(double speed) {
        this.boss.setDeltaMovement(this.heading.x * speed, this.boss.getDeltaMovement().y, this.heading.z * speed);
    }

    private void leap(double speed, double rise) {
        this.boss.setDeltaMovement(this.heading.x * speed, rise, this.heading.z * speed);
    }

    private void attack(LivingEntity target) {
        int tick = (int) this.boss.kickTicks(0.0F);
        float damage = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
        switch (this.boss.kick()) {
            case ThuyLei.SLIDE_KICK -> this.slideKick(target, tick, damage);
            case ThuyLei.FLYING_KICK -> this.flyingKick(target, tick, damage);
            case ThuyLei.HOP_FLIP -> this.hopFlip(target, tick, damage);
            case ThuyLei.COMBO -> this.combo(target, tick, damage);
            case ThuyLei.CARTWHEEL_RIGHT -> this.cartwheel(target, tick, 1.0);
            case ThuyLei.CARTWHEEL_LEFT -> this.cartwheel(target, tick, -1.0);
            case ThuyLei.TORNADO_KICK -> this.tornado(target, tick, damage);
            case ThuyLei.HEEL_SLAM -> this.heelSlam(target, tick, damage);
            case ThuyLei.SKY_DASH -> this.skyDash(target, tick, damage);
            case ThuyLei.SKY_CHASE -> {
                // It turns to them itself, and they may no longer be his target
                if (!this.sky.tick(tick)) {
                    this.drive(0.0);
                }
                return;
            }
            case ThuyLei.DRAGON_SEIZE -> this.dragonSeize(target, tick, damage);
            case ThuyLei.SKY_LASER -> this.laserDash(target, tick, damage);
            case ThuyLei.PALM_FAN -> this.palmFan(target, tick, damage);
            case ThuyLei.PHASE_SHIFT -> {
                if (target != null && tick < PhaseShift.SLAM) {
                    this.face(target);
                }
                this.shift.tick(tick);
            }
            case ThuyLei.LASER_CHARGE -> this.laserCharge(tick);
            case ThuyLei.DRAGON_BARRAGE -> this.barrage(target, tick);
            case ThuyLei.DRAGON_DIVE -> {
                this.drive(0.0);
                if (this.dive.tick(tick, damage)) {
                    this.boss.impact();
                    this.wave.start(this.boss.position(), damage);
                }
                return;
            }
            default -> {
            }
        }
        this.holdFacing();
    }

    private void slideKick(LivingEntity target, int tick, float damage) {
        if (tick < 5) {
            this.aim(target);
        } else if (tick <= 11) {
            if (tick == 5) {
                this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
            }
            this.drive(0.75 - (tick - 5) * 0.08);
            this.dust(this.boss.position(), 6);
            this.touch(target, damage, 0.9, 0.35);
        } else {
            this.drive(0.0);
        }
    }

    private void flyingKick(LivingEntity target, int tick, float damage) {
        if (tick < 5) {
            this.aim(target);
        } else if (tick == 5) {
            double distance = target == null ? 5.0 : this.boss.distanceTo(target);
            this.leapSpeed = Math.clamp(distance / 9.0, 0.45, 1.15);
            this.leap(this.leapSpeed, 0.55);
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.7F);
        } else if (tick < 9 || !this.boss.onGround()) {
            this.drive(this.leapSpeed);
            this.touch(target, damage * 1.35F, 1.5, 0.45);
        } else {
            this.drive(0.0);
        }
    }

    private void hopFlip(LivingEntity target, int tick, float damage) {
        if (tick < 4) {
            this.aim(target);
        } else if (tick <= 10) {
            // One short hop in, stopping as the foot lands
            boolean there = !this.struck.isEmpty();
            if (tick == 4) {
                this.leap(0.6, 0.3);
            } else {
                this.drive(there ? 0.0 : 0.6);
            }
            this.touch(target, damage, 0.4, 0.3);
        } else if (tick == 14) {
            this.leap(-0.34, 0.62);
            this.sound(SoundEvents.PLAYER_ATTACK_WEAK, 1.2F, 0.6F);
        } else if (tick > 14 && !this.boss.onGround()) {
            this.drive(-0.34);
        } else {
            this.drive(0.0);
        }
    }

    /** Low, high, all the way round, then the heel from above: each one steps him forward after the last. */
    private void combo(LivingEntity target, int tick, float damage) {
        if (tick < 3) {
            this.aim(target);
            return;
        }
        // Between kicks he turns after them
        if (target != null && (tick == 8 || tick == 13 || tick == 23)) {
            this.face(target);
        }
        boolean stepping = tick == 4 || tick == 9 || tick == 16 || tick == 26;
        boolean apart = target != null && this.boss.distanceTo(target) > 1.6;
        this.drive(stepping && apart ? 0.4 : 0.0);
        for (int i = 0; i < STRING.length; i++) {
            if (tick == STRING[i]) {
                boolean last = i == STRING.length - 1;
                this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 0.8F + i * 0.15F);
                this.struck.clear();
                this.touch(target, damage * (last ? 0.75F : 0.45F), last ? 1.3 : 0.12, last ? 0.4 : 0.05);
            }
        }
    }

    /** Over sideways and back to his feet, out of the line of whatever was aimed at him. */
    private void cartwheel(LivingEntity target, int tick, double side) {
        if (tick == RUSH_TICK && this.worn() && target != null && target.isAlive()) {
            this.rusher(target);
        }
        Vec3 aside = new Vec3(-this.heading.z * side, 0.0, this.heading.x * side);
        if (tick == 3) {
            // High, so the turn in the air can be slow
            this.boss.setDeltaMovement(aside.x * 0.4, 0.9, aside.z * 0.4);
            this.sound(SoundEvents.PLAYER_ATTACK_WEAK, 1.0F, 0.7F);
        } else if (tick > 3 && tick < 28 && !this.boss.onGround()) {
            this.boss.setDeltaMovement(aside.x * 0.32, this.boss.getDeltaMovement().y, aside.z * 0.32);
        } else {
            this.drive(0.0);
        }
    }

    /**
     * Planted wide with his hands drawn in, then three palm strikes one after the other. Each sends a crimson fan out
     * along the way he faces, wider than the last, and he turns to where they stand before every one.
     */
    private void palmFan(LivingEntity target, int tick, float damage) {
        if (tick < PALMS[0] - 2) {
            this.aim(target);
            if (tick % 3 == 0 && this.boss.level() instanceof ServerLevel level) {
                // The gathering: crimson drawn in to his hands
                level.sendParticles(ParticleTypes.FLAME, this.boss.getX(), this.boss.getY() + 1.1, this.boss.getZ(), 4,
                        0.5, 0.3, 0.5, 0.02);
            }
            if (tick == 2) {
                this.sound(SoundEvents.BLAZE_AMBIENT, 1.2F, 0.6F);
            }
            return;
        }
        if (tick == PALM_LEAP) {
            // Straight up, to strike from the air
            this.leap(0.0, 0.88);
            this.sound(SoundEvents.PLAYER_ATTACK_WEAK, 1.2F, 0.6F);
        } else if (tick == PALM_RECOIL) {
            // The strike throws him backward into a flip
            this.leap(-0.3, this.boss.getDeltaMovement().y + 0.1);
        } else if (tick > PALM_RECOIL && !this.boss.onGround()) {
            this.drive(-0.3);
        } else if (tick < PALM_LEAP || tick > PALM_LEAP && tick < PALM_RECOIL || this.boss.onGround()) {
            this.drive(0.0);
        }
        for (int i = 0; i < PALMS.length; i++) {
            if (tick == PALMS[i] - 1 && target != null) {
                this.face(target);
            }
            if (tick == PALMS[i]) {
                this.sound(SoundEvents.BLAZE_SHOOT, 1.6F, 0.6F + i * 0.12F);
                this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.6F + i * 0.1F);
                this.palms.start(this.heading, Math.toRadians(PALM_HALF[i]), PALM_RANGE[i],
                        damage * (0.4F + 0.1F * i), this.palmGround);
                if (this.boss.level() instanceof ServerLevel level) {
                    Vec3 hands = this.boss.position().add(this.heading.scale(0.9)).add(0.0, 1.1, 0.0);
                    level.sendParticles(ParticleTypes.FLAME, hands.x, hands.y, hands.z, 14, 0.25, 0.2, 0.25, 0.08);
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, hands.x, hands.y, hands.z, 6, 0.25, 0.2, 0.25, 0.04);
                }
            }
        }
    }

    /** Laid level in the air and spinning, legs scything: two passes at everyone near. */
    private void tornado(LivingEntity target, int tick, float damage) {
        if (tick < 5) {
            this.aim(target);
            return;
        }
        if (tick == 5) {
            double distance = target == null ? 3.0 : this.boss.distanceTo(target);
            this.leapSpeed = Math.clamp(distance / 14.0, 0.1, 0.6);
            this.leap(this.leapSpeed, 0.5);
        } else if (tick <= 17) {
            this.drive(this.leapSpeed);
        } else {
            this.drive(0.0);
        }
        if (tick == 9 || tick == 15) {
            this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, tick == 9 ? 0.7F : 0.9F);
            this.around(this.boss.position(), 3.2, damage * 0.75F, tick == 9 ? 0.3 : 1.2);
        }
    }

    /** A stamp, a high leap turning over forwards, and the heel driven into the ground to send a wave out. */
    private void heelSlam(LivingEntity target, int tick, float damage) {
        if (tick < 10) {
            this.aim(target);
        } else if (tick == 10) {
            this.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.6F);
            this.dust(this.boss.position().add(this.heading), 24);
            this.around(this.boss.position(), 2.5, damage * 0.5F, 0.4);
        } else if (tick < 14) {
            this.aim(target);
        } else if (tick == 14) {
            double distance = target == null ? 4.0 : this.boss.distanceTo(target);
            this.leapSpeed = Math.clamp(distance / 17.0, 0.0, 0.65);
            this.leap(this.leapSpeed, 1.0);
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4F, 0.5F);
            if (this.worn()) {
                this.flankers(ThuyLeiDragon.HUNTER);
            }
        } else if (!this.landed) {
            // At the top he drops like a stone, heel first
            if (tick == 27) {
                this.leap(this.leapSpeed, -1.5);
            } else {
                this.drive(this.leapSpeed);
            }
            if (tick > 18 && this.boss.onGround() || tick >= 40) {
                this.impact(damage);
            }
        } else {
            this.drive(0.0);
        }
    }

    /** Upside down at the top of the twisting flip, once he is worn down: a dragon sent straight at them. */
    private void rusher(LivingEntity target) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        ThuyLeiDragon dragon = ThuyLeiRegistry.THUY_LEI_DRAGON.get().create(level);
        if (dragon != null) {
            dragon.rush(this.boss, this.boss.position().add(0.0, 1.0, 0.0), target);
            level.addFreshEntity(dragon);
        }
        this.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.6F, 1.4F);
    }

    /** Once he is worn down, the leap lets loose a dragon to either side that hunts. */
    private void flankers(int kind) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        for (int side = -1; side <= 1; side += 2) {
            ThuyLeiDragon dragon = ThuyLeiRegistry.THUY_LEI_DRAGON.get().create(level);
            if (dragon != null) {
                Vec3 aside = new Vec3(-this.heading.z * side, 0.0, this.heading.x * side);
                dragon.flank(this.boss, this.boss.position().add(aside.scale(1.5)).add(0.0, 1.0, 0.0),
                        this.heading, side * kind);
                level.addFreshEntity(dragon);
            }
        }
        this.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.6F, 1.5F);
    }

    private void impact(float damage) {
        this.landed = true;
        this.drive(0.0);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.8F);
        if (this.boss.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.EXPLOSION, this.boss.getX(), this.boss.getY() + 0.3, this.boss.getZ(),
                    3, 0.8, 0.1, 0.8, 0.0);
        }
        this.boss.impact();
        this.around(this.boss.position(), 2.5, damage * 1.6F, 1.2);
        this.wave.start(this.boss.position(), damage * 1.3F);
    }

    /** In low and fast. Reaching them turns it into the launch; missing just leaves him where he stops. */
    private void skyDash(LivingEntity target, int tick, float damage) {
        if (tick < 3) {
            this.aim(target);
            return;
        }
        if (tick > 11 || target == null) {
            this.drive(0.0);
            return;
        }
        this.face(target);
        this.drive(1.1);
        this.dust(this.boss.position(), 4);
        this.struck.clear();
        this.touch(target, damage * 0.34F, 0.0, 0.0);
        if (this.struck.contains(target)) {
            // Straight up off the end of his foot
            this.drive(0.0);
            this.sky.launch(target, this.heading);
            this.boss.startKick(ThuyLei.SKY_CHASE);
            this.rest = 24;
        }
    }

    /** The same rush and kick upward as the sky move, but what goes up after them is dragons. */
    private void dragonSeize(LivingEntity target, int tick, float damage) {
        if (tick < 3) {
            this.seized = false;
            this.aim(target);
            return;
        }
        if (tick > 11 || target == null || this.seized) {
            this.drive(0.0);
            return;
        }
        this.face(target);
        this.drive(1.1);
        this.dust(this.boss.position(), 4);
        this.struck.clear();
        this.touch(target, damage * 0.34F, 0.0, 0.0);
        if (this.struck.contains(target)) {
            this.drive(0.0);
            this.seized = true;
            this.sky.launch(target, this.heading);
            this.seizers(target);
            this.rest = 30;
        }
    }

    /** The rush of the sky move once more. If it lands, they are left hanging for his eyes. */
    private void laserDash(LivingEntity target, int tick, float damage) {
        if (tick < 3) {
            this.aim(target);
            return;
        }
        if (tick > 11 || target == null) {
            this.drive(0.0);
            return;
        }
        this.face(target);
        this.drive(1.1);
        this.dust(this.boss.position(), 4);
        this.struck.clear();
        this.touch(target, damage * 0.34F, 0.0, 0.0);
        if (this.struck.contains(target)) {
            this.drive(0.0);
            this.sky.launch(target, this.heading);
            this.snares(target);
            this.boss.startKick(ThuyLei.LASER_CHARGE);
            this.rest = 30;
        }
    }

    /** Holds whoever he has just kicked up, and every other player near. */
    private void snares(LivingEntity kicked) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        this.marked = kicked;
        List<LivingEntity> marks = new ArrayList<>();
        marks.add(kicked);
        marks.addAll(level.getEntitiesOfClass(Player.class, this.boss.getBoundingBox().inflate(SEIZE_RANGE),
                player -> player != kicked && player.isAlive() && !player.isCreative() && !player.isSpectator()
                        && !player.isPassenger()));
        for (LivingEntity mark : marks) {
            ThuyLeiSnare snare = ThuyLeiRegistry.THUY_LEI_SNARE.get().create(level);
            if (snare != null) {
                snare.seize(this.boss, mark);
                level.addFreshEntity(snare);
            }
        }
    }

    /** A hop back for room, then planted with his eyes on them. */
    private void laserCharge(int tick) {
        if (this.marked != null) {
            this.face(this.marked);
            if (tick < ThuyLeiSnare.BURST) {
                this.boss.getLookControl().setLookAt(this.marked.getX(), this.marked.getY() + 1.0,
                        this.marked.getZ(), 90.0F, 90.0F);
            }
        }
        if (tick == 3) {
            this.leap(-0.55, 0.45);
            this.sound(SoundEvents.PLAYER_ATTACK_WEAK, 1.2F, 0.6F);
        } else if (tick > 3 && tick < 14 && !this.boss.onGround()) {
            this.drive(-0.5);
        } else {
            this.drive(0.0);
        }
    }

    /** One dragon for whoever he has just kicked up, and one for every other player near. */
    private void seizers(LivingEntity kicked) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        List<LivingEntity> marks = new ArrayList<>();
        marks.add(kicked);
        marks.addAll(level.getEntitiesOfClass(Player.class, this.boss.getBoundingBox().inflate(SEIZE_RANGE),
                player -> player != kicked && player.isAlive() && !player.isCreative() && !player.isSpectator()));
        for (int i = 0; i < marks.size(); i++) {
            ThuyLeiDragon dragon = ThuyLeiRegistry.THUY_LEI_DRAGON.get().create(level);
            if (dragon != null) {
                // Fanned out behind him and upward
                double angle = (i + 0.5) / marks.size() * Math.PI;
                Vec3 side = new Vec3(-this.heading.z, 0.0, this.heading.x);
                Vec3 away = side.scale(Math.cos(angle)).add(this.heading.scale(-0.6 * Math.sin(angle)))
                        .add(0.0, 0.8, 0.0);
                dragon.seize(this.boss, this.boss.position().add(away.scale(1.5)).add(0.0, 1.0, 0.0), marks.get(i),
                        away);
                level.addFreshEntity(dragon);
            }
        }
        this.sound(SoundEvents.ENDER_DRAGON_GROWL, 2.0F, 1.1F);
    }

    /** Up off the ground to hang there, sending a pair of swift dragons out again and again, and down when done. */
    private void barrage(LivingEntity target, int tick) {
        int last = ThuyLei.VOLLEY[ThuyLei.VOLLEY.length - 1];
        if (tick <= 1) {
            this.hoverFrom = this.boss.getY();
        }
        if (target != null) {
            this.face(target);
        }
        if (tick > last + 16) {
            this.boss.setNoGravity(false);
            this.drive(0.0);
            return;
        }
        this.boss.setNoGravity(true);
        double rise = Math.clamp((this.hoverFrom + HOVER - this.boss.getY()) * 0.16, -0.1, 0.55);
        this.boss.setDeltaMovement(0.0, rise, 0.0);
        if (this.boss.level() instanceof ServerLevel level) {
            // A column of red and black turning under him
            for (int i = 0; i < 3; i++) {
                double angle = tick * 0.5 + i * Math.PI * 2.0 / 3.0;
                level.sendParticles(ParticleTypes.LARGE_SMOKE, this.boss.getX() + Math.cos(angle) * 1.4,
                        this.boss.getY() - 0.2, this.boss.getZ() + Math.sin(angle) * 1.4, 1, 0.05, 0.1, 0.05, 0.01);
                level.sendParticles(ParticleTypes.FLAME, this.boss.getX() + Math.cos(-angle) * 0.9,
                        this.boss.getY() - 0.4, this.boss.getZ() + Math.sin(-angle) * 0.9, 1, 0.0, 0.0, 0.0, 0.01);
            }
        }
        if (tick == 2) {
            this.sound(SoundEvents.ENDER_DRAGON_FLAP, 2.0F, 0.5F);
            this.sound(SoundEvents.BEACON_POWER_SELECT, 1.4F, 0.5F);
            this.dust(this.boss.position(), 30);
        }
        for (int i = 0; i < ThuyLei.VOLLEY.length; i++) {
            if (ThuyLei.VOLLEY[i] == tick && target != null) {
                this.bomb(target, i);
            }
        }
    }

    /**
     * Sends one barrage dragon at a spot near a player as they stand now: the single ones ring round them, the pair
     * comes down to either side. With several players about, the dragons are shared out.
     */
    private void bomb(LivingEntity target, int index) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        List<Player> players = level.getEntitiesOfClass(Player.class, this.boss.getBoundingBox().inflate(SEIZE_RANGE),
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator());
        LivingEntity mark = players.isEmpty() ? target : players.get(index % players.size());
        ThuyLeiDragon dragon = ThuyLeiRegistry.THUY_LEI_DRAGON.get().create(level);
        if (dragon == null) {
            return;
        }
        int side = index % 2 == 0 ? 1 : -1;
        boolean paired = index == 4 || index == 5;
        double angle = index * Math.PI / 2.0 + this.boss.getRandom().nextDouble() * 0.8;
        double out = paired ? 2.0 : 0.8 + this.boss.getRandom().nextDouble() * 2.8;
        Vec3 offset = paired ? new Vec3(-this.heading.z * side, 0.0, this.heading.x * side).scale(out)
                : new Vec3(Math.cos(angle) * out, 0.0, Math.sin(angle) * out);
        Vec3 over = mark.position().add(offset);
        HitResult ground = level.clip(new ClipContext(over.add(0.0, 2.0, 0.0), over.add(0.0, -24.0, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mark));
        Vec3 spot = ground.getType() == HitResult.Type.MISS ? over : ground.getLocation();
        dragon.bombard(this.boss, this.boss.position().add(0.0, 1.5, 0.0), spot, this.heading, side);
        level.addFreshEntity(dragon);
        this.sound(SoundEvents.ENDER_DRAGON_FLAP, 1.6F, 1.0F + index % 4 * 0.12F);
    }

    /** While he gathers himself he still follows them round. */
    private void aim(LivingEntity target) {
        if (target != null) {
            this.face(target);
        }
        this.drive(0.0);
    }

    /** Hits the target if the foot has reached them, once until the list is cleared. */
    private void touch(LivingEntity target, float damage, double push, double lift) {
        if (target == null || !target.isAlive() || this.struck.contains(target)
                || !this.boss.getBoundingBox().inflate(TOUCH, 0.4, TOUCH).intersects(target.getBoundingBox())) {
            return;
        }
        this.struck.add(target);
        this.strike(target, damage, push, lift, this.heading);
    }

    /** Everyone within reach of a spot, thrown out from it. */
    private void around(Vec3 centre, double reach, float damage, double push) {
        for (LivingEntity other : this.boss.level().getEntitiesOfClass(LivingEntity.class,
                this.boss.getBoundingBox().inflate(reach, 1.0, reach),
                other -> other != this.boss && other.isAlive() && other.position().distanceTo(centre) <= reach)) {
            this.strike(other, damage, push, 0.25, other.position().subtract(centre));
        }
    }

    private void strike(LivingEntity victim, float damage, double push, double lift, Vec3 away) {
        // His kicks come faster than the moment's grace a blow usually gives
        victim.invulnerableTime = 0;
        if (victim.hurt(this.boss.damageSources().mobAttack(this.boss), damage)) {
            this.sound(SoundEvents.PLAYER_ATTACK_CRIT, 1.3F, 0.8F);
            victim.knockback(push, -away.x, -away.z);
            victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, lift, 0.0));
            victim.hurtMarked = true;
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.boss.playSound(sound, volume, pitch);
    }

    /** Grit thrown up off whatever is under him. */
    private void dust(Vec3 at, int count) {
        BlockState ground = this.boss.level().getBlockState(this.boss.getOnPos());
        if (!ground.isAir() && this.boss.level() instanceof ServerLevel level) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z, count,
                    0.35, 0.05, 0.35, 0.1);
        }
    }
}
