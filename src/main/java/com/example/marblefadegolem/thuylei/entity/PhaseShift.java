package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What he does at the end of the first phase. Everyone who has hurt him is frozen where they stand. He slams the
 * ground and the blow throws him high into the air. There he begins to glow, a seal of crimson and gold burning into
 * the ground beneath him, brighter and brighter until it bursts, and the dragon comes out of the blast.
 */
public final class PhaseShift {
    /** The tick everyone is frozen, the crouch begins, the slam lands, the glow begins and the burst. */
    public static final int FREEZE = 4;
    public static final int CROUCH = 16;
    public static final int SLAM = 30;
    public static final int GLOW = 54;
    public static final int BURST = 124;
    public static final int LENGTH = BURST + 20;
    /** How high he hangs above where he stood. */
    private static final double HEIGHT = 26.0;
    /** The jump boost that marks someone as bound, which the client draws the chains for. */
    public static final int BIND_JUMP = 128;
    private static final double SEAL = 12.0;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.85F, 0.04F, 0.08F), 1.8F);
    private static final DustParticleOptions SPARK = new DustParticleOptions(new Vector3f(0.85F, 0.04F, 0.08F), 0.6F);
    private static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.04F, 0.02F, 0.03F), 2.0F);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(0.9F, 0.68F, 0.2F), 1.5F);

    private final ThuyLei boss;
    private final List<LivingEntity> frozen = new ArrayList<>();
    private double ground;

    PhaseShift(ThuyLei boss) {
        this.boss = boss;
    }

    /** As it begins, while he still stands where he will slam. */
    void start() {
        this.ground = this.boss.getY();
    }

    /** One tick of it. */
    void tick(int tick) {
        if (!(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        if (tick < SLAM) {
            this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
        }
        if (tick == FREEZE) {
            this.freeze(level);
        }
        if (tick >= FREEZE && tick < BURST) {
            this.keepFrozen(level, tick);
        }
        if (tick >= CROUCH && tick < SLAM) {
            this.gather(level, tick);
        }
        if (tick == SLAM) {
            this.slam(level);
        }
        if (tick > SLAM && tick < SLAM + 8) {
            this.ring(level, (tick - SLAM) * 1.6);
        }
        if (tick > SLAM && tick < BURST) {
            // Thrown up and carried to the height he hangs at, and held there without ever sinking
            this.boss.setNoGravity(true);
            this.boss.setOnGround(false);
            double rise = Mth.clamp((this.ground + HEIGHT - this.boss.getY()) * 0.1, -0.1, 1.3);
            this.boss.setDeltaMovement(0.0, rise, 0.0);
        }
        if (tick >= GLOW && tick < BURST) {
            this.glow(level, tick);
        }
        if (tick == BURST) {
            this.burst(level);
        }
    }

    /** Everyone who has hurt him, or whoever he is fighting if no one has, held still in chains. */
    private void freeze(ServerLevel level) {
        this.frozen.clear();
        for (LivingEntity victim : this.boss.attackers(level)) {
            this.frozen.add(victim);
        }
        if (this.frozen.isEmpty() && this.boss.getTarget() != null) {
            this.frozen.add(this.boss.getTarget());
        }
        for (LivingEntity victim : this.frozen) {
            level.sendParticles(SPARK, victim.getX(), victim.getY() + 0.6, victim.getZ(), 40, 0.6, 0.5, 0.6, 0.05);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CHAIN.defaultBlockState()),
                    victim.getX(), victim.getY() + 0.5, victim.getZ(), 20, 0.5, 0.3, 0.5, 0.1);
            victim.playSound(SoundEvents.CHAIN_PLACE, 2.0F, 0.6F);
            victim.playSound(SoundEvents.ANVIL_LAND, 0.8F, 0.6F);
        }
    }

    /** Held until the burst: no walking, no jumping, and the chains of it on the screen. */
    private void keepFrozen(ServerLevel level, int tick) {
        for (LivingEntity victim : this.frozen) {
            if (!victim.isAlive()) {
                continue;
            }
            if (tick % 10 == 0 || tick == FREEZE) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9, false, false, false));
                victim.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, BIND_JUMP, false, false, false));
                victim.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, 4, false, false, false));
            }
            victim.setDeltaMovement(0.0, Math.min(victim.getDeltaMovement().y, 0.0), 0.0);
            victim.hurtMarked = true;
            if (tick % 4 == 0) {
                level.sendParticles(SPARK, victim.getX(), victim.getY() + 0.2, victim.getZ(), 2, 0.5, 0.1, 0.5, 0.0);
            }
        }
    }

    /** Down on his haunches with his fists to the ground, crimson drawn in to them. */
    private void gather(ServerLevel level, int tick) {
        double pull = (tick - CROUCH) / (double) (SLAM - CROUCH);
        for (int i = 0; i < 3; i++) {
            double angle = this.boss.getRandom().nextDouble() * Math.PI * 2.0;
            double radius = 2.5 - pull * 1.6;
            level.sendParticles(RED, this.boss.getX() + Math.cos(angle) * radius, this.boss.getY() + 0.2,
                    this.boss.getZ() + Math.sin(angle) * radius, 1, 0.0, 0.1, 0.0, 0.0);
        }
        if (tick == CROUCH) {
            this.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.6F, 0.5F);
        }
    }

    /** His fists into the ground: the earth cracks open and throws him up. */
    private void slam(ServerLevel level) {
        Vec3 at = this.boss.position();
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 2.5F, 0.55F);
        this.sound(SoundEvents.ANVIL_LAND, 2.0F, 0.5F);
        this.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.5F, 0.6F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.3, at.z, 2, 0.5, 0.1, 0.5, 0.0);
        level.sendParticles(BLACK, at.x, at.y + 0.5, at.z, 120, 1.2, 0.3, 1.2, 0.2);
        level.sendParticles(RED, at.x, at.y + 0.5, at.z, 120, 1.2, 0.3, 1.2, 0.2);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 30, 1.4, 0.1, 1.4, 0.0);
        this.boss.setNoGravity(false);
        this.boss.setDeltaMovement(0.0, 1.3, 0.0);
    }

    /** The shock running out over the ground from the slam, a ring of dust and cracks of flame. */
    private void ring(ServerLevel level, double radius) {
        int points = (int) (radius * 7.0) + 12;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double x = this.boss.getX() + Math.cos(angle) * radius;
            double z = this.boss.getZ() + Math.sin(angle) * radius;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(
                    net.minecraft.core.BlockPos.containing(x, this.ground - 0.5, z))), x, this.ground + 0.2, z, 2, 0.1,
                    0.1, 0.1, 0.1);
            if (i % 3 == 0) {
                level.sendParticles(RED, x, this.ground + 0.3, z, 1, 0.05, 0.05, 0.05, 0.0);
            }
        }
    }

    /**
     * Burning brighter: a seal of two rings and eight spokes in crimson and gold drawn on the ground under him,
     * light pouring up into him down a column, and a thud that comes faster as it goes.
     */
    private void glow(ServerLevel level, int tick) {
        double build = (tick - GLOW) / (double) (BURST - GLOW);
        Vec3 at = this.boss.position();
        if (tick % 4 == 0) {
            this.seal(level, at, build, tick);
        }
        // Light drawn up the column into him, and round him in a tightening spiral
        for (int i = 0; i < 2 + (int) (build * 6.0) * 3; i++) {
            double angle = tick * 0.4 + i * Math.PI * 2.0 / 4.0;
            double radius = 4.0 * (1.0 - build * 0.7);
            double up = (i * 0.37 + tick * 0.6) % HEIGHT;
            level.sendParticles(ParticleTypes.END_ROD, at.x + Math.cos(angle) * radius, this.ground + up,
                    at.z + Math.sin(angle) * radius, 0, 0.0, 0.08, 0.0, 1.0);
        }
        level.sendParticles(ParticleTypes.END_ROD, at.x, this.ground + 0.2 + (tick * 2 % HEIGHT), at.z, 1, 0.15, 0.1, 0.15, 0.0);
        if (this.boss.getRandom().nextFloat() < 0.5F + build * 0.5F) {
            level.sendParticles(GOLD, at.x, at.y + 1.2, at.z, 3, 0.6, 0.9, 0.6, 0.0);
            level.sendParticles(RED, at.x, at.y + 1.2, at.z, 3, 0.6, 0.9, 0.6, 0.0);
        }
        int gap = Math.max(6, 22 - (int) (build * 20.0));
        if ((tick - GLOW) % gap == 0) {
            this.sound(SoundEvents.BEACON_POWER_SELECT, 2.5F, 0.5F + (float) build * 1.2F);
            this.sound(SoundEvents.WARDEN_HEARTBEAT, 3.0F, 0.9F + (float) build * 0.4F);
            for (int i = 0; i < 40; i++) {
                double angle = Math.PI * 2.0 * i / 40;
                level.sendParticles(RED, at.x + Math.cos(angle) * 1.2, at.y + 1.2, at.z + Math.sin(angle) * 1.2, 1,
                        Math.cos(angle) * 0.1, 0.0, Math.sin(angle) * 0.1, 0.6);
            }
        }
    }

    /** Two rings and eight spokes, turning slowly, filling in as the glow builds. */
    private void seal(ServerLevel level, Vec3 at, double build, int tick) {
        double turn = tick * 0.02;
        double radius = SEAL * Math.min(1.0, build * 2.5);
        for (int ring = 0; ring < 2; ring++) {
            double r = radius * (ring == 0 ? 1.0 : 0.62);
            int points = (int) (r * 7.0);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                level.sendParticles(ring == 0 ? GOLD : RED, at.x + Math.cos(angle) * r, this.ground + 0.15,
                        at.z + Math.sin(angle) * r, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        for (int spoke = 0; spoke < 8; spoke++) {
            double angle = turn + Math.PI * 2.0 * spoke / 8;
            for (double d = 0.5; d < radius; d += 0.6) {
                level.sendParticles(spoke % 2 == 0 ? RED : GOLD, at.x + Math.cos(angle) * d, this.ground + 0.15,
                        at.z + Math.sin(angle) * d, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    /** The end of him as a man: a blast in his own colours, and the dragon in his place. */
    private void burst(ServerLevel level) {
        Vec3 at = this.boss.position().add(0.0, 1.2, 0.0);
        for (LivingEntity victim : this.frozen) {
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            victim.removeEffect(MobEffects.JUMP);
            victim.removeEffect(MobEffects.DIG_SLOWDOWN);
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(at.x, this.ground, at.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        // A sphere of crimson, black and gold, and rings of each in every direction
        level.sendParticles(RED, at.x, at.y, at.z, 400, 3.0, 3.0, 3.0, 0.5);
        level.sendParticles(BLACK, at.x, at.y, at.z, 300, 3.0, 3.0, 3.0, 0.5);
        level.sendParticles(GOLD, at.x, at.y, at.z, 300, 3.0, 3.0, 3.0, 0.5);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 6, 2.5, 2.0, 2.5, 0.0);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 3, 0.5, 0.5, 0.5, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 120, 3.0, 3.0, 3.0, 0.15);
        for (int ring = 0; ring < 4; ring++) {
            double radius = 2.0 + ring * 2.2;
            for (int i = 0; i < 60; i++) {
                double angle = Math.PI * 2.0 * i / 60;
                double dx = Math.cos(angle);
                double dz = Math.sin(angle);
                // Flat on the ground, upright round him one way, and upright the other
                level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 0, dx, 0.0, dz, 0.5 + ring * 0.12);
                level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 0, dx, dz, 0.0, 0.5 + ring * 0.1);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 0, 0.0, dx, dz, 0.5 + ring * 0.1);
                if (radius > 100.0) {
                    break;
                }
            }
        }
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 4.0F, 0.5F);
        this.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 4.0F, 0.6F);
        this.sound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.6F);
        // Whoever is near is thrown clear of it
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.boss.getBoundingBox().inflate(14.0),
                other -> other != this.boss && other.isAlive())) {
            Vec3 away = near.position().subtract(at);
            near.knockback(1.8, -away.x, -away.z);
            near.hurtMarked = true;
        }
        ThuyLeiWyrm dragon = ThuyLeiRegistry.THUY_LEI_WYRM.get().create(level);
        if (dragon != null) {
            dragon.moveTo(at.x, at.y, at.z, this.boss.getYRot() + 180.0F, 0.0F);
            dragon.setFightOrigin(net.minecraft.core.BlockPos.containing(at.x, this.ground, at.z));
            dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
            level.addFreshEntity(dragon);
            dragon.playSound(SoundEvents.ENDER_DRAGON_GROWL, 6.0F, 0.7F);
        }
        this.boss.setNoGravity(false);
        this.boss.discard();
    }

    void stop() {
        for (LivingEntity victim : this.frozen) {
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            victim.removeEffect(MobEffects.JUMP);
            victim.removeEffect(MobEffects.DIG_SLOWDOWN);
        }
        this.frozen.clear();
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.boss.playSound(sound, volume, pitch);
    }
}
