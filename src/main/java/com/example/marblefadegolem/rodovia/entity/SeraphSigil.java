package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The circle Seraph lays under her target. It stays where it was drawn, so it can be walked out of. After four
 * seconds it goes off in a pillar of light, hurting whoever still stands in it and leaving blocks alone.
 */
public class SeraphSigil extends Entity {
    /** Ticks of charging, then of afterglow. */
    public static final int CHARGE = 80;
    public static final int UNBOUND_CHARGE = 60;
    private static final EntityDataAccessor<Integer> DATA_CHARGE =
            SynchedEntityData.defineId(SeraphSigil.class, EntityDataSerializers.INT);
    public static final int FADE = 14;
    public static final double RADIUS = 14.0;
    private static final float DAMAGE = 14.0F;
    /** How far above the circle the light still burns. */
    private static final double HEIGHT = 6.0;

    /** Server side only. */
    private LivingEntity owner;

    public SeraphSigil(EntityType<? extends SeraphSigil> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SeraphSigil(LivingEntity owner, Vec3 at, int charge, Level level) {
        this(RodoviaRegistry.SERAPH_SIGIL.get(), level);
        this.owner = owner;
        this.setPos(at);
        this.entityData.set(DATA_CHARGE, charge);
    }

    /** Ticks it charges before going off. */
    public int charge() {
        return this.entityData.get(DATA_CHARGE);
    }

    boolean isOwnedBy(Entity entity) {
        return this.owner == entity;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.motes();
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        if (this.tickCount < this.charge()) {
            // It goes out with her: a slain Seraph detonates nothing
            if (this.owner == null || !this.owner.isAlive()) {
                this.discard();
            } else if (this.tickCount % 10 == 1) {
                // Rising chimes count it down
                float pitch = 0.7F + 1.3F * this.tickCount / this.charge();
                level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(),
                        SoundSource.HOSTILE, 2.0F, pitch);
                level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.HOSTILE, 1.5F, pitch);
            }
        } else if (this.tickCount == this.charge()) {
            this.detonate(level);
        } else if (this.tickCount > this.charge() + FADE) {
            this.discard();
        }
    }

    /** Sparks lifting off the circle, thicker as the charge builds. */
    private void motes() {
        if (this.tickCount >= this.charge()) {
            return;
        }
        for (int i = 0; i < 8 + this.tickCount / 3; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double out = RADIUS * (this.random.nextInt(3) == 0 ? this.random.nextDouble() : 1.0);
            this.level().addParticle(SeraphHalo.LIGHT, this.getX() + Math.cos(angle) * out, this.getY() + 0.1,
                    this.getZ() + Math.sin(angle) * out, 0.0, 0.0, 0.0);
            if (i % 3 == 0) {
                this.level().addParticle(ParticleTypes.END_ROD, this.getX() + Math.cos(angle) * out,
                        this.getY() + 0.1, this.getZ() + Math.sin(angle) * out, 0.0, 0.08, 0.0);
            }
        }
    }

    private void detonate(ServerLevel level) {
        Vec3 centre = this.position().add(0.0, 0.5, 0.0);
        AABB reach = new AABB(centre, centre).inflate(RADIUS, 0.0, RADIUS).expandTowards(0.0, HEIGHT, 0.0)
                .expandTowards(0.0, -4.0, 0.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, reach,
                e -> e.isAlive() && e != this.owner)) {
            double across = Mth.length(victim.getX() - this.getX(), victim.getZ() - this.getZ());
            if (across > RADIUS + victim.getBbWidth() * 0.5 || Explosion.getSeenPercent(centre, victim) <= 0.0F) {
                continue;
            }
            if (victim.hurt(level.damageSources().mobProjectile(this, this.owner), DAMAGE)) {
                victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.5, 0.0));
                victim.hurtMarked = true;
            }
        }
        this.blastEffect(level);
    }

    private void blastEffect(ServerLevel level) {
        double x = this.getX(), y = this.getY(), z = this.getZ();
        double spread = RADIUS * 0.45;
        level.sendParticles(ParticleTypes.FLASH, x, y + 1.0, z, 12, spread, 0.5, spread, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y + 1.0, z, 6, spread, 0.3, spread, 0.0);
        level.sendParticles(SeraphHalo.LIGHT, x, y + 2.0, z, 900, spread, 1.8, spread, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, x, y + 0.3, z, 300, spread, 0.2, spread, 0.3);
        for (int i = 0; i < 96; i++) {
            double angle = Math.PI * 2 * i / 96;
            // A count of 0 sends one particle flying in the given direction
            level.sendParticles(ParticleTypes.END_ROD, x, y + 0.2, z, 0, Math.cos(angle), 0.0, Math.sin(angle), 1.4);
            // and a column of light all along the rim
            level.sendParticles(ParticleTypes.END_ROD, x + Math.cos(angle) * RADIUS, y + 0.2,
                    z + Math.sin(angle) * RADIUS, 0, 0.0, 1.0, 0.0, 0.5);
        }
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0F, 1.1F);
        level.playSound(null, x, y, z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.5F, 1.5F);
        level.playSound(null, x, y, z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.0F, 1.8F);
        for (float pitch : new float[] {1.0F, 1.26F, 1.498F, 2.0F}) {
            level.playSound(null, x, y, z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.HOSTILE, 2.0F, pitch);
        }
    }

    /** Big enough that it is still drawn when only its rim or its pillar is in view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(RADIUS, 24.0, RADIUS);
    }

    /** A half-charged circle is not worth keeping across a reload. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CHARGE, CHARGE);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
