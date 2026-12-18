package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Lines of light bursting out of the ground, one of her first moves. Four lines are drawn through wherever the target
 * stands, one after another: along her line of sight, across it and along both diagonals, in no set order. Each shows
 * on the ground, throws up threads of light, and then goes off as a row of pillars. No block is touched.
 *
 * With both arms free the lines come two at a time, crossing where the target stands, and sooner one after another.
 */
final class SeraphBoom {
    private static final int WAVES = 4;
    /** From one wave to the next, and from drawing it to its threads rising. They fire SeraphBeam.FIRE later. */
    private static final int APART = 24;
    private static final int THREADS = 8;
    private static final int FAST_APART = 16;
    private static final int FAST_THREADS = 4;
    /** Half a line's length, and the step between pillars: close enough that there is no slipping between two. */
    private static final double REACH = 12.0;
    private static final double STEP = 1.2;
    private static final double HEIGHT = 10.0;

    private final Seraph seraph;
    /** The way each line runs, as turns from her line of sight. */
    private final List<Double> turns = new ArrayList<>();
    private final List<Vec3> points = new ArrayList<>();
    private int ticks;
    /** Both arms free: decided as she begins. */
    private boolean doubled;

    SeraphBoom(Seraph seraph) {
        this.seraph = seraph;
    }

    void start() {
        this.ticks = 0;
        this.points.clear();
        this.turns.clear();
        this.doubled = this.seraph.isUnbound();
        // All four ways in a random order, and all four again for the second lines
        for (int round = 0; round < (this.doubled ? 2 : 1); round++) {
            List<Double> left = new ArrayList<>(List.of(0.0, Math.PI / 2, Math.PI / 4, -Math.PI / 4));
            while (!left.isEmpty()) {
                this.turns.add(left.remove(this.seraph.getRandom().nextInt(left.size())));
            }
        }
    }

    /** True once the last line has gone off. */
    boolean tick(LivingEntity target) {
        ServerLevel level = (ServerLevel) this.seraph.level();
        int apart = this.doubled ? FAST_APART : APART;
        int threads = this.doubled ? FAST_THREADS : THREADS;
        int wave = this.ticks / apart;
        int at = this.ticks % apart;
        if (wave < WAVES) {
            if (at == 0) {
                this.points.clear();
                int lines = this.doubled ? 2 : 1;
                for (int i = 0; i < lines; i++) {
                    this.draw(target, this.turns.get(wave * lines + i));
                }
                this.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5F, 0.7F + wave * 0.2F);
            }
            if (at < threads && at % 2 == 0) {
                for (Vec3 point : this.points) {
                    level.sendParticles(SeraphHalo.LIGHT, point.x, point.y + 0.15, point.z, 3, 0.3, 0.02, 0.3, 0.0);
                }
            }
            if (at == threads) {
                for (Vec3 point : this.points) {
                    level.addFreshEntity(SeraphBeam.pillar(this.seraph, point, HEIGHT, level));
                }
            }
        }
        // Counted apart from the drawing, as a quick wave fires just as the next is drawn
        int since = this.ticks - threads - SeraphBeam.FIRE;
        if (since >= 0 && since % apart == 0 && since / apart < WAVES) {
            this.sound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 1.5F);
            this.sound(SoundEvents.BEACON_POWER_SELECT, 2.5F, 1.8F);
        }
        return ++this.ticks >= (WAVES - 1) * apart + threads + SeraphBeam.FIRE + 1 + apart / 2;
    }

    /** A line along the ground through where the target stands now. */
    private void draw(LivingEntity target, double turn) {
        Vec3 sight = target.position().subtract(this.seraph.position()).multiply(1.0, 0.0, 1.0);
        double heading = Math.atan2(sight.z, sight.x) + turn;
        Vec3 way = new Vec3(Math.cos(heading), 0.0, Math.sin(heading));
        for (double along = -REACH; along <= REACH; along += STEP) {
            Vec3 above = target.position().add(way.scale(along)).add(0.0, 1.5, 0.0);
            double hover = this.seraph.hoverHeight(above);
            // Where there is no ground within reach, or a wall, nothing comes up
            if (hover != above.y && this.seraph.level().noCollision(this.seraph,
                    new AABB(above, above).inflate(0.1))) {
                this.points.add(new Vec3(above.x, hover - Seraph.HOVER, above.z));
            }
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.seraph.level().playSound(null, this.seraph.getX(), this.seraph.getY(), this.seraph.getZ(), sound,
                this.seraph.getSoundSource(), volume, pitch);
    }
}
