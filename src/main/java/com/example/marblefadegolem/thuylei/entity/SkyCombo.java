package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import org.joml.Vector3f;

/**
 * What follows the kick from below: the target flies high and hangs there, he flashes round them kicking, then flips
 * and drives them into the ground. No block is harmed.
 */
public final class SkyCombo {
    /** How hard the kick throws them up: about twelve blocks. */
    private static final double LAUNCH = 1.6;
    private static final int LEAP = 8;
    private static final int HANG = 17;
    private static final int FIRST_HIT = 20;
    private static final int SECOND_HIT = 27;
    private static final int SLAM = 37;
    /** Long enough to see them to the ground. */
    private static final int LAUNCHED_TICKS = 70;
    private static final int HEAVY_TICKS = 60;
    /** Shares of his attack damage. */
    private static final float AIR_HIT = 0.22F;
    private static final float SLAM_HIT = 0.67F;
    private static final float LANDING_HIT = 4.0F;

    private static final ParticleOptions RED = new DustParticleOptions(new Vector3f(0.75F, 0.04F, 0.08F), 1.2F);
    private static final ParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.05F, 0.03F, 0.06F), 1.3F);

    private final ThuyLei boss;
    private LivingEntity victim;
    private Vec3 heading = Vec3.ZERO;

    SkyCombo(ThuyLei boss) {
        this.boss = boss;
    }

    /** The foot has got under them. */
    void launch(LivingEntity target, Vec3 along) {
        this.victim = target;
        this.heading = along;
        target.addEffect(new MobEffectInstance(ThuyLeiRegistry.LAUNCHED, LAUNCHED_TICKS, 0, false, false, false),
                this.boss);
        throwAt(target, new Vec3(0.0, LAUNCH, 0.0));
        Reaction.tell(target, Reaction.LAUNCHED);
        this.boss.impact();
        this.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 2.0F, 0.6F);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.9F, 1.5F);
        this.ring(target.position().add(0.0, 0.2, 0.0), 1.6, RED, 40);
        this.particles(ParticleTypes.GUST, target.position().add(0.0, 0.5, 0.0), 1, 0.0, 0.0);
        this.particles(ParticleTypes.SWEEP_ATTACK, target.position().add(0.0, 1.0, 0.0), 4, 0.4, 0.0);
    }

    /** One tick of the chase. Returns false once there is no one left to chase. */
    boolean tick(int tick) {
        LivingEntity target = this.victim;
        if (target == null || !target.isAlive() || target.level() != this.boss.level()) {
            return false;
        }
        float damage = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (tick < HANG) {
            // A streak behind them on the way up
            this.particles(RED, target.position().add(0.0, 0.6, 0.0), 8, 0.2, 0.0);
            this.particles(ParticleTypes.CLOUD, target.position(), 2, 0.15, 0.01);
        }
        if (tick < LEAP) {
            this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
        } else if (tick < HANG) {
            if (tick == LEAP) {
                this.sound(SoundEvents.BREEZE_JUMP, 1.6F, 0.7F);
                this.dust(this.boss.position(), 40, 0.6);
                this.ring(this.boss.position().add(0.0, 0.1, 0.0), 1.2, BLACK, 30);
            }
            Vec3 step = target.position().subtract(this.heading.scale(1.4)).subtract(this.boss.position())
                    .scale(1.0 / Math.max(1, HANG - tick));
            this.boss.setDeltaMovement(step);
            this.particles(BLACK, this.boss.position().add(0.0, 1.0, 0.0), 6, 0.25, 0.0);
        } else if (tick <= SLAM) {
            // Both of them hang while he works
            throwAt(target, new Vec3(0.0, 0.01, 0.0));
            this.boss.setDeltaMovement(Vec3.ZERO);
            Vec3 side = new Vec3(-this.heading.z, 0.0, this.heading.x);
            if (tick == HANG) {
                this.flash(target, this.heading.scale(-1.3));
                this.sound(SoundEvents.BELL_RESONATE, 1.4F, 0.6F);
            } else if (tick == FIRST_HIT - 1) {
                this.flash(target, side.scale(1.3));
            } else if (tick == SECOND_HIT - 2) {
                this.flash(target, side.scale(-1.3));
            } else if (tick == SECOND_HIT + 3) {
                this.flash(target, this.heading.scale(-0.9).add(0.0, 1.5, 0.0));
            }
            if (tick == FIRST_HIT || tick == SECOND_HIT) {
                this.airHit(target, damage * AIR_HIT, tick == FIRST_HIT ? 0.8F : 1.0F);
                Reaction.tell(target, tick == FIRST_HIT ? Reaction.HIT_FROM_RIGHT : Reaction.HIT_FROM_LEFT);
            }
            this.face(target);
            if (tick == SLAM) {
                this.slam(target, damage * SLAM_HIT);
            }
        } else {
            // Down after them
            this.boss.setDeltaMovement(0.0, tick < SLAM + 4 ? 0.1 : -1.1, 0.0);
            if (!target.onGround() && target.hasEffect(ThuyLeiRegistry.CRUSHED)) {
                this.particles(RED, target.position().add(0.0, 1.0, 0.0), 14, 0.2, 0.0);
                this.particles(ParticleTypes.LARGE_SMOKE, target.position().add(0.0, 1.4, 0.0), 4, 0.2, 0.01);
            }
        }
        return true;
    }

    /** Gone from where he was and there beside them, leaving smoke at both. Stays put if a wall is in the way. */
    private void flash(LivingEntity target, Vec3 offset) {
        Vec3 to = target.position().add(offset);
        Vec3 move = to.subtract(this.boss.position());
        if (!this.boss.level().noCollision(this.boss, this.boss.getBoundingBox().move(move))) {
            return;
        }
        this.smoke(this.boss.position());
        this.boss.teleportTo(to.x, to.y, to.z);
        this.smoke(to);
        this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 1.6F);
    }

    private void smoke(Vec3 at) {
        this.particles(BLACK, at.add(0.0, 1.2, 0.0), 14, 0.3, 0.0);
        this.particles(RED, at.add(0.0, 1.2, 0.0), 10, 0.4, 0.0);
    }

    private void airHit(LivingEntity target, float damage, float pitch) {
        target.invulnerableTime = 0;
        target.hurt(this.boss.damageSources().mobAttack(this.boss), damage);
        throwAt(target, new Vec3(0.0, 0.12, 0.0));
        Vec3 chest = target.position().add(0.0, 1.0, 0.0);
        this.particles(ParticleTypes.FLASH, chest, 1, 0.0, 0.0);
        this.particles(ParticleTypes.CRIT, chest, 25, 0.3, 0.7);
        this.particles(ParticleTypes.SWEEP_ATTACK, chest, 3, 0.4, 0.0);
        this.ring(chest, 1.4, RED, 28);
        this.sound(SoundEvents.PLAYER_ATTACK_CRIT, 1.8F, pitch);
        this.sound(SoundEvents.ANVIL_LAND, 0.35F, pitch + 0.8F);
    }

    private void slam(LivingEntity target, float damage) {
        if (this.boss.distanceTo(target) > 5.0) {
            return;
        }
        target.invulnerableTime = 0;
        target.hurt(this.boss.damageSources().mobAttack(this.boss), damage);
        // Heavy first, so the whole of the drop is under it
        target.addEffect(new MobEffectInstance(ThuyLeiRegistry.CRUSHED, HEAVY_TICKS), this.boss);
        throwAt(target, new Vec3(0.0, -2.4, 0.0));
        Reaction.tell(target, Reaction.SLAMMED);
        this.boss.impact();
        Vec3 chest = target.position().add(0.0, 1.0, 0.0);
        this.particles(ParticleTypes.SONIC_BOOM, chest, 1, 0.0, 0.0);
        this.particles(ParticleTypes.EXPLOSION, chest, 5, 0.7, 0.0);
        this.particles(ParticleTypes.CRIT, chest, 60, 0.4, 1.0);
        this.ring(chest, 1.5, BLACK, 36);
        this.ring(chest, 2.6, RED, 56);
        this.ring(chest, 3.6, ParticleTypes.CLOUD, 48);
        this.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4F, 1.4F);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.9F);
    }

    /** The ground where they come down. Called in place of the fall itself, which does them no harm. */
    public static void land(LivingFallEvent event) {
        LivingEntity fallen = event.getEntity();
        boolean heavy = fallen.hasEffect(ThuyLeiRegistry.CRUSHED);
        if (!heavy && !fallen.hasEffect(ThuyLeiRegistry.LAUNCHED)) {
            return;
        }
        event.setCanceled(true);
        if (!heavy || !(fallen.level() instanceof ServerLevel level)) {
            return;
        }
        fallen.removeEffect(ThuyLeiRegistry.CRUSHED);
        fallen.removeEffect(ThuyLeiRegistry.LAUNCHED);
        fallen.invulnerableTime = 0;
        fallen.hurt(fallen.damageSources().fall(), LANDING_HIT);
        Reaction.tell(fallen, Reaction.LANDED);

        crater(level, fallen);
    }

    /** The blast and the rings of broken ground where a body has been driven into it. */
    static void crater(ServerLevel level, LivingEntity fallen) {
        Vec3 at = fallen.position();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.3, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.2, at.z, 25, 1.2, 0.1, 1.2, 0.03);
        level.sendParticles(RED, at.x, at.y + 1.5, at.z, 50, 0.2, 1.4, 0.2, 0.0);
        BlockState under = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
        for (int ring = 1; ring <= 4; ring++) {
            double radius = ring * 1.1;
            int points = ring * 10;
            for (int i = 0; i < points; i++) {
                float angle = Mth.TWO_PI * i / points;
                double x = at.x + Mth.cos(angle) * radius;
                double z = at.z + Mth.sin(angle) * radius;
                if (!under.isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), x, at.y + 0.2, z, 5,
                            0.1, 0.5 - ring * 0.08, 0.1, 0.3);
                }
                if (ring == 2 || ring == 4) {
                    level.sendParticles(RED, x, at.y + 0.15, z, 2, 0.1, 0.05, 0.1, 0.0);
                }
            }
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.0F, 0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.5F);
        for (ThuyLei near : level.getEntitiesOfClass(ThuyLei.class, fallen.getBoundingBox().inflate(16.0))) {
            near.impact();
        }
    }

    private static void throwAt(LivingEntity target, Vec3 motion) {
        target.setDeltaMovement(motion);
        target.hurtMarked = true;
    }

    private void face(LivingEntity target) {
        Vec3 to = target.position().subtract(this.boss.position()).multiply(1.0, 0.0, 1.0);
        if (to.lengthSqr() > 1.0E-4) {
            Vec3 along = to.normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-along.x, along.z));
            this.boss.setYRot(yaw);
            this.boss.yBodyRot = yaw;
            this.boss.yHeadRot = yaw;
        }
    }

    private void ring(Vec3 at, double radius, ParticleOptions particle, int points) {
        for (int i = 0; i < points; i++) {
            float angle = Mth.TWO_PI * i / points;
            this.particles(particle, at.add(Mth.cos(angle) * radius, 0.0, Mth.sin(angle) * radius), 1, 0.0, 0.0);
        }
    }

    private void particles(ParticleOptions particle, Vec3 at, int count, double spread, double speed) {
        if (this.boss.level() instanceof ServerLevel level) {
            level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, speed);
        }
    }

    private void dust(Vec3 at, int count, double spread) {
        BlockState ground = this.boss.level().getBlockState(this.boss.getOnPos());
        if (!ground.isAir()) {
            this.particles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.add(0.0, 0.1, 0.0), count, spread,
                    0.2);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.boss.playSound(sound, volume, pitch);
    }
}
