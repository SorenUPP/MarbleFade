package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.Set;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;

/** The frost and flame left on the ground where the golems walk. */
final class GroundTrails {
    private final GolemBoss boss;
    private static final int FROST_TRAIL_TICKS = 128;
    private static final int FLAME_TRAIL_TICKS = 80;

    /** How often the flames are checked for anyone standing in them. */
    private static final int FLAME_CHECK_TICKS = 4;
    private static final int FLAME_WITHER_TICKS = 60;

    /** Wither II. */
    private static final int FLAME_WITHER_AMPLIFIER = 1;

    /** Ground Ember was over last tick. */
    private Set<BlockPos> lastFootprint = new java.util.HashSet<>();

    /** See TrailZones.footprintKey. */
    private int footprintKey = Integer.MIN_VALUE;

    /** Frost where it walked: drawn on the client only, it does nothing else. */
    private final TrailZones frostTrail = new TrailZones(FROST_TRAIL_TICKS);

    /** Flame where it walked, drawn on both sides and withering whoever stands in it on the server. */
    final TrailZones flameTrail = new TrailZones(FLAME_TRAIL_TICKS);

    GroundTrails(GolemBoss boss) {
        this.boss = boss;
    }

    /**
     * Frost or fire where it walks. Nothing is placed in the world: the ground it has left is remembered for a
     * while, drawn as particles on the client, and the flame also withers whoever stands in it on the server.
     * Frost goes only where the Glacier walks, flame only where Ember does, and MarbleFade leaves both.
     */
    void tickTrails() {
        if (!this.boss.isAlive()) {
            return;
        }
        long now = this.boss.level().getGameTime();
        if (this.boss.onGround()) {
            int key = TrailZones.footprintKey(this.boss.getBoundingBox());
            boolean moved = key != this.footprintKey;
            if (this.boss.fightsAsGlacier() && (moved || this.boss.tickCount % 20 == 0)) {
                this.frostTrail.addAll(TrailZones.under(this.boss.getBoundingBox()), now);
            }
            if (moved && (!this.boss.isGlacier() || this.boss.isEnraged())) {
                // Only the ground already left behind, never where it stands or is heading
                Set<BlockPos> footprint = TrailZones.under(this.boss.getBoundingBox());
                this.lastFootprint.removeAll(footprint);
                this.flameTrail.addAll(this.lastFootprint, now);
                this.lastFootprint = footprint;
            }
            this.footprintKey = key;
        }
        this.frostTrail.prune(now);
        this.flameTrail.prune(now);
        if (this.boss.level().isClientSide) {
            this.trailParticles();
        } else if (this.boss.tickCount % FLAME_CHECK_TICKS == 0 && this.boss.level() instanceof ServerLevel level) {
            this.witherInFlames(level);
        }
    }

    /** Snow lying on the frost and flames rising from the fire. */
    private void trailParticles() {
        for (BlockPos pos : this.frostTrail.positions()) {
            if (this.boss.getRandom().nextInt(5) == 0) {
                this.boss.level().addParticle(ParticleTypes.SNOWFLAKE, pos.getX() + this.boss.getRandom().nextDouble(),
                        pos.getY() + 0.05, pos.getZ() + this.boss.getRandom().nextDouble(), 0.0, 0.01, 0.0);
            }
        }
        for (BlockPos pos : this.flameTrail.positions()) {
            if (this.boss.getRandom().nextInt(3) == 0) {
                this.boss.level().addParticle(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), pos.getX() + this.boss.getRandom().nextDouble(),
                        pos.getY() + 0.3 + this.boss.getRandom().nextDouble() * 0.6, pos.getZ() + this.boss.getRandom().nextDouble(),
                        0.0, 0.02, 0.0);
            }
        }
    }

    /** Withers everything but the golems that is standing in the flame. */
    private void witherInFlames(ServerLevel level) {
        if (this.flameTrail.isEmpty()) {
            return;
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, this.flameTrail.bounds(),
                e -> e.isAlive() && !(e instanceof GolemBoss))) {
            if (!this.flameTrail.touches(victim.getBoundingBox())) {
                continue;
            }
            // Only top up a nearly finished effect: renewing it every time would stop it ever dealing damage
            MobEffectInstance current = victim.getEffect(MobEffects.WITHER);
            if (current == null || current.getDuration() < 20) {
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, FLAME_WITHER_TICKS,
                        FLAME_WITHER_AMPLIFIER), this.boss);
            }
        }
    }
}
