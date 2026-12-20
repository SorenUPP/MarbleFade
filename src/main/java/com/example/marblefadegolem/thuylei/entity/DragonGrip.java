package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How a seizing dragon flies, on the server: out from him, up after its one mark, away with them in its jaws, round and
 * round high in the air, and then straight down to drive them into the ground.
 */
class DragonGrip {
    /** Ticks it swings out before going for its mark, and the longest it spends trying to catch them. */
    private static final int SWING = 5;
    private static final int CHASE = 70;
    /** Ticks it hauls them up, wheels about with them and rears back, and the longest the dive lasts. */
    private static final int HAUL = 14;
    private static final int WHEEL = 52;
    private static final int REAR = 7;
    private static final int DIVE = 20;
    private static final int DROP = HAUL + WHEEL + REAR;
    /** The circle it flies: how wide, how high over the ground, and how many times round. */
    private static final double RADIUS = 5.0;
    private static final double HEIGHT = 9.0;
    private static final double TURNS = 1.5;
    /** How far it rises and falls on the way round, and how long one swell takes. */
    private static final double SWELL = 1.2;
    private static final int SWELL_TICKS = 24;
    private static final double GRASP = 2.4;
    /** How far over the floor its head pulls out of the dive. */
    private static final double PULL_OUT = 1.5;
    /** How far out in front of them the circle starts, so that it climbs away without stopping. */
    private static final double CLIMB_OUT = 4.0;
    private static final float SLAM_HIT = 1.4F;

    private final LivingEntity victim;
    private Vec3 velocity;
    /** The age at which it caught them, or -1. */
    private int caught = -1;
    private Vec3 floor;
    /** Where the circle starts, the way it first heads there and the way to the middle of the circle. */
    private Vec3 start;
    private Vec3 ahead;
    private Vec3 inward;
    /** The age at which they hit the ground. */
    private int landed = -1;
    private boolean done;

    DragonGrip(LivingEntity victim, Vec3 away) {
        this.victim = victim;
        this.velocity = away.normalize().scale(0.9);
    }

    LivingEntity victim() {
        return this.victim;
    }

    boolean carrying() {
        return this.caught >= 0 && !this.done;
    }

    /** Which way it is flying. */
    Vec3 heading() {
        return this.velocity;
    }

    boolean done() {
        return this.done;
    }

    /** One tick: where the head goes, and what happens to whoever it holds. */
    void tick(ThuyLeiDragon dragon, ThuyLei owner, int age) {
        if (this.done) {
            if (this.landed >= 0 && dragon.level() instanceof ServerLevel server) {
                this.shockwave(server, age - this.landed);
            }
            // Up and away
            this.velocity = this.velocity.scale(0.9).add(0.0, 0.2, 0.0);
        } else if (!this.victim.isAlive() || this.victim.level() != dragon.level()
                || this.caught >= 0 && this.victim.getVehicle() != dragon
                || this.caught < 0 && age > CHASE) {
            this.done = true;
        } else if (this.caught < 0) {
            this.chase(dragon, owner, age);
        } else {
            this.carry(dragon, owner, age - this.caught);
        }
        dragon.setPos(dragon.position().add(this.velocity));
    }

    private void chase(ThuyLeiDragon dragon, ThuyLei owner, int age) {
        if (age < SWING) {
            return;
        }
        Vec3 to = this.victim.getBoundingBox().getCenter().subtract(dragon.position());
        if (to.length() <= GRASP) {
            this.seize(dragon, owner, age);
            return;
        }
        double turn = Math.min(0.75, 0.3 + (age - SWING) * 0.03);
        Vec3 heading = this.velocity.normalize().lerp(to.normalize(), turn).normalize();
        this.velocity = heading.scale(Math.min(1.5, to.length()));
    }

    private void seize(ThuyLeiDragon dragon, ThuyLei owner, int age) {
        this.caught = age;
        Vec3 at = this.victim.position();
        Vec3 ahead = this.velocity.multiply(1.0, 0.0, 1.0);
        this.ahead = ahead.lengthSqr() > 1.0E-4 ? ahead.normalize() : new Vec3(0.0, 0.0, 1.0);
        this.inward = new Vec3(-this.ahead.z, 0.0, this.ahead.x);
        this.floor = this.ground(dragon.level(), at.add(0.0, 0.5, 0.0), new Vec3(at.x, at.y - 48.0, at.z));
        this.start = new Vec3(at.x + this.ahead.x * CLIMB_OUT, this.floor.y + HEIGHT, at.z + this.ahead.z * CLIMB_OUT);
        this.velocity = this.ahead.scale(0.4).add(0.0, 0.7, 0.0);
        // Their fall does them no harm, whatever becomes of the dragon
        this.victim.addEffect(new MobEffectInstance(ThuyLeiRegistry.LAUNCHED, 160, 0, false, false, false), owner);
        if (!this.victim.startRiding(dragon, true)) {
            this.done = true;
            return;
        }
        Reaction.tell(this.victim, Reaction.LAUNCHED);
        Reaction.tell(this.victim, Reaction.HELD);
        dragon.level().playSound(null, at.x, at.y, at.z, SoundEvents.ENDER_DRAGON_GROWL, dragon.getSoundSource(), 1.6F,
                1.6F);
    }

