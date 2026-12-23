package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * One stroke of his red lightning, from where it starts to where it ends: the game's own bolt, but crimson and thrown
 * any way at all. It strikes on its first tick and is gone a moment later; the client draws the forked line of it.
 */
public class ThuyLeiBolt extends Entity {
    /** Ticks it is seen for. */
    public static final int LIFE = 9;
    private static final double REACH = 1.4;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.08F, 0.12F), 1.6F);
    private static final EntityDataAccessor<Vector3f> END =
            SynchedEntityData.defineId(ThuyLeiBolt.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> WIDTH =
            SynchedEntityData.defineId(ThuyLeiBolt.class, EntityDataSerializers.FLOAT);

    @Nullable
    private Entity owner;
    private float damage;
    private int electrify;
    private boolean loud = true;

    public ThuyLeiBolt(EntityType<? extends ThuyLeiBolt> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /**
     * Throws a bolt from one point toward another. It stops at the first block in its way, so cover keeps it off. Those
     * it passes through or lands among take the harm and are left electrified for the given ticks.
     */
    public static ThuyLeiBolt strike(ServerLevel level, @Nullable Entity owner, Vec3 from, Vec3 to, float damage,
                                     int electrify, float width) {
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        Vec3 end = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? to : hit.getLocation();
        ThuyLeiBolt bolt = ThuyLeiRegistry.THUY_LEI_BOLT.get().create(level);
        bolt.setPos(from);
        bolt.owner = owner;
        bolt.damage = damage;
        bolt.electrify = electrify;
        bolt.entityData.set(END, end.subtract(from).toVector3f());
        bolt.entityData.set(WIDTH, width);
        level.addFreshEntity(bolt);
        return bolt;
    }

    /** No thunder for this one: for the many he throws into the sky at once. */
    public ThuyLeiBolt quiet() {
        this.loud = false;
        return this;
    }

    /** Where it ends, from where it starts. */
    public Vec3 reach() {
        return new Vec3(this.entityData.get(END));
    }

    public float width() {
        return this.entityData.get(WIDTH);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(END, new Vector3f());
        builder.define(WIDTH, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.tickCount == 1) {
            this.hit(level);
        }
        if (this.tickCount >= LIFE) {
            this.discard();
        }
    }

    private void hit(ServerLevel level) {
        Vec3 from = this.position();
        Vec3 end = from.add(this.reach());
        if (this.loud) {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 3.0F, 0.8F);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 4.0F,
                    1.4F + this.random.nextFloat() * 0.3F);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y + 0.2, end.z, 12, 0.8, 0.3, 0.8, 0.4);
        level.sendParticles(RED, end.x, end.y + 0.2, end.z, 20, 0.8, 0.3, 0.8, 0.05);
        if (this.damage <= 0.0F) {
            return;
        }
        AABB box = new AABB(from, end).inflate(REACH + 1.0);
        // His own never strike him or his dragon; one thrown by a player in the dragon's shape strikes anything but
        // another player
        boolean thrown = this.owner instanceof net.minecraft.world.entity.player.Player;
        var source = this.owner instanceof LivingEntity living
                ? level.damageSources().indirectMagic(this, living) : level.damageSources().magic();
        // A dragon is struck wherever its body is, through any of its parts the bolt passes, once
        java.util.Set<EnderDragon> struck = new java.util.HashSet<>();
        if (thrown) {
            for (var part : level.getEntitiesOfClass(net.minecraft.world.entity.boss.EnderDragonPart.class, box)) {
                Vec3 at = part.position().add(0.0, part.getBbHeight() * 0.5, 0.0);
                if (part.parentMob.isAlive() && distanceToSegment(at, from, end) <= REACH + part.getBbWidth() * 0.5) {
                    struck.add(part.parentMob);
                }
            }
            for (EnderDragon dragon : struck) {
                // A stream of them: each counts, not lost in the moment after the last
                dragon.invulnerableTime = 0;
                // Struck as a blow to its head, or most of it would be lost on its hide
                dragon.hurt(dragon.head, source, this.damage);
            }
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (victim == this.owner || victim instanceof EnderDragon
                    || (thrown ? victim instanceof net.minecraft.world.entity.player.Player || victim instanceof net.minecraft.world.entity.TamableAnimal tame && tame.isTame()
                    : victim instanceof ThuyLei)) {
                continue;
            }
            Vec3 at = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
            if (distanceToSegment(at, from, end) > REACH + victim.getBbWidth() * 0.5) {
                continue;
            }
            if (thrown) {
                victim.invulnerableTime = 0;
            }
            victim.hurt(source, this.damage);
            if (this.electrify > 0 && !(victim instanceof ThuyLei)) {
                victim.addEffect(new MobEffectInstance(ThuyLeiRegistry.ELECTRIFIED, this.electrify, 0));
            }
        }
    }

    private static double distanceToSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double length = ab.lengthSqr();
        double t = length < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, point.subtract(a).dot(ab) / length));
        return point.distanceTo(a.add(ab.scale(t)));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0 * 256.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
