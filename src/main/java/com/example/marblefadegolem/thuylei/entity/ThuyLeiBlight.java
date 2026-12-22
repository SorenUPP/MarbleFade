package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * Half of the arena corrupted by the dragon's breath. Marked first by a flickering outline, then spreading out from the
 * middle as the breath sweeps over it, then holding for twenty seconds before it fades: whoever stands on it is
 * corrupted, burned by it every second, and red lightning keeps striking it. Unseen itself: the client draws it.
 */
public class ThuyLeiBlight extends Entity {
    /** Ticks it is only marked, spreads, holds and fades. */
    public static final int WARN = 30;
    public static final int GROW = 50;
    public static final int HOLD = 400;
    public static final int FADE = 20;
    public static final int LIFE = WARN + GROW + HOLD + FADE;
    /** How long the curse on the whole arena holds, longer than the breath on half of it. */
    public static final int WHOLE_HOLD = 600;
    /** How far above and below its floor it reaches. */
    private static final double DEPTH = 10.0;
    private static final DustColorTransitionOptions ROT = new DustColorTransitionOptions(
            new Vector3f(0.75F, 0.04F, 0.1F), new Vector3f(0.05F, 0.0F, 0.02F), 1.6F);
    private static final EntityDataAccessor<Float> ANGLE =
            SynchedEntityData.defineId(ThuyLeiBlight.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(ThuyLeiBlight.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> WHOLE =
            SynchedEntityData.defineId(ThuyLeiBlight.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private Entity owner;

    public ThuyLeiBlight(EntityType<? extends ThuyLeiBlight> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Lays it on the half of the arena round the given middle that lies the given way from it. */
    public static ThuyLeiBlight spawn(ServerLevel level, Entity owner, Vec3 centre, Vec3 toward, double radius) {
        ThuyLeiBlight blight = ThuyLeiRegistry.THUY_LEI_BLIGHT.get().create(level);
        blight.setPos(centre);
        blight.owner = owner;
        blight.entityData.set(ANGLE, (float) Math.atan2(toward.z, toward.x));
        blight.entityData.set(RADIUS, (float) radius);
        level.addFreshEntity(blight);
        return blight;
    }

    /** Lays it on the whole of the arena round the given middle, spreading out every way at once. */
    public static ThuyLeiBlight spawnWhole(ServerLevel level, Entity owner, Vec3 centre, Vec3 toward, double radius) {
        ThuyLeiBlight blight = ThuyLeiRegistry.THUY_LEI_BLIGHT.get().create(level);
        blight.setPos(centre);
        blight.owner = owner;
        blight.entityData.set(ANGLE, (float) Math.atan2(toward.z, toward.x));
        blight.entityData.set(RADIUS, (float) radius);
        blight.entityData.set(WHOLE, true);
        level.addFreshEntity(blight);
        return blight;
    }

    /** Whether it lies on the whole arena rather than half of it. */
    public boolean whole() {
        return this.entityData.get(WHOLE);
    }

    /** How long it lasts, all told. */
    public int life() {
        return this.whole() ? WARN + GROW + WHOLE_HOLD + FADE : LIFE;
    }

    public float angle() {
        return this.entityData.get(ANGLE);
    }

    public float radius() {
        return this.entityData.get(RADIUS);
    }

    public Vec3 toward() {
        return new Vec3(Mth.cos(this.angle()), 0.0, Mth.sin(this.angle()));
    }

    /** How far it has spread, from nothing to the whole half. */
    public float spread(float partialTick) {
        return Mth.clamp((this.tickCount + partialTick - WARN) / GROW, 0.0F, 1.0F);
    }

    /** How strongly it holds: full until it starts to fade. */
    public float strength(float partialTick) {
        return Mth.clamp((this.life() - this.tickCount - partialTick) / FADE, 0.0F, 1.0F);
    }

    /** Whether a point stands on the corrupted half as far as it has spread. */
    public boolean covers(Vec3 point) {
        Vec3 off = point.subtract(this.position());
        if (Math.abs(off.y) > DEPTH) {
            return false;
        }
        Vec3 flat = new Vec3(off.x, 0.0, off.z);
        return (this.whole() || flat.dot(this.toward()) > -1.0) && flat.length() <= this.radius() * this.spread(0.0F);
    }

    /** A point somewhere on the half it has spread over, on the ground. */
    private Vec3 somewhere() {
        double side = (this.random.nextDouble() - 0.5) * (this.whole() ? Math.PI * 2.0 : Math.PI);
        double reach = Math.sqrt(this.random.nextDouble()) * this.radius() * this.spread(0.0F);
        double angle = this.angle() + side;
        double x = this.getX() + Math.cos(angle) * reach;
        double z = this.getZ() + Math.sin(angle) * reach;
        double y = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        if (Math.abs(y - this.getY()) > DEPTH) {
            y = this.getY();
        }
        return new Vec3(x, y, z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ANGLE, 0.0F);
        builder.define(RADIUS, 40.0F);
        builder.define(WHOLE, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.tickCount < WARN) {
            return;
        }
        if (this.level().isClientSide) {
            this.rot();
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        if (this.tickCount >= this.life()) {
            this.discard();
            return;
        }
        boolean burns = this.tickCount % 20 == 0;
        for (Player player : level.players()) {
            // Those who have taken the dragon's shape are its own, and it does them no harm
            if (player.isSpectator() || !player.isAlive() || !this.covers(player.position())
                    || TruePotential.shifted(player)) {
                continue;
            }
            if (this.tickCount % 10 == 0) {
                player.addEffect(new MobEffectInstance(ThuyLeiRegistry.CORRUPTED, 30, 0, false, true, true));
            }
            if (burns) {
                var source = this.owner instanceof net.minecraft.world.entity.LivingEntity living
                        ? level.damageSources().indirectMagic(this, living) : level.damageSources().magic();
                player.hurt(source, 2.0F);
            }
        }
        // Red lightning keeps striking it as long as it holds
        if (this.tickCount > WARN + GROW / 2 && this.tickCount < this.life() - FADE
                && this.tickCount % (this.whole() ? 7 : 12) == 0) {
            Vec3 at = this.somewhere();
            ThuyLeiBolt.strike(level, this.owner, at.add(this.random.nextDouble() * 6.0 - 3.0, 40.0,
                    this.random.nextDouble() * 6.0 - 3.0), at.subtract(0.0, 1.0, 0.0), 4.0F, 40, 1.3F);
        }
    }

    /** Client side: the corrupted ground smoulders, crimson rotting to black, smoke and sparks rising off it. */
    private void rot() {
        float strength = this.strength(0.0F);
        int count = (int) ((this.whole() ? 24 : 14) * strength * Math.max(0.2F, this.spread(0.0F)));
        for (int i = 0; i < count; i++) {
            Vec3 at = this.somewhere();
            int kind = this.random.nextInt(10);
            if (kind < 6) {
                this.level().addParticle(ROT, at.x, at.y + 0.2, at.z, 0.0, 0.05, 0.0);
            } else if (kind < 8) {
                this.level().addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.2, at.z, 0.0, 0.04, 0.0);
            } else if (kind < 9) {
                this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z,
                        this.random.nextGaussian() * 0.2, 0.2, this.random.nextGaussian() * 0.2);
            } else {
                this.level().addParticle(ParticleTypes.SMALL_FLAME, at.x, at.y + 0.2, at.z, 0.0, 0.03, 0.0);
            }
        }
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
