package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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

import org.joml.Vector3f;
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

    /** How long before he can use the lasers from the air again, the reach and harm of each blast. */
    private static final int AIR_REST = 360;
    private static final double AIR_BLAST = 3.5;
    private static final DustParticleOptions BEAM_RED =
            new DustParticleOptions(new Vector3f(0.9F, 0.05F, 0.1F), 1.7F);
    private static final DustParticleOptions BEAM_GOLD =
            new DustParticleOptions(new Vector3f(0.95F, 0.7F, 0.25F), 1.0F);
    private static final DustParticleOptions BEAM_BLACK =
            new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.03F), 1.8F);

    /** The longest the illusion lasts before he shows himself, and how long before he can use it again. */
    static final int ILLUSION_LENGTH = 50;
    private static final int ILLUSION_REST = 300;
    /** Below this he is too near for a copy to have room to run at them. */
    private static final double ILLUSION_MIN = 5.0;
    private static final DustParticleOptions GLITCH_RED =
            new DustParticleOptions(new Vector3f(1.0F, 0.12F, 0.2F), 1.3F);
    private static final DustParticleOptions GLITCH_GOLD =
            new DustParticleOptions(new Vector3f(0.92F, 0.66F, 0.18F), 1.3F);

    /** The tick of the twisting flip he is at the top of it, upside down, and sends a dragon from there. */
    private static final int RUSH_TICK = 15;
    /** How far off the rush into the launch can start from. */
    private static final double DASH_REACH = 8.0;
    /** How many of his last moves he will not go back to yet. */
    private static final int REMEMBERED = 3;
    /** What he chooses from up close and from further off, each with how much he favours it. */
    private static final int[][] NEAR_MOVES = {{ThuyLei.COMBO, 25}, {ThuyLei.SKY_DASH, 20}, {ThuyLei.HEEL_SLAM, 15},
            {ThuyLei.TORNADO_KICK, 15}, {ThuyLei.HOP_FLIP, 15}, {ThuyLei.AIR_LASER, 18}, {ThuyLei.CARTWHEEL_RIGHT, 10}, {ThuyLei.PALM_FAN, 14}, {ThuyLei.DRAGON_DIVE, 24}, {ThuyLei.DRAGON_SEIZE, 26}, {ThuyLei.DRAGON_BARRAGE, 24}, {ThuyLei.SKY_LASER, 24}};
    private static final int[][] FAR_MOVES = {{ThuyLei.FLYING_KICK, 22}, {ThuyLei.HEEL_SLAM, 20},
            {ThuyLei.SKY_DASH, 20}, {ThuyLei.TORNADO_KICK, 16}, {ThuyLei.SLIDE_KICK, 12},
            {ThuyLei.CARTWHEEL_RIGHT, 10}, {ThuyLei.ILLUSION, 30}, {ThuyLei.AIR_LASER, 28}, {ThuyLei.PALM_FAN, 26}, {ThuyLei.DRAGON_DIVE, 24}, {ThuyLei.DRAGON_SEIZE, 26}, {ThuyLei.DRAGON_BARRAGE, 24}, {ThuyLei.SKY_LASER, 24}};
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
    /** The copy he has sent, which side of them he goes round, and how long before he may send another. */
    private ThuyLeiIllusion illusion;
    private double flankSide = 1.0;
    private boolean flanked;
    private int illusionRest;
    /** The lasers from the air: where he set out from, the three points he is thrown between, and where each hit. */
    private int airRest;
    private final Vec3[] airPoints = new Vec3[3];
    private Vec3 airAim;
    private final List<Blast> blasts = new ArrayList<>();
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
        this.unveil(false);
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
        this.illusionRest = Math.max(0, this.illusionRest - 1);
        this.airRest = Math.max(0, this.airRest - 1);
        this.tickBlasts();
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
        if (which == ThuyLei.ILLUSION) {
            this.illusionRest = ILLUSION_REST;
        }
        if (which == ThuyLei.AIR_LASER) {
            this.airRest = AIR_REST;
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
        if (which == ThuyLei.AIR_LASER) {
            this.airStart(target);
        }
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
        tooFar = tooFar || distance > kickReach(move[0])
                || move[0] == ThuyLei.ILLUSION && (!this.boss.isFast() || this.illusionRest > 0 || distance < ILLUSION_MIN)
                || move[0] == ThuyLei.AIR_LASER && (!this.boss.isFast() || this.airRest > 0);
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
            case ThuyLei.ILLUSION -> {
                this.illusion(target, tick);
                return;
            }
            case ThuyLei.AIR_LASER -> this.airLaser(target, tick, damage);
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

    /**
     * A glitch copy of him sent running at them, while he himself, unseen, goes round one side of them to come in from
     * behind. As the copy reaches them he shows himself again and the real kick comes from where they are not looking.
     */
    private void illusion(LivingEntity target, int tick) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.illusion == null || tick <= 1) {
            if (this.illusion == null) {
                ThuyLeiIllusion copy = ThuyLeiRegistry.THUY_LEI_ILLUSION.get().create(level);
                if (copy != null) {
                    copy.send(this.boss, target);
                    level.addFreshEntity(copy);
                    this.illusion = copy;
                }
                this.flankSide = this.boss.getRandom().nextBoolean() ? 1.0 : -1.0;
                this.flanked = false;
                this.crackle(level);
                this.boss.setInvisible(true);
                this.sound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 1.5F);
            }
        }
        if (target == null || !target.isAlive()) {
            this.unveil(true);
            return;
        }
        this.face(target);
        this.holdFacing();
        // Out wide to one side first, then in behind them, on the far side from the copy
        Vec3 from = this.illusion != null && !this.illusion.isRemoved() ? this.illusion.position() : this.boss.position();
        Vec3 line = target.position().subtract(from).multiply(1.0, 0.0, 1.0);
        line = line.lengthSqr() > 1.0E-4 ? line.normalize() : this.heading;
        Vec3 aside = new Vec3(-line.z * this.flankSide, 0.0, line.x * this.flankSide);
        Vec3 wide = target.position().add(aside.scale(5.0));
        if (!this.flanked && (this.boss.position().subtract(wide).horizontalDistance() < 2.0 || tick >= 16)) {
            this.flanked = true;
        }
        Vec3 goal = this.flanked ? target.position().add(line.scale(2.6)) : wide;
        Vec3 to = goal.subtract(this.boss.position()).multiply(1.0, 0.0, 1.0);
        double speed = Math.min(0.8, to.length() * 0.5);
        Vec3 step = to.lengthSqr() > 1.0E-4 ? to.normalize().scale(speed) : Vec3.ZERO;
        this.boss.setDeltaMovement(step.x, this.boss.getDeltaMovement().y, step.z);
        // Out of hiding once he is behind them and the copy is on them, or the copy is gone
        boolean behind = this.flanked && to.horizontalDistance() < 1.5;
        boolean close = this.illusion != null && !this.illusion.isRemoved() && this.illusion.distanceTo(target) < 3.3;
        boolean gone = this.illusion == null || this.illusion.isRemoved();
        if (behind && close || gone && tick > 4 || tick >= ILLUSION_LENGTH - 2) {
            this.unveil(true);
            // From behind, the real one
            this.struck.clear();
            this.landed = false;
            this.face(target);
            this.boss.startKick(ThuyLei.FLYING_KICK);
        }
    }

    /**
     * The three points he is thrown between: up on a slant to one side of them, across to the other, and back, each
     * a little higher than the ground he left.
     */
    private void airStart(LivingEntity target) {
        Vec3 base = this.boss.position();
        Vec3 ahead = this.heading;
        double way = this.boss.getRandom().nextBoolean() ? 1.0 : -1.0;
        Vec3 side = new Vec3(-ahead.z * way, 0.0, ahead.x * way);
        this.airPoints[0] = base.add(side.scale(9.0)).add(ahead.scale(-2.0)).add(0.0, 12.0, 0.0);
        this.airPoints[1] = base.add(side.scale(-9.0)).add(ahead.scale(-3.0)).add(0.0, 14.0, 0.0);
        this.airPoints[2] = base.add(side.scale(9.0)).add(ahead.scale(-4.0)).add(0.0, 13.0, 0.0);
        this.airAim = null;
    }

    private void airLaser(LivingEntity target, int tick, float damage) {
        if (target != null) {
            this.face(target);
            this.boss.getLookControl().setLookAt(target.getX(), target.getY(), target.getZ(), 90.0F, 90.0F);
        }
        if (tick < ThuyLei.AIR_LEAP) {
            this.drive(0.0);
            return;
        }
        if (tick >= ThuyLei.AIR_FALL) {
            // Down again, letting gravity have him
            this.boss.setNoGravity(false);
            if (this.boss.onGround()) {
                this.drive(0.0);
            }
            return;
        }
        if (this.airPoints[0] == null) {
            this.airStart(target);
        }
        this.boss.setNoGravity(true);
        int[] shots = ThuyLei.AIR_SHOTS;
        int leg = tick <= shots[0] ? 0 : tick <= shots[1] ? 1 : 2;
        Vec3 to = this.airPoints[leg].subtract(this.boss.position());
        // Flung hard at the start of each leg, by the leap or the laser's kick, then settling at the top
        boolean flung = tick == ThuyLei.AIR_LEAP || tick == shots[0] + 1 || tick == shots[1] + 1;
        Vec3 pull = to.scale(flung ? 0.5 : 0.3);
        if (pull.length() > 1.95) {
            pull = pull.normalize().scale(1.95);
        }
        Vec3 motion = flung ? pull : this.boss.getDeltaMovement().scale(0.4).add(pull.scale(0.6));
        this.boss.setDeltaMovement(motion);
        if (tick == ThuyLei.AIR_LEAP) {
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.3F, 0.6F);
            this.dust(this.boss.position(), 16);
        }
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        for (int shot : shots) {
            Vec3 eyes = this.boss.getEyePosition();
            if (tick >= shot - 7 && tick < shot) {
                // Gathering at his eyes
                for (int i = 0; i < 3; i++) {
                    double angle = this.boss.getRandom().nextDouble() * Math.PI * 2.0;
                    double r = 0.9 * (shot - tick) / 7.0 + 0.15;
                    level.sendParticles(BEAM_RED, eyes.x + Math.cos(angle) * r, eyes.y + (this.boss.getRandom()
                            .nextDouble() - 0.5) * r, eyes.z + Math.sin(angle) * r, 1, 0.0, 0.0, 0.0, 0.0);
                }
                if (tick == shot - 7) {
                    this.sound(SoundEvents.BEACON_ACTIVATE, 1.4F, 1.6F);
                }
                // Where it will strike: under their feet, fixed a moment before it fires so it can be stepped out of
                if (target != null && tick < shot - 4) {
                    this.airAim = groundUnder(level, target.position());
                }
                if (this.airAim != null && tick >= shot - 4) {
                    for (int i = 0; i < 16; i++) {
                        double angle = i * Math.PI * 2.0 / 16.0;
                        level.sendParticles(BEAM_RED, this.airAim.x + Math.cos(angle) * AIR_BLAST * 0.7,
                                this.airAim.y + 0.15, this.airAim.z + Math.sin(angle) * AIR_BLAST * 0.7, 1, 0.0, 0.0,
                                0.0, 0.0);
                    }
                }
            }
            if (tick == shot) {
                Vec3 at = this.airAim != null ? this.airAim
                        : groundUnder(level, eyes.add(this.heading.scale(6.0)));
                this.airAim = at;
                this.blast(level, at, damage);
            }
            if (tick >= shot && tick < shot + 4 && this.airAim != null) {
                this.beam(level, eyes, this.airAim);
            }
        }
    }

    /** The first solid ground at or below a point. */
    private static Vec3 groundUnder(ServerLevel level, Vec3 at) {
        net.minecraft.core.BlockPos.MutableBlockPos pos = net.minecraft.core.BlockPos.containing(at).mutable();
        for (int i = 0; i < 24 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
             i++) {
            pos.move(0, -1, 0);
        }
        return new Vec3(at.x, pos.getY(), at.z);
    }

    /** The laser itself, from his eyes to the ground: crimson around a core of gold. */
    private void beam(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        double length = line.length();
        Vec3 step = line.normalize();
        for (double d = 0.6; d < length; d += 0.35) {
            Vec3 at = from.add(step.scale(d));
            level.sendParticles(BEAM_RED, at.x, at.y, at.z, 2, 0.06, 0.06, 0.06, 0.0);
            if (((int) (d / 0.35)) % 2 == 0) {
                level.sendParticles(BEAM_GOLD, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    /**
     * Where the laser strikes. At once: a flash, the ground thrown up in clods, a pillar of crimson fire and a burst
     * that throws everyone near up and out, and the camera of whoever is near shakes. After: a shockwave runs out
     * over the ground and knocks down whoever it passes, a seal of gold burns where it struck, ash comes down out of
     * the pillar and embers smoulder.
     */
    private void blast(ServerLevel level, Vec3 at, float damage) {
        this.blasts.add(new Blast(at, damage));
        this.boss.blastAt(at);
        BlockState ground = level.getBlockState(BlockPos.containing(at).below());
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 0.5, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.6, at.z, 2, 0.5, 0.2, 0.5, 0.0);
        level.sendParticles(BEAM_RED, at.x, at.y + 0.8, at.z, 90, 1.4, 0.8, 1.4, 0.25);
        level.sendParticles(BEAM_GOLD, at.x, at.y + 0.8, at.z, 50, 1.2, 0.6, 1.2, 0.25);
        level.sendParticles(BEAM_BLACK, at.x, at.y + 0.6, at.z, 60, 1.5, 0.6, 1.5, 0.15);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.2, at.z, 24, 1.0, 0.2, 1.0, 0.0);
        if (!ground.isAir()) {
            // Clods of the ground itself, thrown up and out
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.3, at.z, 120,
                    1.2, 0.4, 1.2, 0.6);
        }
        // The pillar: fire driven straight up out of the hit
        for (int i = 0; i < 40; i++) {
            double r = this.boss.getRandom().nextDouble() * 0.6;
            double angle = this.boss.getRandom().nextDouble() * Math.PI * 2.0;
            level.sendParticles(ParticleTypes.FLAME, at.x + Math.cos(angle) * r, at.y + 0.3, at.z + Math.sin(angle) * r,
                    0, 0.0, 1.0, 0.0, 0.5 + this.boss.getRandom().nextDouble() * 0.5);
            level.sendParticles(BEAM_RED, at.x + Math.cos(angle) * r, at.y + i * 0.18, at.z + Math.sin(angle) * r, 1,
                    0.05, 0.05, 0.05, 0.0);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), this.boss.getSoundSource(), 2.4F,
                0.7F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, this.boss.getSoundSource(), 1.6F, 0.7F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_IMPACT, this.boss.getSoundSource(), 1.8F,
                0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDER_DRAGON_GROWL, this.boss.getSoundSource(), 0.7F,
                1.5F);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(at, at).inflate(AIR_BLAST, 2.0, AIR_BLAST),
                other -> other != this.boss && other.isAlive() && other.position().distanceTo(at) <= AIR_BLAST)) {
            Vec3 away = victim.position().subtract(at);
            this.strike(victim, damage * 0.6F, 1.3, 0.7, away.lengthSqr() > 1.0E-4 ? away : this.heading);
            this.blasts.get(this.blasts.size() - 1).struck.add(victim);
        }
    }

    /** One laser's strike as it plays out over the ticks after. */
    private static final class Blast {
        final Vec3 at;
        final float damage;
        final Set<LivingEntity> struck = new HashSet<>();
        int age;

        Blast(Vec3 at, float damage) {
            this.at = at;
            this.damage = damage;
        }
    }

    /** How far the shockwave runs, how fast, and how long the seal and embers last. */
    private static final double WAVE_REACH = 7.0;
    private static final double WAVE_SPEED = 0.7;
    private static final int SEAL_TIME = 30;

    private void tickBlasts() {
        if (this.blasts.isEmpty() || !(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        this.blasts.removeIf(blast -> {
            blast.age++;
            this.afterBlast(level, blast);
            return blast.age > SEAL_TIME;
        });
    }

    private void afterBlast(ServerLevel level, Blast blast) {
        Vec3 at = blast.at;
        int age = blast.age;
        double wave = age * WAVE_SPEED;
        if (wave <= WAVE_REACH) {
            // The shockwave: a ring of crimson with dust kicked up behind it, gold just inside
            int points = (int) (wave * 9.0) + 10;
            for (int i = 0; i < points; i++) {
                double angle = i * Math.PI * 2.0 / points;
                double x = at.x + Math.cos(angle) * wave;
                double z = at.z + Math.sin(angle) * wave;
                level.sendParticles(BEAM_RED, x, at.y + 0.2, z, 1, 0.05, 0.08, 0.05, 0.0);
                if (i % 3 == 0) {
                    level.sendParticles(BEAM_GOLD, at.x + Math.cos(angle) * (wave - 0.6), at.y + 0.15,
                            at.z + Math.sin(angle) * (wave - 0.6), 1, 0.0, 0.0, 0.0, 0.0);
                    level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, at.y + 0.1, z, 0, Math.cos(angle) * 0.1,
                            0.05, Math.sin(angle) * 0.1, 1.0);
                }
            }
            // Whoever it runs under is knocked off their feet, once
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                    new net.minecraft.world.phys.AABB(at, at).inflate(wave + 0.6, 1.5, wave + 0.6),
                    other -> other != this.boss && other.isAlive() && !blast.struck.contains(other)
                            && Math.abs(other.position().distanceTo(at) - wave) < 0.8)) {
                blast.struck.add(victim);
                Vec3 away = victim.position().subtract(at);
                this.strike(victim, blast.damage * 0.25F, 0.6, 0.5, away.lengthSqr() > 1.0E-4 ? away : this.heading);
            }
        }
        if (age % 2 == 0) {
            // The seal burned into the ground: two rings and six spokes, turning, fading out
            double fade = 1.0 - age / (double) SEAL_TIME;
            double turn = age * 0.05;
            int ring = (int) (24 * fade) + 6;
            for (int i = 0; i < ring; i++) {
                double angle = turn + i * Math.PI * 2.0 / ring;
                level.sendParticles(BEAM_GOLD, at.x + Math.cos(angle) * 2.6, at.y + 0.1, at.z + Math.sin(angle) * 2.6,
                        1, 0.0, 0.0, 0.0, 0.0);
                level.sendParticles(BEAM_RED, at.x + Math.cos(-angle) * 1.6, at.y + 0.1, at.z + Math.sin(-angle) * 1.6,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
            for (int spoke = 0; spoke < 6 && fade > 0.3; spoke++) {
                double angle = turn + spoke * Math.PI / 3.0;
                for (double d = 0.4; d < 2.6; d += 0.45) {
                    level.sendParticles(BEAM_GOLD, at.x + Math.cos(angle) * d, at.y + 0.1, at.z + Math.sin(angle) * d,
                            1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        }
        if (age < 14) {
            // Ash falling out of the pillar
            level.sendParticles(BEAM_BLACK, at.x, at.y + 5.0 - age * 0.25, at.z, 4, 0.7, 0.6, 0.7, 0.0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 3.0, at.z, 2, 0.5, 1.2, 0.5, 0.02);
        }
        // Embers smouldering where it struck
        if (age % 3 == 0) {
            double r = this.boss.getRandom().nextDouble() * 2.8;
            double angle = this.boss.getRandom().nextDouble() * Math.PI * 2.0;
            level.sendParticles(ParticleTypes.SMALL_FLAME, at.x + Math.cos(angle) * r, at.y + 0.1,
                    at.z + Math.sin(angle) * r, 2, 0.1, 0.05, 0.1, 0.005);
        }
    }

    /** Seen again, in a crackle of static if it is the moment he comes out of hiding. */
    private void unveil(boolean burst) {
        this.illusion = null;
        if (!this.boss.isInvisible()) {
            return;
        }
        this.boss.setInvisible(false);
        if (burst && this.boss.level() instanceof ServerLevel level) {
            this.crackle(level);
            this.sound(SoundEvents.ENDERMAN_TELEPORT, 1.2F, 0.7F);
        }
    }

    private void crackle(ServerLevel level) {
        level.sendParticles(GLITCH_RED, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 30, 0.4, 0.9,
                0.4, 0.0);
        level.sendParticles(GLITCH_GOLD, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 30, 0.4, 0.9,
                0.4, 0.0);
        level.sendParticles(new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.03F), 1.2F), this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(),
                16, 0.3, 0.8, 0.3, 0.15);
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
