package com.example.marblefadegolem.glacier.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.STOMP_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.STOMP_IMPACT;

/** What a stomp does when the foot lands, and the ring of ice running out from it. */
final class StompShockwave {
    private final GolemBoss boss;

    /** How long a stomp's shockwave takes to run out. */
    private static final int WAVE_TICKS = 8;
    private static final double STOMP_RADIUS = 5.0;

    /** Of the attack damage. */
    private static final float STOMP_DAMAGE = 0.8F;

    /** Where the last stomp landed, set on both sides. */
    Vec3 stompSpot = Vec3.ZERO;

    /** tickCount when it did. */
    int stompedAt = -100;

    /** Server: shockwave progress, 0 when none. */
    int waveTick;

    StompShockwave(GolemBoss boss) {
        this.boss = boss;
    }

    /**
     * Ice bursts out from the stamping foot: everyone close is hurt, tossed and chilled.
     *
     * A burst of frost shooting up, and cold rolling out.
     * Ice spikes and camera shake.
     */
    void stompImpact(ServerLevel level) {
        float damage = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE) * STOMP_DAMAGE;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                this.boss.getBoundingBox().inflate(STOMP_RADIUS, 1.0, STOMP_RADIUS),
                e -> e.isAlive() && !(e instanceof GolemBoss))) {
            if (this.boss.distanceTo(victim) > STOMP_RADIUS || !this.boss.hasLineOfSight(victim)
                    || !victim.hurt(this.boss.damageSources().mobAttack(this.boss), damage)) {
                continue;
            }
            double strength = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 push = victim.position().subtract(this.boss.position()).multiply(1.0, 0.0, 1.0).normalize()
                    .scale(0.9 * strength);
            victim.setDeltaMovement(push.x, 0.6 * strength, push.z);
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this.boss);
            victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 80));
        }
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2 * i / 48;
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.boss.getX(), this.boss.getY() + 0.2, this.boss.getZ(),
                    0, Math.cos(angle), 0.05, Math.sin(angle), 0.5);
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                this.boss.getX(), this.boss.getY() + 0.4, this.boss.getZ(), 80, 1.6, 0.3, 1.6, 0.3);
        level.sendParticles(ParticleTypes.EXPLOSION, this.boss.getX(), this.boss.getY() + 0.3, this.boss.getZ(),
                3, 1.0, 0.1, 1.0, 0.0);
        this.boss.playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2.5F, 0.7F);
        this.boss.playSound(SoundEvents.GLASS_BREAK, 2.0F, 0.5F);
        this.boss.playSound(SoundEvents.TRIDENT_THUNDER.value(), 0.8F, 1.6F);
        this.boss.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 2.5F, 0.5F);
        level.sendParticles(ParticleTypes.END_ROD, this.boss.getX(), this.boss.getY() + 0.4, this.boss.getZ(),
                60, 0.3, 0.2, 0.3, 0.3);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.boss.getX(), this.boss.getY() + 2.0, this.boss.getZ(),
                150, 0.7, 1.8, 0.7, 0.12);
        level.sendParticles(ParticleTypes.CLOUD, this.boss.getX(), this.boss.getY() + 0.3, this.boss.getZ(),
                60, 1.8, 0.2, 1.8, 0.14);
        this.stompSpot = this.boss.position();
        this.waveTick = 1;
        level.broadcastEntityEvent(this.boss, STOMP_EVENT);
    }

    /** A ring of flying ice running outwards from where the foot came down. */
    void stompWave(ServerLevel level) {
        double radius = (STOMP_RADIUS + 1.0) * this.waveTick / WAVE_TICKS;
        int count = 12 + this.waveTick * 5;
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            double x = this.stompSpot.x + Math.cos(angle) * radius;
            double z = this.stompSpot.z + Math.sin(angle) * radius;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                    x, this.stompSpot.y + 0.2, z, 3, 0.1, 0.2, 0.1, 0.2);
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, this.stompSpot.y + 0.3, z, 1, 0.05, 0.3, 0.05, 0.05);
        }
        if (++this.waveTick > WAVE_TICKS) {
            this.waveTick = 0;
        }
    }

    /** Snow drawn in around the raised foot while a stomp charges. */
    void stompGather() {
        int tick = this.boss.getStompTick();
        if (tick == 0 || tick >= STOMP_IMPACT) {
            return;
        }
        Vec3 foot = this.boss.position()
                .add(Vec3.directionFromRotation(0.0F, this.boss.yBodyRot + 90.0F).scale(0.45))
                .add(Vec3.directionFromRotation(0.0F, this.boss.yBodyRot).scale(0.8)).add(0.0, 0.7, 0.0);
        for (int i = 0; i < 6; i++) {
            Vec3 from = new Vec3(this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian(), this.boss.getRandom().nextGaussian())
                    .normalize().scale(1.6);
            this.boss.level().addParticle(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SNOWFLAKE,
                    foot.x + from.x, foot.y + from.y, foot.z + from.z,
                    -from.x * 0.1, -from.y * 0.1, -from.z * 0.1);
        }
    }
}
