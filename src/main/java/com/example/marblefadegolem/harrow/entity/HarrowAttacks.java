package com.example.marblefadegolem.harrow.entity;

import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * Harrow's moves: their timing on both sides, and on the server what they hit. Everything is damage, sound and
 * particles, so nothing in the world is ever changed.
 */
public final class HarrowAttacks {
    /** A punch with the right hand, then a sweep with the left. */
    public static final int COMBO_PUNCH = 9;
    public static final int COMBO_SWEEP = 20;
    /** The crystal is in the right hand from the grab until it shatters on the ground. */
    public static final int CRYSTAL_GRAB = 10;
    public static final int CRYSTAL_IMPACT = 28;
    /** The scream turns him, he tears the shard off his back, then drives it into the ground as a sword. */
    public static final int SCREAM_CORRUPT = 22;
    public static final int SCREAM_DRAW = 44;
    public static final int SCREAM_IMPACT = 70;
    /** An overhead chop, then a backhand with the sword. */
    public static final int CLEAVE_CHOP = 11;
    public static final int CLEAVE_BACKHAND = 23;
    /** One huge swing round with the sword. */
    public static final int SWIPE_HIT = 14;
    public static final int PLUNGE_IMPACT = 22;
    /** He winds up, then slides forward turning a full circle with the sword held out. */
    public static final int SPIN_START = 10;
    public static final int SPIN_END = 24;

