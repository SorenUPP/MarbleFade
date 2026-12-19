package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/** The ring that runs out along the ground from his heel. Jump it and it passes under. No block is harmed. */
class GroundWave {
    private static final double SPEED = 0.8;
    private static final double END = 9.0;
    /** How far either side of the ring it catches, and how far off the ground it reaches. */
    private static final double WIDTH = 0.8;
    private static final double HEIGHT = 0.5;

    private final ThuyLei boss;
    private final Set<LivingEntity> caught = new HashSet<>();
    private Vec3 centre;
    private double radius;
    private float damage;

    GroundWave(ThuyLei boss) {
        this.boss = boss;
    }

    void start(Vec3 at, float harm) {
        this.centre = at;
        this.damage = harm;
        // What stands at the middle takes the heel itself
        this.radius = 2.5;
        this.caught.clear();
    }

    void stop() {
        this.centre = null;
    }

    void tick() {
        if (this.centre == null || !(this.boss.level() instanceof ServerLevel level)) {
            return;
        }
        this.radius += SPEED;
        if (this.radius > END) {
            this.stop();
            return;
        }
        int points = (int) (this.radius * 8.0);
        for (int i = 0; i < points; i++) {
            float angle = Mth.TWO_PI * i / points;
            double x = this.centre.x + Mth.cos(angle) * this.radius;
            double z = this.centre.z + Mth.sin(angle) * this.radius;
            BlockState ground = level.getBlockState(BlockPos.containing(x, this.centre.y - 0.5, z));
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, this.centre.y + 0.15, z,
                        4, 0.1, 0.15, 0.1, 0.15);
            }
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.CLOUD, x, this.centre.y + 0.2, z, 1, 0.05, 0.05, 0.05, 0.02);
            }
        }
        AABB box = new AABB(this.centre, this.centre).inflate(this.radius + 1.0, 2.0, this.radius + 1.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
                other -> other != this.boss && other.isAlive() && !this.caught.contains(other))) {
            double out = Math.hypot(victim.getX() - this.centre.x, victim.getZ() - this.centre.z);
            if (Math.abs(out - this.radius) <= WIDTH && Math.abs(victim.getY() - this.centre.y) <= HEIGHT) {
                this.caught.add(victim);
                if (victim.hurt(this.boss.damageSources().mobAttack(this.boss), this.damage)) {
                    victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.6, 0.0));
                    victim.hurtMarked = true;
                }
            }
        }
    }
}
