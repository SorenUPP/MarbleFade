package com.example.marblefadegolem.glacier.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * A twin's place in the Split Caldera. It stands there dormant until a challenger steps onto the floor, when both wake,
 * and goes back once the floor is left to it. Golems called any other way have no post and are untouched by this.
 */
public final class ArenaPost {
    /** How near a post, and how near its height, a challenger must come to wake the twins. */
    private static final double WAKE = 52.0;
    private static final double WAKE_HEIGHT = 12.0;
    /** With no one this near, the fight is over. */
    private static final double ABANDONED = 90.0;
    /** How far a post lies from the middle of the arena, Glacier's to the west and Ember's to the east. */
    private static final int FROM_MIDDLE = 23;
    /** How far from the middle a fighting twin may get: just inside the floor. */
    private static final double FENCE = 46.0;

    private final GolemBoss boss;
    @Nullable
    private BlockPos home;

    ArenaPost(GolemBoss boss) {
        this.boss = boss;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post event) -> {
            if (event.getEntity() instanceof GolemBoss boss && !boss.level().isClientSide) {
                boss.post.tick();
            }
        });
    }

    boolean stationed() {
        return this.home != null;
    }

    /** Takes where it now stands as its post, and waits. */
    void claim() {
        this.home = this.boss.blockPosition();
        this.boss.setNoAi(true);
    }

    private void tick() {
        if (this.home == null || !this.boss.isAlive()) {
            return;
        }
        if (!this.boss.isNoAi()) {
            this.fence();
        }
        if (this.boss.tickCount % 10 != 0) {
            return;
        }
        Vec3 post = Vec3.atBottomCenterOf(this.home);
        if (this.boss.isNoAi()) {
            if (this.challengerWithin(post, WAKE, WAKE_HEIGHT)) {
                this.wake();
            }
        } else if (!this.boss.isNoGravity() && this.boss.getTransformTicks() == 0
                && !this.challengerWithin(post, ABANDONED, ABANDONED)) {
            this.boss.setTarget(null);
            this.boss.getNavigation().stop();
            this.boss.teleportTo(post.x, post.y, post.z);
            this.boss.setDeltaMovement(Vec3.ZERO);
            this.boss.setNoAi(true);
        }
        // The bar is for those in the caldera, once the fight is on
        for (ServerPlayer player : ((ServerLevel) this.boss.level()).players()) {
            if (!this.boss.isNoAi() && player.position().subtract(post).horizontalDistance() < ABANDONED) {
                this.boss.bossEvent.addPlayer(player);
            } else {
                this.boss.bossEvent.removePlayer(player);
            }
        }
    }

    /**
     * No dash, leap, retreat or knock takes a twin out of the arena: at the edge of the floor it is stopped, one that
     * has dropped below it is put back on its post, and it gives up on whoever stands outside.
     */
    private void fence() {
        Vec3 middle = Vec3.atBottomCenterOf(this.home.east(this.boss.isGlacier() ? FROM_MIDDLE : -FROM_MIDDLE));
        if (this.boss.getY() < middle.y - 3.0) {
            this.boss.teleportTo(this.home.getX() + 0.5, this.home.getY(), this.home.getZ() + 0.5);
            this.boss.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 out = this.boss.position().subtract(middle).multiply(1.0, 0.0, 1.0);
        if (out.length() > FENCE) {
            Vec3 away = out.normalize();
            this.boss.setPos(middle.x + away.x * FENCE, this.boss.getY(), middle.z + away.z * FENCE);
            Vec3 movement = this.boss.getDeltaMovement();
            double outward = movement.x * away.x + movement.z * away.z;
            if (outward > 0.0) {
                this.boss.setDeltaMovement(movement.subtract(away.scale(outward)));
            }
            this.boss.getNavigation().stop();
        }
        LivingEntity target = this.boss.getTarget();
        if (target != null && target.position().subtract(middle).horizontalDistance() > FENCE + 3.0) {
            this.boss.setTarget(null);
        }
    }

    private boolean challengerWithin(Vec3 post, double reach, double height) {
        return ((ServerLevel) this.boss.level()).players().stream().anyMatch(player -> player.isAlive()
                && player.gameMode.isSurvival() && Math.abs(player.getY() - post.y) < height
                && player.position().subtract(post).horizontalDistance() < reach);
    }

    /** This one and its twin, together. */
    private void wake() {
        this.boss.setNoAi(false);
        this.boss.level().getEntitiesOfClass(GolemBoss.class, this.boss.getBoundingBox().inflate(60.0),
                other -> other.post.stationed()).forEach(other -> other.setNoAi(false));
    }

    /** A blow from a player wakes them from anywhere. */
    void struck(@Nullable Entity attacker) {
        if (this.home != null && attacker instanceof Player && this.boss.isNoAi() && !this.boss.level().isClientSide) {
            this.wake();
        }
    }

    void save(CompoundTag tag) {
        if (this.home != null) {
            tag.putLong("Post", this.home.asLong());
        }
    }

    void load(CompoundTag tag) {
        this.home = tag.contains("Post") ? BlockPos.of(tag.getLong("Post")) : null;
    }
}
