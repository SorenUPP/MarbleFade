package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.ATTACK_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_SLAM_OFFSET;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.MAX_SPEARS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.RING_RADIUS;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SLAM_COOLDOWN;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SLAM_IMPACT_TICK;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SLAM_LENGTH;

/** The two armed slam, also used to land a leap: timing, damage and everything it throws up. */
final class SlamAttack {
    private final GolemBoss boss;
    private static final double SLAM_RADIUS = 4.0;
    private static final double RAGE_SLAM_RADIUS = 6.0;

    /** Straight up, about forty-eight blocks. */
    private static final double LEAP_LAUNCH_SPEED = 3.35;

    /** Long enough to hang there for the spears. */
    private static final int LEAP_SLOW_FALL_TICKS = 200;
    private static final int SHOCKWAVE_TICKS = 5;
    private static final int RING_POINTS = 40;
    private static final double SLAM_PUSH = 2.0;
    private static final double SLAM_LIFT = 1.0;

    /** 0 when not slamming, counts up on both sides. */
    int slamTick;
    int slamCooldown;
    Vec3 slamCentre = Vec3.ZERO;

    /** The slam in progress is the one aimed at them. */
    boolean markedSlam;

    /** The slam under way ended a leap, set on both sides. */
    boolean leapSlam;

    SlamAttack(GolemBoss boss) {
        this.boss = boss;
    }