    private static final double HAND_REACH = 3.8;
    private static final double SWORD_REACH = 5.5;
    private static final int PLUNGE_COOLDOWN = 140;
    private static final int SPIN_COOLDOWN = 120;
    /** Blocks a tick while sliding. */
    private static final double SPIN_SPEED = 0.45;
    private static final int COMBO_COOLDOWN = 16;
    private static final int CRYSTAL_COOLDOWN = 160;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.6F, 0.02F, 0.08F), 1.6F);

    public enum Move {
        NONE(0), COMBO(32), CRYSTAL(46, CRYSTAL_IMPACT, 4.0F, 2.5), SCREAM(92, SCREAM_IMPACT, 7.0F, 0.0),
        CLEAVE(34), SWIPE(30), PLUNGE(42, PLUNGE_IMPACT, 5.0F, 3.2), SPIN(36);

        public final int length;
        /** The tick a slam lands, or -1 for moves without one. */
        public final int impact;
        public final float radius;
        /** How far in front of him the slam lands. */
        private final double ahead;

        Move(int length) {
            this(length, -1, 0.0F, 0.0);
        }

        Move(int length, int impact, float radius, double ahead) {
            this.length = length;
            this.impact = impact;
            this.radius = radius;
            this.ahead = ahead;
        }
    }

    private final ChainedGolem golem;
    private int comboCooldown;
    private int crystalCooldown;
    private int spinCooldown;
    /** Which way the spin under way is sliding, and whom it has already cut. */
    private float spinYaw;
    private final Set<LivingEntity> spinCut = new HashSet<>();

    HarrowAttacks(ChainedGolem golem) {
        this.golem = golem;
    }

    /** Where a slam lands, measured from his feet. */
    public static Vec3 slamOffset(Move move, float bodyYaw) {
        return Vec3.directionFromRotation(0.0F, bodyYaw).scale(move.ahead);
    }

    /** Picks a move for a target this far away, if one is ready. */
    void attack(double distance) {
        if (this.golem.getMove() != Move.NONE) {
            return;
        }
        if (this.golem.isCorrupted()) {
            this.swordAttack(distance);
            return;
        }
        double close = HAND_REACH - 0.6;
        boolean crystalReady = this.crystalCooldown == 0 && distance <= 6.0;
        if (crystalReady && (distance > close || this.golem.getRandom().nextInt(3) == 0)) {
            this.crystalCooldown = CRYSTAL_COOLDOWN;
            this.golem.startMove(Move.CRYSTAL);
        } else if (this.comboCooldown == 0 && distance <= close) {
            this.comboCooldown = COMBO_COOLDOWN;
            this.golem.startMove(Move.COMBO);
        }
    }

    /** With the sword drawn: mostly chops and swipes, now and then the blade into the ground. */
    private void swordAttack(double distance) {
        double close = SWORD_REACH - 0.8;
        // The spin closes a gap, and now and then clears a crowd at his feet
        if (this.spinCooldown == 0 && distance <= 9.0
                && (distance > close || this.golem.getRandom().nextInt(3) == 0)) {
            this.spinCooldown = SPIN_COOLDOWN;
            this.golem.startMove(Move.SPIN);
        } else if (this.crystalCooldown == 0 && distance <= 6.5
                && (distance > close || this.golem.getRandom().nextInt(4) == 0)) {
            this.crystalCooldown = PLUNGE_COOLDOWN;
            this.golem.startMove(Move.PLUNGE);
        } else if (this.comboCooldown == 0 && distance <= close) {
            this.comboCooldown = COMBO_COOLDOWN;
            this.golem.startMove(this.golem.getRandom().nextBoolean() ? Move.CLEAVE : Move.SWIPE);
        }
    }

    /** Server, once a tick while he lives. */
    void tick(ServerLevel level) {
        Move move = this.golem.getMove();
        // Cooldowns only run between moves
        if (move == Move.NONE) {
            this.comboCooldown = Math.max(0, this.comboCooldown - 1);
            this.crystalCooldown = Math.max(0, this.crystalCooldown - 1);
            this.spinCooldown = Math.max(0, this.spinCooldown - 1);
        }
        if (move != Move.SCREAM && !this.golem.isCorrupted()
                && this.golem.getHealth() <= this.golem.getMaxHealth() / 2) {
            this.golem.startMove(Move.SCREAM);
            return;
        }
        if (move == Move.NONE) {
            return;
        }

        int tick = this.golem.getMoveTick();
        this.golem.getNavigation().stop();
        this.faceTarget(move, tick);
        switch (move) {
            case COMBO -> this.combo(level, tick);
            case CRYSTAL -> this.crystal(level, tick);
            case SCREAM -> this.scream(level, tick);
            case CLEAVE -> this.cleave(level, tick);
            case SWIPE -> this.swipe(level, tick);
            case PLUNGE -> this.plunge(level, tick);
            case SPIN -> this.spin(level, tick);
            default -> {
            }
        }
        if (tick >= move.length) {
            this.golem.startMove(Move.NONE);
        }
    }

    /** Turns toward the target while winding up, and commits just before the blow. */
    private void faceTarget(Move move, int tick) {
        LivingEntity target = this.golem.getTarget();
        boolean windingUp = switch (move) {
            case COMBO -> tick < COMBO_PUNCH - 2 || tick > COMBO_PUNCH + 2 && tick < COMBO_SWEEP - 4;
            case CLEAVE -> tick < CLEAVE_CHOP - 3 || tick > CLEAVE_CHOP + 3 && tick < CLEAVE_BACKHAND - 4;
            case SWIPE -> tick < SWIPE_HIT - 4;
            case SPIN -> tick < SPIN_START - 2;
            case CRYSTAL, PLUNGE -> tick < move.impact - 6;
            default -> false;
        };
        if (target == null || !windingUp) {
            return;
        }
        double x = target.getX() - this.golem.getX();
        double z = target.getZ() - this.golem.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(z, x)) - 90.0F;
        float turned = Mth.approachDegrees(this.golem.yBodyRot, yaw, 15.0F);
        this.golem.setYRot(turned);
        this.golem.yBodyRot = turned;
        this.golem.yHeadRot = turned;
    }

    private void combo(ServerLevel level, int tick) {
        if (tick == COMBO_PUNCH - 3 || tick == COMBO_SWEEP - 4) {
            this.sound(level, this.golem.position(), SoundEvents.CHAIN_PLACE, 1.5F, 0.5F);
        }
        if (tick == COMBO_PUNCH) {
            this.sound(level, this.golem.position(), SoundEvents.IRON_GOLEM_ATTACK, 1.2F, 0.7F);
            this.strike(level, HAND_REACH, 0.35, 6.0F, 0);
        } else if (tick == COMBO_SWEEP) {
            this.sound(level, this.golem.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.5F);
            this.sweepTrail(level, 2.6);
            this.strike(level, HAND_REACH, -0.3, 4.8F, 1);
        }
    }

    /**
     * Hits whatever is within reach and at least this far round to the front. swing is which way it throws them:
     * 1 toward his right, -1 toward his left, 0 straight back.
     */
    private void strike(ServerLevel level, double reach, double arc, float damage, int swing) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.golem.yBodyRot);
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        for (LivingEntity victim : this.victims(level, this.golem.position(), reach)) {
            Vec3 away = victim.position().subtract(this.golem.position()).multiply(1.0, 0.0, 1.0).normalize();
            if (away.dot(forward) < arc) {
                continue;
            }
            if (victim.hurt(this.golem.damageSources().mobAttack(this.golem), damage)) {
                Vec3 push = swing == 0 ? away.scale(0.7) : right.scale(0.9 * swing).add(away.scale(0.3));
                this.push(victim, push, swing == 0 ? 0.2 : 0.3);
                level.sendParticles(this.chips(), victim.getX(), victim.getY(0.6), victim.getZ(), 15,
                        0.3, 0.4, 0.3, 0.2);
                this.sound(level, victim.position(), SoundEvents.GLASS_BREAK, 0.8F, 1.3F);
            }
        }
    }

    private void cleave(ServerLevel level, int tick) {
        if (tick == CLEAVE_CHOP - 5 || tick == CLEAVE_BACKHAND - 5) {
            this.sound(level, this.golem.position(), SoundEvents.CHAIN_PLACE, 1.5F, 0.5F);
        }
        if (tick == CLEAVE_CHOP) {
            this.sound(level, this.golem.position(), SoundEvents.TRIDENT_HIT_GROUND, 1.5F, 0.5F);
            Vec3 tip = this.golem.position()
                    .add(Vec3.directionFromRotation(0.0F, this.golem.yBodyRot).scale(4.5));
            level.sendParticles(this.chips(), tip.x, tip.y + 0.2, tip.z, 40, 0.5, 0.2, 0.5, 0.3);
            this.strike(level, SWORD_REACH, 0.6, 10.0F, 0);
        } else if (tick == CLEAVE_BACKHAND) {
            this.sound(level, this.golem.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.5F);
            this.sweepTrail(level, 5.0);
            this.strike(level, SWORD_REACH, -0.2, 8.0F, 1);
        }
    }

    private void swipe(ServerLevel level, int tick) {
        if (tick == 4) {
            this.sound(level, this.golem.position(), SoundEvents.CHAIN_PLACE, 1.5F, 0.5F);
        } else if (tick == SWIPE_HIT) {
            this.sound(level, this.golem.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.4F);
            this.sound(level, this.golem.position(), SoundEvents.TRIDENT_THROW.value(), 1.5F, 0.5F);
            this.sweepTrail(level, 5.0);
            this.sweepTrail(level, 3.5);
            // All the way round but for a wedge behind him
            this.strike(level, SWORD_REACH, -0.6, 9.0F, -1);
        }
    }

    /** Slides along the line he set off on, cutting everything the circling blade passes, once each. */
    private void spin(ServerLevel level, int tick) {
        if (tick == 3) {
            this.sound(level, this.golem.position(), SoundEvents.CHAIN_PLACE, 1.5F, 0.5F);
        }
        if (tick < SPIN_START || tick > SPIN_END) {
            return;
        }
        if (tick == SPIN_START) {
            this.spinYaw = this.golem.yBodyRot;
            this.spinCut.clear();
            this.sound(level, this.golem.position(), SoundEvents.TRIDENT_RIPTIDE_2.value(), 1.5F, 0.5F);
            this.sound(level, this.golem.position(), SoundEvents.WITHER_SHOOT, 1.0F, 0.6F);
        }
        this.golem.setYRot(this.spinYaw);
        this.golem.yBodyRot = this.spinYaw;
        Vec3 slide = Vec3.directionFromRotation(0.0F, this.spinYaw).scale(SPIN_SPEED);
        this.golem.setDeltaMovement(slide.x, this.golem.getDeltaMovement().y, slide.z);

        Vec3 feet = this.golem.position();
        if (tick % 4 == 0) {
            this.sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.4F);
        }
        this.sweepTrail(level, 4.5);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, feet.x, feet.y + 0.2, feet.z, 8, 0.6, 0.1, 0.6, 0.02);
        level.sendParticles(this.chips(), feet.x, feet.y + 0.1, feet.z, 10, 0.5, 0.1, 0.5, 0.2);
        for (LivingEntity victim : this.victims(level, feet, SWORD_REACH)) {
            if (!this.spinCut.contains(victim)
                    && victim.hurt(this.golem.damageSources().mobAttack(this.golem), 9.0F)) {
                this.spinCut.add(victim);
                Vec3 away = victim.position().subtract(feet).multiply(1.0, 0.0, 1.0).normalize();
                this.push(victim, away.scale(1.1), 0.35);
                this.sound(level, victim.position(), SoundEvents.GLASS_BREAK, 0.8F, 1.3F);
            }
        }
    }

    private void plunge(ServerLevel level, int tick) {
        Vec3 centre = this.golem.position().add(slamOffset(Move.PLUNGE, this.golem.yBodyRot));
        if (tick == 6) {
            this.sound(level, this.golem.position(), SoundEvents.GHAST_WARN, 1.0F, 0.5F);
        } else if (tick == PLUNGE_IMPACT) {
            this.slam(level, centre, Move.PLUNGE.radius, 11.0F, 80, 0);
            this.sound(level, centre, SoundEvents.TRIDENT_HIT_GROUND, 2.0F, 0.4F);
            this.sound(level, centre, SoundEvents.WITHER_BREAK_BLOCK, 1.0F, 0.8F);
        }
        this.shockwave(level, centre, Move.PLUNGE, tick, 5);
    }

    /** The rings spreading out over the ticks after a slam lands. */
    private void shockwave(ServerLevel level, Vec3 centre, Move move, int tick, int steps) {
        int since = tick - move.impact;
        if (since >= 0 && since < steps) {
            this.ring(level, centre, move.radius * (since + 1.0) / steps);
        }
    }

    private void sweepTrail(ServerLevel level, double radius) {
        int half = this.golem.getMove() == Move.SPIN ? 10 : 5;
        for (int i = -half; i < half + (half == 5 ? 1 : 0); i++) {
            Vec3 point = this.golem.position()
                    .add(Vec3.directionFromRotation(0.0F, this.golem.yBodyRot + i * 18.0F).scale(radius));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, point.x, point.y + 1.2, point.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(this.dust(), point.x, point.y + 1.0, point.z, 4, 0.3, 0.3, 0.3, 0.02);
        }
    }

    private void crystal(ServerLevel level, int tick) {
        Vec3 centre = this.golem.position().add(slamOffset(Move.CRYSTAL, this.golem.yBodyRot));
        if (tick == CRYSTAL_GRAB) {
            this.sound(level, this.golem.position(), SoundEvents.AMETHYST_CLUSTER_BREAK, 2.0F, 0.6F);
            this.sound(level, this.golem.position(), SoundEvents.CHAIN_BREAK, 1.5F, 0.6F);
        } else if (tick == CRYSTAL_IMPACT) {
            this.slam(level, centre, Move.CRYSTAL.radius, 8.0F, 0, 0);
            this.sound(level, centre, SoundEvents.GLASS_BREAK, 2.0F, 0.5F);
            this.sound(level, centre, SoundEvents.AMETHYST_BLOCK_BREAK, 2.0F, 0.5F);
        }
        this.shockwave(level, centre, Move.CRYSTAL, tick, 5);
    }

    private void scream(ServerLevel level, int tick) {
        Vec3 feet = this.golem.position();
        if (tick == 1) {
            this.sound(level, feet, SoundEvents.GHAST_SCREAM, 3.0F, 0.5F);
            this.sound(level, feet, SoundEvents.WARDEN_ROAR, 2.0F, 0.8F);
            this.sound(level, feet, SoundEvents.CHAIN_BREAK, 2.0F, 0.5F);
        }
        if (tick < SCREAM_IMPACT && tick % 3 == 0) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, feet.x, feet.y + 1.5, feet.z, 10, 0.8, 1.2, 0.8, 0.02);
            level.sendParticles(BLOOD, feet.x, feet.y + 1.5, feet.z, 20, 1.2, 1.4, 1.2, 0.0);
        }
        if (tick == SCREAM_CORRUPT) {
            this.turn(level, feet);
        } else if (tick == SCREAM_DRAW) {
            this.sound(level, feet, SoundEvents.AMETHYST_CLUSTER_BREAK, 2.0F, 0.5F);
            this.sound(level, feet, SoundEvents.CHAIN_BREAK, 2.0F, 0.6F);
            this.sound(level, feet, SoundEvents.GLASS_BREAK, 1.5F, 0.6F);
            level.sendParticles(this.chips(), feet.x, feet.y + 2.6, feet.z, 50, 0.5, 0.4, 0.5, 0.3);
        } else if (tick == SCREAM_DRAW + 10) {
            this.sound(level, feet, SoundEvents.TRIDENT_RETURN, 2.0F, 0.4F);
            level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), feet.x, feet.y + 3.2, feet.z, 60,
                    0.5, 0.8, 0.5, 0.08);
        } else if (tick == SCREAM_IMPACT) {
            this.slam(level, feet, Move.SCREAM.radius, 10.0F, 100, 1);
            this.sound(level, feet, SoundEvents.WITHER_BREAK_BLOCK, 1.5F, 0.6F);
            this.sound(level, feet, SoundEvents.GENERIC_EXPLODE.value(), 1.5F, 0.6F);
        }
        this.shockwave(level, feet, Move.SCREAM, tick, 7);
    }

    /** The moment he is corrupted: red and black boil off him and the light dims for those nearby. */
    private void turn(ServerLevel level, Vec3 feet) {
        this.golem.corrupt();
        this.sound(level, feet, SoundEvents.WITHER_SPAWN, 0.8F, 0.6F);
        level.sendParticles(ParticleTypes.SQUID_INK, feet.x, feet.y + 1.8, feet.z, 90, 0.5, 1.0, 0.5, 0.2);
        level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), feet.x, feet.y + 1.8, feet.z, 90,
                0.6, 1.0, 0.6, 0.15);
        for (Player player : level.players()) {
            if (player.distanceToSqr(this.golem) <= 16.0 * 16.0 && !player.isCreative() && !player.isSpectator()) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80), this.golem);
            }
        }
    }

    /** Damage and a toss for everything around centre, with wither if witherTicks is above 0. */
    private void slam(ServerLevel level, Vec3 centre, float radius, float damage, int witherTicks, int amplifier) {
        for (LivingEntity victim : this.victims(level, centre, radius)) {
            DamageSource source = this.golem.damageSources().mobAttack(this.golem);
            if (!victim.hurt(source, damage)) {
                continue;
            }
            this.push(victim, victim.position().subtract(centre).multiply(1.0, 0.0, 1.0).normalize().scale(0.9), 0.6);
            if (witherTicks > 0) {
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, witherTicks, amplifier), this.golem);
            }
        }

        this.sound(level, centre, SoundEvents.MACE_SMASH_GROUND_HEAVY, 2.0F, 0.8F);
        level.sendParticles(ParticleTypes.EXPLOSION, centre.x, centre.y + 0.3, centre.z, 3, 0.8, 0.2, 0.8, 0.0);
        level.sendParticles(this.chips(), centre.x, centre.y + 0.8, centre.z, 90, 1.0, 0.6, 1.0, 0.4);
        if (this.golem.isCorrupted()) {
            level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), centre.x, centre.y + 0.5, centre.z, 90,
                    1.5, 0.4, 1.5, 0.25);
            level.sendParticles(ParticleTypes.SQUID_INK, centre.x, centre.y + 0.4, centre.z, 50, 1.5, 0.3, 1.5, 0.1);
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF1A0308),
                    centre.x, centre.y + 1.0, centre.z, 80, 2.0, 0.8, 2.0, 1.0);
        } else {
            level.sendParticles(ParticleTypes.SNOWFLAKE, centre.x, centre.y + 0.5, centre.z, 80, 1.2, 0.5, 1.2, 0.12);
        }
    }

    /** One step of the shockwave racing outwards. */
    private void ring(ServerLevel level, Vec3 centre, double radius) {
        int points = (int) (radius * 9);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = centre.x + Math.cos(angle) * radius;
            double z = centre.z + Math.sin(angle) * radius;
            level.sendParticles(this.chips(), x, centre.y + 0.2, z, 1, 0.1, 0.1, 0.1, 0.1);
            if (i % 3 == 0) {
                level.sendParticles(this.dust(), x, centre.y + 0.3, z, 1, 0.0, 0.1, 0.0, 0.02);
            }
        }
    }

    /** Flying chips: ice, or dark red once he has turned. */
    private ParticleOptions chips() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                (this.golem.isCorrupted() ? Blocks.NETHER_WART_BLOCK : Blocks.PACKED_ICE).defaultBlockState());
    }

    private ParticleOptions dust() {
        return this.golem.isCorrupted() ? BLOOD : ParticleTypes.SNOWFLAKE;
    }

    private Iterable<LivingEntity> victims(ServerLevel level, Vec3 centre, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class,
                new AABB(centre, centre).inflate(radius, 2.5, radius),
                e -> e.isAlive() && !(e instanceof ChainedGolem) && !(e instanceof GolemBoss)
                        && !(e instanceof ArmorStand)
                        && e.position().subtract(centre).horizontalDistance() <= radius
                        && this.golem.hasLineOfSight(e));
    }

    private void push(LivingEntity victim, Vec3 push, double lift) {
        double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * strength, lift * strength, push.z * strength));
        victim.hurtMarked = true;
    }

    private void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, this.golem.getSoundSource(), volume, pitch);
    }

    /** The dark that hangs about him once he has turned. Client only. */
    void aura() {
        var level = this.golem.level();
        level.addParticle(BLOOD, this.golem.getRandomX(1.0), this.golem.getRandomY(), this.golem.getRandomZ(1.0),
                0.0, 0.0, 0.0);
        if (this.golem.getRandom().nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE, this.golem.getRandomX(0.8), this.golem.getRandomY(),
                    this.golem.getRandomZ(0.8), 0.0, 0.02, 0.0);
        }
    }
}
