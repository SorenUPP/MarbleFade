package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Seraph's basic attack: a ring of yellow light thrown flat at its target. It leaves blocks alone. */
public class SeraphHalo extends AbstractHurtingProjectile {
    /** The dust of her magic. */
    static final DustParticleOptions LIGHT = new DustParticleOptions(new Vector3f(1.0F, 0.84F, 0.25F), 1.0F);
    private static final float DAMAGE = 8.0F;
    private static final int LIFETIME = 60;
    /** Holds it at about 0.85 blocks a tick against drag. */
    private static final double PUSH = 0.045;

    /** A following one hits softer, as there are four of them and none can be dodged. */
    private static final float FOLLOWING_DAMAGE = 3.0F;
    private static final int FOLLOWING_LIFETIME = 120;
    /** Entity id it is following, 0 for none. Synced so the client steers the same way. */
    private static final EntityDataAccessor<Integer> DATA_TARGET =
            SynchedEntityData.defineId(SeraphHalo.class, EntityDataSerializers.INT);

    public SeraphHalo(EntityType<? extends SeraphHalo> type, Level level) {
        super(type, level);
        this.accelerationPower = PUSH;
    }

    /** Thrown from a spot, along a direction of length 1. */
    public SeraphHalo(LivingEntity owner, Vec3 from, Vec3 direction, Level level) {
        super(RodoviaRegistry.SERAPH_HALO.get(), from.x, from.y, from.z, direction, level);
        this.setOwner(owner);
        this.accelerationPower = PUSH;
        this.setDeltaMovement(direction.scale(0.85));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TARGET, 0);
    }

    void follow(Entity target) {
        this.entityData.set(DATA_TARGET, target.getId());
    }

    private void steer() {
        int id = this.entityData.get(DATA_TARGET);
        if (id == 0) {
            return;
        }
        Entity target = this.level().getEntity(id);
        if (target != null && target.isAlive()) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(this.getBoundingBox().getCenter());
            Vec3 motion = this.getDeltaMovement();
            // A wide curve at first, then dead on: it cannot be sidestepped or outrun
            double turn = to.length() < 3.0 ? 1.0 : Math.min(1.0, 0.08 + this.tickCount * 0.07);
            this.setDeltaMovement(motion.normalize().lerp(to.normalize(), turn).normalize().scale(motion.length()));
        }
    }

    @Override
    public void tick() {
        this.steer();
        super.tick();
        if (this.level().isClientSide) {
            // Enchanting symbols drawn in from round it: the last three numbers are where each starts, from there
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(ParticleTypes.ENCHANT, this.getX(), this.getY() + this.getBbHeight() * 0.5,
                        this.getZ(), this.random.nextGaussian() * 0.6, this.random.nextGaussian() * 0.6,
                        this.random.nextGaussian() * 0.6);
            }
        } else if (this.tickCount > (this.entityData.get(DATA_TARGET) == 0 ? LIFETIME : FOLLOWING_LIFETIME)) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !(target instanceof SeraphHalo);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel level) {
            burst(level, result.getLocation(), this.getDeltaMovement().normalize());
            this.discard();
        }
    }

    /**
     * Where it lands: a flash, a halo of light opening out across its path, a column of sparks rising, white
     * feathers shaken loose, and a high chord.
     */
    private static void burst(ServerLevel level, Vec3 at, Vec3 flight) {
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        // Two directions square to the flight, to lay the ring in
        Vec3 across = flight.cross(Math.abs(flight.y) < 0.99 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0))
                .normalize();
        Vec3 up = across.cross(flight);
        for (int i = 0; i < 32; i++) {
            double angle = Math.PI * 2 * i / 32;
            Vec3 out = across.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            // A count of 0 sends one particle flying in the given direction
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 0, out.x, out.y, out.z, 0.22);
            level.sendParticles(LIGHT, at.x + out.x, at.y + out.y, at.z + out.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        for (int i = 0; i < 12; i++) {
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + i * 0.2, at.z, 1, 0.08, 0.05, 0.08, 0.02);
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.FEATHER)),
                at.x, at.y + 0.3, at.z, 14, 0.4, 0.4, 0.4, 0.07);
        for (float pitch : new float[] {1.26F, 1.587F, 2.0F}) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.HOSTILE,
                    1.5F, pitch);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.0F, 2.0F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 2.0F, 1.6F);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!this.level().isClientSide) {
            LivingEntity owner = this.getOwner() instanceof LivingEntity living ? living : null;
            boolean paired = this.entityData.get(DATA_TARGET) != 0;
            if (paired) {
                // Each of the four counts, though they land together
                result.getEntity().invulnerableTime = 0;
            }
            result.getEntity().hurt(this.damageSources().mobProjectile(this, owner),
                    paired ? FOLLOWING_DAMAGE : DAMAGE);
        }
    }

    @Override
    protected boolean shouldBurn() {
        return false;
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return LIGHT;
    }
}
