package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What happens in place of Seraph's first death. Copies of her close a ring about whoever she was fighting, she
 * goes out, and then comes down head first in the middle of them, fallen. Nothing here harms anyone or any block.
 */
final class SeraphFall {
    /** Ticks from the last blow: when the ring starts, when she goes, and when she comes down. */
    private static final int RING_FROM = 8;
    private static final int RING_EVERY = 3;
    private static final int RING = 8;
    private static final double RING_RADIUS = 7.0;
    private static final int VANISH = 45;
    private static final int APPEAR = 65;
    private static final int PLUNGE = 8;
    private static final double DROP = 10.0;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.45F, 0.02F, 0.04F), 1.8F);

    private final Seraph seraph;
    private final List<Seraph> ring = new ArrayList<>();
    /** The middle of the ring, on the ground, and how far above it she starts down. */
    private Vec3 centre = Vec3.ZERO;
    private double height;
    private int ticks;

    SeraphFall(Seraph seraph) {
        this.seraph = seraph;
    }

    /** Stops the fight where it stands and fixes the spot. */
    void begin() {
        this.ticks = 0;
        this.ring.clear();
        LivingEntity target = this.seraph.getTarget();
        Vec3 at = target != null && target.isAlive() ? target.position() : this.seraph.position();
        Vec3 above = at.add(0.0, 0.5, 0.0);
        double ground = this.seraph.hoverHeight(above) - Seraph.HOVER;
        // With no ground in reach, where the target stands will have to do
        this.centre = new Vec3(at.x, this.seraph.hoverHeight(above) == above.y ? at.y : ground, at.z);

        this.seraph.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                .forEach(WrappedGoal::stop);
        this.seraph.setAttack(Seraph.RESTING);
        this.seraph.gliding = false;
        this.dropSpells();
        this.sound(SoundEvents.BEACON_DEACTIVATE, 0.5F);
        this.sound(SoundEvents.ALLAY_DEATH, 0.6F);
    }

    /** Whatever she had cast goes out with her. */
    private void dropSpells() {
        for (Entity spell : this.seraph.level().getEntities(this.seraph, this.seraph.getBoundingBox().inflate(64.0))) {
            boolean hers = spell instanceof SeraphHalo halo && halo.getOwner() == this.seraph
                    || spell instanceof SeraphSpear spear && spear.getOwner() == this.seraph
                    || spell instanceof SeraphSigil sigil && sigil.isOwnedBy(this.seraph)
                    || spell instanceof SeraphCage cage && cage.isOwnedBy(this.seraph)
                    || spell instanceof SeraphBeam beam && beam.isOwnedBy(this.seraph);
            if (spell instanceof Seraph copy && copy.isCopy() || hers) {
                spell.discard();
            }
        }
    }

    void tick() {
        ServerLevel level = (ServerLevel) this.seraph.level();
        this.ticks++;
        this.seraph.setDeltaMovement(Vec3.ZERO);
        this.seraph.clearFire();

        int step = this.ticks - RING_FROM;
        if (step >= 0 && step % RING_EVERY == 0 && step / RING_EVERY < RING) {
            this.summon(level, step / RING_EVERY);
        }
        if (this.ticks < VANISH) {
            return;
        }
        if (this.ticks == VANISH) {
            this.burst(level, this.seraph.position().add(0.0, 1.5, 0.0));
            this.height = this.clearance(level);
            this.seraph.teleportTo(this.centre.x, this.centre.y + this.height, this.centre.z);
            this.seraph.setFallState(Seraph.GONE);
        }
        if (this.ticks < APPEAR) {
            this.seraph.setInvisible(true);
            // A warning on the ground where she will land
            level.sendParticles(BLOOD, this.centre.x, this.centre.y + 0.1, this.centre.z, 6, 0.8, 0.0, 0.8, 0.0);
            return;
        }
        if (this.ticks == APPEAR) {
            this.seraph.setInvisible(false);
            this.seraph.setFallState(Seraph.PLUNGING);
            this.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.6F);
        }
        double share = (double) (this.ticks - APPEAR) / PLUNGE;
        if (share < 1.0) {
            // Faster the nearer she is
            this.seraph.setPos(this.centre.x, this.centre.y + this.height * (1.0 - share * share), this.centre.z);
            level.sendParticles(BLOOD, this.centre.x, this.seraph.getY() + 1.5, this.centre.z, 12, 0.3, 0.8, 0.3, 0.0);
            return;
        }
        this.land(level);
    }

    /** The highest she can start down from without a ceiling in the way. */
    private double clearance(ServerLevel level) {
        double clear = 0.0;
        Vec3 offset = this.centre.subtract(this.seraph.position());
        while (clear < DROP && level.noCollision(this.seraph,
                this.seraph.getBoundingBox().move(offset.add(0.0, clear + 1.0, 0.0)))) {
            clear += 1.0;
        }
        return clear;
    }

    /** One more of her on the ring, facing in with both hands raised at the middle. */
    private void summon(ServerLevel level, int index) {
        double angle = index * Math.PI * 2 / RING;
        Seraph copy = this.seraph.copy();
        Vec3 spot = this.centre;
        // Closer in where a wall stands in the way
        for (double radius = RING_RADIUS; radius >= 3.0; radius -= 1.75) {
            Vec3 at = this.centre.add(Math.cos(angle) * radius, 2.0, Math.sin(angle) * radius);
            spot = new Vec3(at.x, copy.hoverHeight(at), at.z);
            copy.setPos(spot);
            if (level.noCollision(copy)) {
                break;
            }
        }
        float yaw = (float) Math.toDegrees(Math.atan2(this.centre.z - spot.z, this.centre.x - spot.x)) - 90.0F;
        copy.moveTo(spot.x, spot.y, spot.z, yaw, 0.0F);
        copy.yBodyRot = yaw;
        copy.yHeadRot = yaw;
        copy.setAttack(Seraph.THROWING_HALO);
        level.addFreshEntity(copy);
        this.ring.add(copy);
        this.burst(level, spot.add(0.0, 1.5, 0.0));
    }

    private void land(ServerLevel level) {
        this.seraph.setPos(this.centre);
        this.seraph.finishFall();
        for (Seraph copy : this.ring) {
            if (copy.isAlive()) {
                copy.burst();
            }
        }
        this.ring.clear();

        BlockPos under = BlockPos.containing(this.centre.x, this.centre.y - 0.1, this.centre.z);
        BlockState ground = level.getBlockState(under);
        if (ground.getRenderShape() != RenderShape.INVISIBLE) {
            BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12;
                level.sendParticles(dirt, this.centre.x + Math.cos(angle) * 2.0, this.centre.y + 0.1,
                        this.centre.z + Math.sin(angle) * 2.0, 6, 0.25, 0.1, 0.25, 0.15);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, this.centre.x, this.centre.y + 0.5, this.centre.z, 4,
                0.8, 0.2, 0.8, 0.0);
        level.sendParticles(BLOOD, this.centre.x, this.centre.y + 0.6, this.centre.z, 160, 1.4, 0.5, 1.4, 0.0);
        this.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.6F);
        this.sound(SoundEvents.GHAST_SCREAM, 0.6F);
    }

    private void burst(ServerLevel level, Vec3 at) {
        level.sendParticles(SeraphHalo.LIGHT, at.x, at.y, at.z, 30, 0.4, 0.8, 0.4, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 10, 0.2, 0.5, 0.2, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, this.seraph.getSoundSource(),
                1.5F, 0.9F);
    }

    private void sound(SoundEvent sound, float pitch) {
        this.seraph.level().playSound(null, this.centre.x, this.centre.y, this.centre.z, sound,
                this.seraph.getSoundSource(), 3.0F, pitch);
    }
}
