package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.ATTRIBUTE_HEALTH;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.CAST_CANCEL_EVENT;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_DASH;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_ENRAGED;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_LEAP;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_STOMP;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_TRANSFORM;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.LEAP_NONE;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.SHOW_RISE;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.TRANSFORM_TICKS;

/** The change into MarbleFade, and the show it puts on when it dies. */
final class LastStand {
    private final GolemBoss boss;

    /** None straight after the change. */
    private static final int BARRAGE_FIRST_WAIT = 300;
    private static final double DEATH_BLAST_RADIUS = 10.0;

    /** More spectacle than threat. */
    private static final float DEATH_BLAST_DAMAGE = 6.0F;

    LastStand(GolemBoss boss) {
        this.boss = boss;
    }

    void startTransform() {
        if (this.boss.getTransformTicks() > 0) {
            return;
        }
        this.boss.tether.resetTether();
        this.boss.getNavigation().stop();
        this.boss.threats.provoker = null;
        this.boss.threats.aggressors.clear();
        this.boss.spears.volley.clear();
        if (this.boss.spears.castTick > 0) {
            this.boss.spears.castTick = 0;
            this.boss.level().broadcastEntityEvent(this.boss, CAST_CANCEL_EVENT);
        }
        this.boss.slam.slamTick = 0;
        this.boss.swipe.swipeTick = 0;
        this.boss.setSynced(DATA_STOMP, 0);
        this.boss.setSynced(DATA_DASH, false);
        this.boss.setSynced(DATA_LEAP, LEAP_NONE);
        this.boss.setSynced(DATA_TRANSFORM, 1);
        this.boss.setNoGravity(true);
        this.boss.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5.0F, 0.8F);
    }

    void tickTransform(ServerLevel level) {
        int ticks = this.boss.getTransformTicks();
        this.boss.setDeltaMovement(0.0, SHOW_RISE, 0.0);
        this.showBursts(level, ticks);
        if (ticks < TRANSFORM_TICKS) {
            this.boss.setSynced(DATA_TRANSFORM, ticks + 1);
        } else {
            this.boss.setSynced(DATA_TRANSFORM, 0);
            this.boss.setNoGravity(false);
            this.enrage();
        }
    }

    /** Small explosions breaking out over the body, more often as the show goes on. */
    void showBursts(ServerLevel level, int ticks) {
        if (ticks % (ticks < 50 ? 8 : 3) == 0) {
            double x = this.boss.getX() + (this.boss.getRandom().nextDouble() - 0.5) * 3.0;
            double y = this.boss.getY() + this.boss.getRandom().nextDouble() * 3.6;
            double z = this.boss.getZ() + (this.boss.getRandom().nextDouble() - 0.5) * 3.0;
            level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, y, z, 10, 0.2, 0.2, 0.2, 0.1);
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 4, 0.2, 0.2, 0.2, 0.08);
            level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), this.boss.getSoundSource(), 0.6F,
                    0.8F + this.boss.getRandom().nextFloat() * 0.6F);
        }
    }

    /** Wide and loud, but it barely hurts and leaves the blocks alone. */
    void deathBlast(ServerLevel level) {
        double x = this.boss.getX(), y = this.boss.getY() + 1.8, z = this.boss.getZ();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                this.boss.getBoundingBox().inflate(DEATH_BLAST_RADIUS),
                e -> e.isAlive() && !(e instanceof GolemBoss) && this.boss.distanceTo(e) <= DEATH_BLAST_RADIUS)) {
            if (victim.hurt(this.boss.damageSources().explosion(this.boss, this.boss), DEATH_BLAST_DAMAGE)) {
                Vec3 push = victim.position().subtract(this.boss.position()).multiply(1.0, 0.0, 1.0).normalize().scale(0.8);
                victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, 0.5, push.z));
                victim.hurtMarked = true;
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 6, 3.0, 1.5, 3.0, 0.0);
        level.sendParticles(GlacierRegistry.CINDER_BLAST.get(), x, y, z, 30, 4.0, 1.5, 4.0, 0.0);
        level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, y, z, 300, 1.0, 1.0, 1.0, 0.6);
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 300, 1.0, 1.0, 1.0, 0.5);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 150, 0.5, 0.5, 0.5, 0.4);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), this.boss.getSoundSource(), 5.0F, 0.6F);
    }

    /** The last stand: Glacier takes up the Ember's flame for the rest of the fight. */
    private void enrage() {
        float share = this.boss.getHealth() / this.boss.getMaxHealth();
        this.boss.setSynced(DATA_ENRAGED, true);
        this.boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(ATTRIBUTE_HEALTH);
        this.boss.setHealth(share * this.boss.getMaxHealth());
        this.boss.barrageCooldown = BARRAGE_FIRST_WAIT;
        this.boss.bossEvent.setName(this.boss.barName());
        if (this.boss.level() instanceof ServerLevel level) {
            double y = this.boss.getY() + 1.8;
            level.sendParticles(GlacierRegistry.CINDER_BLAST.get(), this.boss.getX(), y, this.boss.getZ(), 12, 1.2, 1.2, 1.2, 0.0);
            level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), this.boss.getX(), y, this.boss.getZ(),
                    150, 0.8, 1.4, 0.8, 0.3);
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.boss.getX(), y, this.boss.getZ(), 100, 0.8, 1.4, 0.8, 0.2);
            this.boss.playSound(SoundEvents.WITHER_SPAWN, 2.0F, 1.3F);
            this.cry();
            this.boss.playSound(SoundEvents.LAVA_EXTINGUISH, 2.0F, 0.5F);
            for (ServerPlayer player : this.boss.bossEvent.getPlayers()) {
                player.displayClientMessage(Component.translatable("message.marblefadegolem.enraged",
                        this.boss.getDisplayName()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
            }
        }
    }

    void cry() {
        this.boss.playSound(SoundEvents.GHAST_AMBIENT, 3.0F, 0.7F + this.boss.getRandom().nextFloat() * 0.2F);
    }
}
