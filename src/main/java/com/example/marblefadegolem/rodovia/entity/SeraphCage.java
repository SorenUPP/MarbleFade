package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A thicket of lasers Seraph closes round her target: a wide, lopsided tangle of beams at every slant. At first it is
 * only faint threads that keep with them; then it locks where it is and the beams burn. There is a pocket exactly
 * where the target stood, so keeping still is safe. A beam is not to be walked through: it hurts and throws back
 * whoever touches it. It harms no blocks.
 */
public class SeraphCage extends Entity {
    /** Ticks of warning, of burning, and of dying away. */
    public static final int WARNING = 25;
    public static final int BURNING = 100;
    public static final int FADE = 10;
    /**
     * The fallen one's red cage burns in waves, each a new tangle. Between them nothing burns for three seconds,
     * and the next tangle hangs there as harmless threads.
     */
    public static final int WAVE = 40;
    public static final int WAVES = 3;
    public static final int SHIFT = 60;
    public static final int RED_BURNING = WAVES * WAVE + (WAVES - 1) * SHIFT;
    private static final EntityDataAccessor<Boolean> DATA_RED =
            SynchedEntityData.defineId(SeraphCage.class, EntityDataSerializers.BOOLEAN);
    private static final float DAMAGE = 4.0F;
    /** How far the tangle reaches each way from its middle: further on some sides than others. */
    private static final double WEST = 7.0, EAST = 11.0, NORTH = 12.0, SOUTH = 8.0, TOP = 11.0;
    /** Loose beams, and the slanted bars that stand close round the pocket. */
    private static final int LOOSE = 170;
    private static final int BARS = 11;
    private static final double THROW_BACK = 0.35;