    /** What lies along a line downward, or a little below them if nothing does. */
    private Vec3 ground(Level level, Vec3 from, Vec3 to) {
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                this.victim));
        return hit.getType() == HitResult.Type.MISS ? new Vec3(from.x, from.y - 12.0, from.z) : hit.getLocation();
    }

    private void carry(ThuyLeiDragon dragon, ThuyLei owner, int held) {
        if (held < HAUL) {
            Vec3 to = this.start.subtract(dragon.position()).scale(0.25);
            this.velocity = this.velocity.lerp(to, 0.4);
        } else if (held < HAUL + WHEEL) {
            this.wheel(dragon, held - HAUL);
        } else if (held < DROP) {
            // Drawing up before the plunge
            this.velocity = this.velocity.scale(0.6).add(0.0, 0.14, 0.0);
        } else {
            if (held == DROP) {
                this.plunge(dragon);
            }
            Vec3 to = this.floor.add(0.0, PULL_OUT, 0.0).subtract(dragon.position());
            double speed = Math.min(3.0, 1.8 + (held - DROP) * 0.4);
            this.velocity = to.length() > speed ? to.normalize().scale(speed) : to;
            this.trail(dragon.level());
            if (to.length() < 1.2 || held >= DROP + DIVE) {
                this.slam(dragon, owner, this.caught + held);
                return;
            }
        }
        this.victim.fallDistance = 0.0F;
    }

    /**
     * Round the circle, rising and falling. The falls also keep a server from taking the one carried for someone who is
     * flying.
     */
    private void wheel(ThuyLeiDragon dragon, int flown) {
        double angle = Math.PI * 2.0 * TURNS * (flown + 1) / WHEEL;
        Vec3 at = this.start.add(this.inward.scale(RADIUS * (1.0 - Math.cos(angle))))
                .add(this.ahead.scale(RADIUS * Math.sin(angle)))
                .add(0.0, SWELL * Math.sin(Math.PI * 2.0 * flown / SWELL_TICKS), 0.0);
        Vec3 to = at.subtract(dragon.position());
        this.velocity = to.length() > 1.4 ? to.normalize().scale(1.4) : to;
        if (flown % SWELL_TICKS == 0) {
            dragon.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2.0F, 0.9F);
        }
        if (dragon.level() instanceof ServerLevel server) {
            Vec3 held = this.victim.getBoundingBox().getCenter();
            server.sendParticles(ParticleTypes.FLAME, held.x, held.y, held.z, 2, 0.3, 0.5, 0.3, 0.01);
        }
    }

    /** Picks the spot it will drive them into, a little way on from where they are. */
    private void plunge(ThuyLeiDragon dragon) {
        Vec3 from = this.victim.getBoundingBox().getCenter();
        Vec3 heading = this.velocity.multiply(1.0, 0.0, 1.0);
        heading = heading.lengthSqr() > 1.0E-4 ? heading.normalize() : this.ahead;
        Vec3 aim = from.add(heading.x * 6.0, -48.0, heading.z * 6.0);
        // Out past an edge there is nothing that way, so straight down instead
        boolean clear = dragon.level().clip(new ClipContext(from, aim, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this.victim)).getType() == HitResult.Type.MISS;
        this.floor = this.ground(dragon.level(), from, clear ? from.add(0.0, -48.0, 0.0) : aim);
        dragon.playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.5F, 0.7F);
        dragon.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2.0F, 0.6F);
    }

    private void trail(Level level) {
        if (level instanceof ServerLevel server) {
            Vec3 at = this.victim.getBoundingBox().getCenter();
            server.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 18, 0.35, 0.7, 0.35, 0.03);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.6, at.z, 8, 0.3, 0.7, 0.3, 0.01);
        }
    }

    private void slam(ThuyLeiDragon dragon, ThuyLei owner, int age) {
        Level level = dragon.level();
        this.done = true;
        this.landed = age;
        // Right onto the floor, so the blow and the body land together
        Vec3 at = this.floor;
        this.victim.stopRiding();
        if (this.victim instanceof ServerPlayer player) {
            // Told at once, so that they are let go before they are put down
            player.connection.send(new ClientboundSetPassengersPacket(dragon));
        }
        this.victim.teleportTo(at.x, at.y, at.z);
        this.victim.setDeltaMovement(Vec3.ZERO);
        this.victim.hurtMarked = true;
        this.victim.fallDistance = 0.0F;
        this.victim.removeEffect(ThuyLeiRegistry.LAUNCHED);
        this.victim.invulnerableTime = 0;
        this.victim.hurt(owner.damageSources().mobAttack(owner),
                (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * SLAM_HIT);
        Reaction.tell(this.victim, Reaction.LANDED);
        if (level instanceof ServerLevel server) {
            SkyCombo.crater(server, this.victim);
            dragon.impact();
            server.sendParticles(ParticleTypes.FLASH, at.x, at.y + 1.0, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            server.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.8, at.z, 10, 1.8, 0.6, 1.8, 0.0);
            server.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 45, 1.2, 0.2, 1.2, 0.0);
            server.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.3, at.z, 90, 0.3, 0.2, 0.3, 0.35);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 2.0, at.z, 60, 0.6, 1.8, 0.6, 0.04);
            BlockState under = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
            if (!under.isAir()) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.4, at.z, 160,
                        1.6, 0.4, 1.6, 0.6);
            }
            server.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_IMPACT, dragon.getSoundSource(), 2.0F, 0.6F);
            server.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, dragon.getSoundSource(), 2.0F, 0.7F);
        }
        this.velocity = this.velocity.multiply(1.0, 0.0, 1.0).scale(0.4).add(0.0, 0.5, 0.0);
    }

    /** A ring of fire and dust running outward from where they hit. */
    private void shockwave(ServerLevel level, int since) {
        double radius = 1.0 + since * 0.9;
        int points = (int) (radius * 9.0);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double x = this.floor.x + Math.cos(angle) * radius;
            double z = this.floor.z + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.FLAME, x, this.floor.y + 0.2, z, 1, 0.05, 0.05, 0.05, 0.02);
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, this.floor.y + 0.1, z, 1, 0.1, 0.05, 0.1,
                        0.01);
            }
        }
    }
}