    boolean startSlam() {
        if (this.slamCooldown > 0 || this.boss.swipe.swipeTick > 0 || this.slamTick > 0) {
            return false;
        }
        this.slamCooldown = SLAM_COOLDOWN;
        this.slamTick = 1;
        this.leapSlam = false;
        this.markedSlam = this.boss.tether.marked;
        this.boss.level().broadcastEntityEvent(this.boss, ATTACK_EVENT);
        this.boss.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 0.6F);
        return true;
    }

    private void warningRing(ServerLevel level, LivingEntity target) {
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2 * i / 16 + this.slamTick * 0.2;
            level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX() + Math.cos(angle) * 1.5,
                    target.getY() + 0.15, target.getZ() + Math.sin(angle) * 1.5, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    double slamRadius() {
        return this.boss.isEnraged() ? RAGE_SLAM_RADIUS : SLAM_RADIUS;
    }

    /**
     * Hits everything around the spot just in front of the golem's feet, or around a marked player
     * wherever they are. Returns whether the tether holder was hit.
     *
     * No shield, no grace period: the mark always lands.
     * Straight up and floating down, instead of being thrown away.
     * Send the toss to players.
     * Frosted screen, no damage.
     */
    private boolean slamImpact(ServerLevel level) {
        LivingEntity holder = this.boss.tether.tetherTarget;
        LivingEntity markedVictim = this.markedSlam ? holder : null;
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.boss.yBodyRot);
        this.slamCentre = markedVictim != null ? markedVictim.position() : this.boss.position().add(forward.scale(1.5));
        this.boss.setSynced(DATA_SLAM_OFFSET, this.slamCentre.subtract(this.boss.position()).toVector3f());

        float base = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
        AABB area = new AABB(this.slamCentre, this.slamCentre).inflate(this.slamRadius(), 2.0, this.slamRadius());
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> !(e instanceof GolemBoss) && e.isAlive());
        if (markedVictim != null && !victims.contains(markedVictim)) {
            victims.add(markedVictim);
        }

        boolean hitHolder = false;
        List<LivingEntity> launched = new ArrayList<>();
        for (LivingEntity victim : victims) {
            Vec3 away = victim.position().subtract(this.slamCentre).multiply(1.0, 0.0, 1.0);
            if (victim == markedVictim) {
                victim.stopUsingItem();
                victim.invulnerableTime = 0;
            } else if (away.length() > this.slamRadius() || !this.boss.hasLineOfSight(victim)) {
                continue;
            }
            float damage = (int) base > 0 ? base / 2.0F + this.boss.getRandom().nextInt((int) base) : base;
            DamageSource source = this.boss.damageSources().mobAttack(this.boss);
            if (victim.hurt(source, damage)) {
                hitHolder |= victim == holder;
                double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                Vec3 push = away.normalize().scale(SLAM_PUSH * strength);
                double lift = SLAM_LIFT * strength;
                if (this.leapSlam) {
                    victim.setDeltaMovement(0.0, LEAP_LAUNCH_SPEED * strength, 0.0);
                    victim.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, LEAP_SLOW_FALL_TICKS), this.boss);
                    if (strength > 0.0 && launched.size() < MAX_SPEARS) {
                        launched.add(victim);
                    }
                } else {
                    victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, lift, push.z));
                }
                victim.hurtMarked = true;
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 130));
                EnchantmentHelper.doPostAttackEffects(level, victim, source);
            }
        }

        this.slamSound(level, SoundEvents.MACE_SMASH_GROUND_HEAVY, 2.0F, 0.8F);
        this.slamSound(level, SoundEvents.GLASS_BREAK, 1.5F, 0.5F);
        level.sendParticles(ParticleTypes.EXPLOSION, this.slamCentre.x, this.slamCentre.y + 0.2, this.slamCentre.z,
                1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.slamCentre.x, this.slamCentre.y + 0.3, this.slamCentre.z,
                60, 1.0, 0.2, 1.0, 0.15);
        if (!launched.isEmpty()) {
            this.boss.spears.spearTheLaunched(launched);
        }
        if (this.leapSlam && this.boss.isEnraged()) {
            this.boss.pickDashTarget(launched);
        }
        this.glacierBurst(level);
        if (this.boss.isEnraged()) {
            this.emberSlam(level);
        }
        return hitHolder;
    }

    /**
     * What the last stand adds to the slam: crimson fireballs and a ring of Cinderblight left burning.
     *
     * The look of withering: black smoke, ink and dark swirls boiling up out of the impact.
     */
    private void emberSlam(ServerLevel level) {
        double x = this.slamCentre.x, y = this.slamCentre.y, z = this.slamCentre.z;
        level.sendParticles(GlacierRegistry.CINDER_BLAST.get(), x, y + 1.0, z, 8, 1.6, 0.8, 1.6, 0.0);
        level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, y + 0.5, z, 120, 1.5, 0.4, 1.5, 0.3);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.6, z, 120, 2.2, 0.7, 2.2, 0.06);
        level.sendParticles(ParticleTypes.SQUID_INK, x, y + 0.4, z, 80, 2.0, 0.4, 2.0, 0.12);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF1A0A10),
                x, y + 1.0, z, 150, 2.5, 1.0, 2.5, 1.0);
        this.slamSound(level, SoundEvents.WITHER_BREAK_BLOCK, 1.5F, 0.7F);
        this.boss.trails.flameTrail.addAll(TrailZones.ring(this.slamCentre, RING_RADIUS, RING_POINTS), level.getGameTime());
        this.slamSound(level, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.7F);
        this.slamSound(level, SoundEvents.BUCKET_EMPTY_LAVA, 2.0F, 0.6F);
    }

    /** A column of frost, flying ice and a second layer of sound. */
    private void glacierBurst(ServerLevel level) {
        double x = this.slamCentre.x, y = this.slamCentre.y, z = this.slamCentre.z;
        level.sendParticles(ParticleTypes.EXPLOSION, x, y + 0.5, z, 6, 1.8, 0.3, 1.8, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, x, y + 0.3, z, 50, 1.5, 0.2, 1.5, 0.12);
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 1.5, z, 150, 0.6, 1.6, 0.6, 0.12);
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, x, y + 0.5, z, 80, 2.0, 0.4, 2.0, 0.2);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                x, y + 1.0, z, 120, 1.2, 0.8, 1.2, 0.5);
        level.sendParticles(ParticleTypes.END_ROD, x, y + 0.4, z, 30, 0.3, 0.2, 0.3, 0.18);
        this.slamSound(level, SoundEvents.AMETHYST_BLOCK_BREAK, 2.0F, 0.5F);
        this.slamSound(level, SoundEvents.PLAYER_HURT_FREEZE, 2.0F, 0.6F);
        this.slamSound(level, SoundEvents.TRIDENT_THUNDER.value(), 0.6F, 1.6F);
    }

    /** Played where the slam lands, which for a marked player can be far from the golem. */
    private void slamSound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, this.slamCentre.x, this.slamCentre.y, this.slamCentre.z, sound,
                this.boss.getSoundSource(), volume, pitch);
    }

    /** One ring of the expanding shockwave: chunks of the ground, broken ice and frost. */
    private void shockwaveRing(ServerLevel level, double radius) {
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
        int points = (int) (radius * 10);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = this.slamCentre.x + Math.cos(angle) * radius;
            double z = this.slamCentre.z + Math.sin(angle) * radius;
            double y = this.slamCentre.y;
            BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.2, z));
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                        x, y + 0.1, z, 3, 0.15, 0.1, 0.15, 0.1);
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ice),
                    x, y + 0.2, z, 1, 0.1, 0.1, 0.1, 0.1);
            if (this.boss.isEnraged() && i % 2 == 0) {
                level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, y + 0.2, z, 1, 0.0, 0.2, 0.0, 0.05);
            }
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.2, z, 1, 0.0, 0.1, 0.0, 0.02);
            }
        }
    }

    /** Counts the slam along: the warning, the impact and the shockwave after it. */
    void tickSlam() {
        if (this.slamCooldown > 0) {
            this.slamCooldown--;
        }
        if (this.slamTick == 0) {
            return;
        }
        if (this.boss.level() instanceof ServerLevel serverLevel && this.boss.isAlive()) {
            if (this.markedSlam && this.slamTick < SLAM_IMPACT_TICK && this.boss.tether.tetherTarget != null) {
                this.warningRing(serverLevel, this.boss.tether.tetherTarget);
            }
            int sinceImpact = this.slamTick - SLAM_IMPACT_TICK;
            if (sinceImpact == 0) {
                boolean hitHolder = this.slamImpact(serverLevel);
                if (this.boss.isEnraged()) {
                    this.boss.hunt.huntAttacks++;
                    this.boss.hunt.huntIdleTicks = 0;
                    this.boss.hunt.nextJump = !this.leapSlam;
                }
                if (hitHolder || this.markedSlam) {
                    this.boss.tether.resetTether();
                }
                this.markedSlam = false;
            }
            if (sinceImpact >= 0 && sinceImpact < SHOCKWAVE_TICKS) {
                this.shockwaveRing(serverLevel, this.slamRadius() * (sinceImpact + 1) / SHOCKWAVE_TICKS);
            }
        } else if (this.boss.level().isClientSide && this.boss.isEnraged() && this.slamTick - SLAM_IMPACT_TICK == 2) {
            // The slam's ring of flame, drawn here from where the server says the slam landed
            Vector3f offset = this.boss.getSlamOffset();
            Vec3 centre = this.boss.position().add(offset.x(), offset.y(), offset.z());
            this.boss.trails.flameTrail.addAll(TrailZones.ring(centre, RING_RADIUS, RING_POINTS), this.boss.level().getGameTime());
        }
        if (++this.slamTick > SLAM_LENGTH) {
            this.slamTick = 0;
        }
    }
}