    /** How far from the middle the bars stand, how high the beams overhead run, and the shape of this tangle. */
    private static final EntityDataAccessor<Float> DATA_GAP =
            SynchedEntityData.defineId(SeraphCage.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROOF =
            SynchedEntityData.defineId(SeraphCage.class, EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Integer> DATA_SEED =
            SynchedEntityData.defineId(SeraphCage.class, EntityDataSerializers.INT);

    /** One laser, from one end to the other, measured from the middle of the cage's floor. */
    public record Beam(Vec3 from, Vec3 to) {
    }

    /** Server side only. */
    private LivingEntity owner;
    private Entity target;
    private List<Beam> beams;
    private int built;
    /** Where each one inside was last clear of every beam. */
    private final Map<Integer, Vec3> clear = new HashMap<>();

    public SeraphCage(EntityType<? extends SeraphCage> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SeraphCage(LivingEntity owner, Entity target, Level level) {
        this(RodoviaRegistry.SERAPH_CAGE.get(), level);
        this.owner = owner;
        this.target = target;
        this.setPos(target.position());
        // Room for them, however big they are
        this.entityData.set(DATA_GAP, target.getBbWidth() * 0.5F + 0.6F);
        this.entityData.set(DATA_ROOF, target.getBbHeight() + 0.6F);
        this.entityData.set(DATA_SEED, this.random.nextInt());
    }

    void redden() {
        this.entityData.set(DATA_RED, true);
    }

    public boolean isRed() {
        return this.entityData.get(DATA_RED);
    }

    public int burning() {
        return this.isRed() ? RED_BURNING : BURNING;
    }

    /** Which tangle is up, counting from none. The threads between waves are already the next one. */
    private int wave() {
        return this.isRed() ? Math.max(0, Math.min(WAVES - 1, (this.tickCount - WARNING + SHIFT) / (WAVE + SHIFT))) : 0;
    }

    /** Between one tangle and the next, while the new one is still only threads. */
    public boolean isShifting() {
        int since = this.tickCount - WARNING;
        return this.isRed() && since >= 0 && since < RED_BURNING && since % (WAVE + SHIFT) >= WAVE;
    }

    /** Every tangle keeps the same pocket clear, so whoever holds still stays safe through all of them. */
    public List<Beam> beams() {
        if (this.beams == null || this.built != this.wave()) {
            this.built = this.wave();
            this.beams = build(this.entityData.get(DATA_GAP), this.entityData.get(DATA_ROOF),
                    this.entityData.get(DATA_SEED) + this.built * 31337);
        }
        return this.beams;
    }

    /** The same from the same numbers, so both sides of the game agree. */
    static List<Beam> build(double gap, double roof, int seed) {
        Random random = new Random(seed);
        List<Beam> built = new ArrayList<>();
        // Slanted bars close round the pocket, too near each other to slip between. Each leans along the circle, so
        // none of them ever leans into it.
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < BARS; i++) {
            double angle = turn + Math.PI * 2 * i / BARS;
            Vec3 middle = new Vec3(Math.cos(angle) * gap, roof * 0.5, Math.sin(angle) * gap);
            double lean = (random.nextBoolean() ? 1 : -1) * (0.12 + random.nextDouble() * 0.3);
            Vec3 way = new Vec3(-Math.sin(angle) * lean, 1.0, Math.cos(angle) * lean);
            double up = roof * 0.5 + 0.5 + random.nextDouble() * 3.0;
            built.add(new Beam(middle.subtract(way.scale(roof * 0.5)), middle.add(way.scale(up))));
        }
        // Across the pocket overhead, so there is no jumping either
        for (int i = 0; i < 3; i++) {
            double angle = turn + Math.PI * i / 3 + random.nextDouble() * 0.5;
            Vec3 out = new Vec3(Math.cos(angle) * (gap + 1.5), 0.0, Math.sin(angle) * (gap + 1.5));
            double height = roof + random.nextDouble() * 0.3;
            built.add(new Beam(out.add(0.0, height, 0.0), out.scale(-1.0).add(0.0, height + 0.15, 0.0)));
        }
        double half = gap - 0.6 + 0.35;
        AABB pocket = new AABB(-half, -1.0, -half, half, roof - 0.3, half);
        while (built.size() < BARS + 3 + LOOSE) {
            // A point anywhere in the tangle, thickest low down, and a slant through it
            Vec3 at = new Vec3(-WEST + random.nextDouble() * (WEST + EAST),
                    random.nextDouble() * random.nextDouble() * TOP,
                    -NORTH + random.nextDouble() * (NORTH + SOUTH));
            Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).normalize();
            Vec3 from = inside(at, way.scale(-(2.0 + random.nextDouble() * 6.0)));
            Vec3 to = inside(at, way.scale(2.0 + random.nextDouble() * 6.0));
            if (!pocket.contains(from) && !pocket.contains(to) && pocket.clip(from, to).isEmpty()) {
                built.add(new Beam(from, to));
            }
        }
        return built;
    }

    /** As far from here as asked, or less: never below the floor or past the sides. */
    private static Vec3 inside(Vec3 at, Vec3 reach) {
        double share = Math.min(1.0, Math.min(limit(at.x, reach.x, -WEST, EAST),
                Math.min(limit(at.y, reach.y, 0.0, TOP), limit(at.z, reach.z, -NORTH, SOUTH))));
        return at.add(reach.scale(share));
    }

    private static double limit(double at, double reach, double low, double high) {
        return reach > 0.0 ? (high - at) / reach : reach < 0.0 ? (low - at) / reach : 1.0;
    }

    /** Whether a body, placed from the middle of the floor, is in a beam. */
    static boolean touches(List<Beam> beams, AABB body) {
        AABB near = body.inflate(0.05);
        for (Beam beam : beams) {
            if (near.contains(beam.from()) || near.contains(beam.to()) || near.clip(beam.from(), beam.to()).isPresent()) {
                return true;
            }
        }
        return false;
    }

    boolean isOwnedBy(Entity entity) {
        return this.owner == entity;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (DATA_GAP.equals(data) || DATA_ROOF.equals(data) || DATA_SEED.equals(data)) {
            this.beams = null;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.owner == null || !this.owner.isAlive() || this.tickCount > WARNING + this.burning() + FADE) {
            this.discard();
            return;
        }
        if (this.tickCount < WARNING) {
            if (this.target != null && this.target.isAlive()) {
                this.setPos(this.target.position());
            }
            return;
        }
        if (this.tickCount == WARNING) {
            this.lock();
        }
        if (this.tickCount < WARNING + this.burning()) {
            int since = this.tickCount - WARNING;
            if (this.isRed() && since > 0 && since % (WAVE + SHIFT) == 0) {
                this.sound(SoundEvents.BEACON_POWER_SELECT, 2.5F, 1.4F);
            } else if (this.isRed() && since % (WAVE + SHIFT) == WAVE) {
                this.sound(SoundEvents.BEACON_DEACTIVATE, 2.0F, 1.8F);
            }
            if (this.isShifting()) {
                // They are free to move, so where they last stood no longer counts
                this.clear.clear();
            } else {
                this.burn();
            }
            if (this.tickCount % 20 == 0) {
                this.sound(SoundEvents.BEACON_AMBIENT, 2.0F, 1.8F);
            }
        } else if (this.tickCount == WARNING + this.burning()) {
            this.sound(SoundEvents.BEACON_DEACTIVATE, 2.0F, 1.8F);
        }
    }

    /** Settles round where the target is now, on the ground beneath them. */
    private void lock() {
        if (this.target != null && this.target.isAlive()) {
            Vec3 feet = this.target.position();
            HitResult ground = this.level().clip(new ClipContext(feet.add(0.0, 0.5, 0.0), feet.add(0.0, -6.0, 0.0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this.target));
            this.setPos(ground.getType() == HitResult.Type.MISS ? feet : ground.getLocation());
        }
        this.sound(SoundEvents.BEACON_POWER_SELECT, 2.5F, 2.0F);
        this.sound(SoundEvents.TRIDENT_THUNDER.value(), 0.7F, 2.0F);
    }

    private void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private void burn() {
        for (LivingEntity victim : this.level().getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBoxForCulling(), e -> e.isAlive() && e != this.owner)) {
            if (!touches(this.beams(), victim.getBoundingBox().move(this.position().reverse()))) {
                this.clear.put(victim.getId(), victim.position());
                continue;
            }
            victim.hurt(this.damageSources().indirectMagic(this, this.owner), DAMAGE);
            // Thrown back to where they were last clear, so there is no walking on through
            Vec3 safe = this.clear.get(victim.getId());
            Vec3 back = (safe != null ? safe : this.position()).subtract(victim.position()).multiply(1.0, 0.0, 1.0);
            if (back.lengthSqr() > 1.0E-4) {
                Vec3 shove = back.normalize().scale(THROW_BACK);
                victim.setDeltaMovement(shove.x, Math.min(0.0, victim.getDeltaMovement().y), shove.z);
                victim.hurtMarked = true;
            }
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return new AABB(this.getX() - WEST, this.getY(), this.getZ() - NORTH,
                this.getX() + EAST, this.getY() + TOP, this.getZ() + SOUTH);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_GAP, 0.9F);
        builder.define(DATA_ROOF, 2.4F);
        builder.define(DATA_SEED, 0);
        builder.define(DATA_RED, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
