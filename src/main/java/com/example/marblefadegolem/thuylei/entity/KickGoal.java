package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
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
    /** How far off the rush into the launch can start from. */
    private static final double DASH_REACH = 8.0;
    /** How hard the launch throws them up, and the tick he meets them again. */
    private static final double LAUNCH = 1.15;
    private static final int SLAM_TICK = 17;
    /** How long they stay heavy after the slam, in ticks. */
    private static final int HEAVY = 30;

    /** How many of his last moves he will not go back to yet. */
    private static final int REMEMBERED = 3;
    /** What he chooses from up close and from further off, each with how much he favours it. */
    private static final int[][] NEAR_MOVES = {{ThuyLei.COMBO, 25}, {ThuyLei.SKY_DASH, 20}, {ThuyLei.HEEL_SLAM, 15},
            {ThuyLei.TORNADO_KICK, 15}, {ThuyLei.HOP_FLIP, 15}, {ThuyLei.CARTWHEEL_RIGHT, 10}};
    private static final int[][] FAR_MOVES = {{ThuyLei.FLYING_KICK, 22}, {ThuyLei.HEEL_SLAM, 20},
            {ThuyLei.SKY_DASH, 20}, {ThuyLei.TORNADO_KICK, 16}, {ThuyLei.SLIDE_KICK, 12},
            {ThuyLei.CARTWHEEL_RIGHT, 10}};

    private final ThuyLei boss;
    /** The newest last. Either cartwheel is kept as the right one. */
    private final Deque<Integer> recent = new ArrayDeque<>();
    private final Set<LivingEntity> struck = new HashSet<>();
    private final GroundWave wave;
    private Vec3 heading = Vec3.ZERO;
    private double leapSpeed;
    private boolean landed;
    private int rest;

    KickGoal(ThuyLei boss) {
        this.boss = boss;
        this.wave = new GroundWave(boss);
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
    }

    @Override
    public void tick() {
        this.wave.tick();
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
        } else if (distance <= REACH && this.boss.onGround() && this.boss.hasLineOfSight(target)) {
            this.begin(target, distance);
        }
    }

    private void begin(LivingEntity target, double distance) {
        int which = this.choose(distance);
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
        boolean tooFar = move[0] == ThuyLei.SKY_DASH && distance > DASH_REACH;
        return tooFar || this.recent.contains(move[0]) ? 0 : move[1];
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
            case ThuyLei.CARTWHEEL_RIGHT -> this.cartwheel(tick, 1.0);
            case ThuyLei.CARTWHEEL_LEFT -> this.cartwheel(tick, -1.0);
            case ThuyLei.TORNADO_KICK -> this.tornado(target, tick, damage);
            case ThuyLei.HEEL_SLAM -> this.heelSlam(target, tick, damage);
            case ThuyLei.SKY_DASH -> this.skyDash(target, tick, damage);
            case ThuyLei.SKY_CHASE -> this.skyChase(target, tick, damage);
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
    private void cartwheel(int tick, double side) {
        Vec3 aside = new Vec3(-this.heading.z * side, 0.0, this.heading.x * side);
        if (tick == 2) {
            this.boss.setDeltaMovement(aside.x * 0.55, 0.42, aside.z * 0.55);
            this.sound(SoundEvents.PLAYER_ATTACK_WEAK, 1.0F, 0.8F);
        } else if (tick > 2 && tick < 13) {
            this.boss.setDeltaMovement(aside.x * 0.45, this.boss.getDeltaMovement().y, aside.z * 0.45);
        } else {
            this.drive(0.0);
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
        this.touch(target, damage * 0.6F, 0.0, 0.0);
        if (this.struck.contains(target)) {
            // Straight up off the end of his foot
            target.setDeltaMovement(0.0, LAUNCH, 0.0);
            target.hurtMarked = true;
            this.drive(0.0);
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4F, 1.2F);
            this.boss.startKick(ThuyLei.SKY_CHASE);
            this.rest = 24;
        }
    }

    /** Up after them, and the heel brought down on them in mid air. */
    private void skyChase(LivingEntity target, int tick, float damage) {
        if (target == null || !target.isAlive()) {
            this.drive(0.0);
            return;
        }
        if (tick < 6) {
            this.aim(target);
        } else if (tick < SLAM_TICK) {
            if (tick == 6) {
                this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                this.dust(this.boss.position(), 20);
            }
            // Makes for a spot just above them and a step short
            this.face(target);
            Vec3 to = target.position().add(0.0, 0.8, 0.0).subtract(this.heading).subtract(this.boss.position());
            Vec3 step = to.scale(0.35);
            this.boss.setDeltaMovement(step.length() > 1.3 ? step.normalize().scale(1.3) : step);
        } else if (tick == SLAM_TICK) {
            this.boss.setDeltaMovement(0.0, 0.25, 0.0);
            if (this.boss.distanceTo(target) <= 4.0) {
                this.slamDown(target, damage * 1.3F);
            }
        } else {
            this.drive(0.0);
        }
    }

    private void slamDown(LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        if (!target.hurt(this.boss.damageSources().mobAttack(this.boss), damage)) {
            return;
        }
        // Heavy first, so the whole of the drop is under it
        target.addEffect(new MobEffectInstance(ThuyLeiRegistry.CRUSHED, HEAVY), this.boss);
        target.setDeltaMovement(0.0, -2.0, 0.0);
        target.hurtMarked = true;
        this.sound(SoundEvents.PLAYER_ATTACK_CRIT, 1.6F, 0.5F);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 1.3F);
        if (this.boss.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 1.0, target.getZ(), 1, 0.0,
                    0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 30, 0.3, 0.3,
                    0.3, 0.6);
        }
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
