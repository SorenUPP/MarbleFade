package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A straight ray of light from Seraph's hands. A thread of it follows the target, then holds still for a moment, then
 * the beam fires along that line: light damage, and whoever it catches floats. It stops at blocks and breaks none.
 * The fallen one's is red: it cuts deeper, lifts no one, and leaves blood where it strikes. A pillar is one standing
 * straight up out of the ground, aimed at nothing: broader, harder, and it tosses rather than lifts.
 */
public class SeraphBeam extends Entity {
    /** Ticks the thread follows, when it fires, and how long the beam stays. */
    public static final int LOCK = 7;
    public static final int FIRE = 12;
    public static final int FADE = 8;
    private static final double LENGTH = 32.0;
    private static final float DAMAGE = 2.0F;
    private static final int LIFT_TICKS = 60;
    private static final float RED_DAMAGE = 4.0F;
    private static final float PILLAR_DAMAGE = 6.0F;
    private static final EntityDataAccessor<Boolean> DATA_PILLAR =
            SynchedEntityData.defineId(SeraphBeam.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_RED =
            SynchedEntityData.defineId(SeraphBeam.class, EntityDataSerializers.BOOLEAN);

    /** Where it ends, measured from where it starts. */
    private static final EntityDataAccessor<Vector3f> DATA_END =
            SynchedEntityData.defineId(SeraphBeam.class, EntityDataSerializers.VECTOR3);

    /** Server side only. */
    private LivingEntity owner;
    private Entity target;

    public SeraphBeam(EntityType<? extends SeraphBeam> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SeraphBeam(LivingEntity owner, Vec3 from, Entity target, Level level) {
        this(RodoviaRegistry.SERAPH_BEAM.get(), level);
        this.owner = owner;
        this.target = target;
        this.setPos(from);
        this.aim();
    }

    static SeraphBeam pillar(LivingEntity owner, Vec3 foot, double height, Level level) {
        SeraphBeam pillar = new SeraphBeam(RodoviaRegistry.SERAPH_BEAM.get(), level);
        pillar.owner = owner;
        pillar.setPos(foot);
        pillar.entityData.set(DATA_PILLAR, true);
        pillar.entityData.set(DATA_END, new Vector3f(0.0F, (float) height, 0.0F));
        return pillar;
    }

    public boolean isPillar() {
        return this.entityData.get(DATA_PILLAR);
    }

    void redden() {
        this.entityData.set(DATA_RED, true);
    }

    public boolean isRed() {
        return this.entityData.get(DATA_RED);
    }

    public Vec3 end() {
        return new Vec3(this.entityData.get(DATA_END));
    }

    /** Points through the target's middle, as far as the first block in the way. */
    private void aim() {
        if (this.target == null || !this.target.isAlive()) {
            return;
        }
        Vec3 way = this.target.getBoundingBox().getCenter().subtract(this.position()).normalize();
        Vec3 far = this.position().add(way.scale(LENGTH));
        Vec3 stop = this.level().clip(new ClipContext(this.position(), far, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getLocation();
        this.entityData.set(DATA_END, stop.subtract(this.position()).toVector3f());
    }

    boolean isOwnedBy(Entity entity) {
        return this.owner == entity;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.owner == null || !this.owner.isAlive() || this.tickCount > FIRE + FADE) {
            this.discard();
            return;
        }
        if (this.tickCount < LOCK) {
            this.aim();
        } else if (this.tickCount == FIRE) {
            this.fire((ServerLevel) this.level());
        }
    }

    private void fire(ServerLevel level) {
        Vec3 from = this.position();
        Vec3 to = from.add(this.end());
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1.0),
                e -> e.isAlive() && !(e instanceof Seraph))) {
            AABB body = victim.getBoundingBox().inflate(0.3);
            if (!body.contains(from) && body.clip(from, to).isEmpty()) {
                continue;
            }
            if (this.isPillar()) {
                if (victim.hurt(level.damageSources().indirectMagic(this, this.owner), PILLAR_DAMAGE)) {
                    victim.push(0.0, 0.5, 0.0);
                    victim.hurtMarked = true;
                }
            } else if (victim.hurt(level.damageSources().indirectMagic(this, this.owner),
                    this.isRed() ? RED_DAMAGE : DAMAGE) && !this.isRed()) {
                victim.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LIFT_TICKS), this);
            }
        }
        if (this.isPillar()) {
            // Many go off together, so each is quiet and light on particles; the sound is made once for the row
            level.sendParticles(ParticleTypes.EXPLOSION, from.x, from.y + 0.4, from.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(SeraphHalo.LIGHT, from.x, from.y + 2.0, from.z, 12, 0.2, 1.6, 0.2, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, from.x, from.y + 0.5, from.z, 3, 0.1, 0.3, 0.1, 0.12);
            return;
        }
        if (this.isRed()) {
            DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.6F, 0.02F, 0.04F), 1.5F);
            int length = (int) this.end().length();
            for (int i = 1; i <= length; i++) {
                Vec3 at = from.lerp(to, (double) i / Math.max(1, length));
                level.sendParticles(blood, at.x, at.y, at.z, 3, 0.15, 0.15, 0.15, 0.0);
            }
            SeraphBlood.spill(level, to, 2.5F, this);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE,
                    1.5F, 1.6F);
            return;
        }
        level.sendParticles(ParticleTypes.FLASH, to.x, to.y, to.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, to.x, to.y, to.z, 20, 0.1, 0.1, 0.1, 0.15);
        int steps = (int) this.end().length();
        for (int i = 1; i < steps; i++) {
            Vec3 at = from.lerp(to, (double) i / steps);
            level.sendParticles(SeraphHalo.LIGHT, at.x, at.y, at.z, 3, 0.15, 0.15, 0.15, 0.0);
        }
        level.playSound(null, from.x, from.y, from.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE,
                2.5F, 2.0F);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.HOSTILE,
                2.5F, 2.0F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().expandTowards(this.end()).inflate(1.0);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_END, new Vector3f());
        builder.define(DATA_RED, false);
        builder.define(DATA_PILLAR, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
