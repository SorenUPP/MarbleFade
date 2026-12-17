package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A pool of blood lying on the ground where one of Anastasia's blows landed. Only to be seen: it harms nothing. */
public class SeraphBlood extends Entity {
    public static final int LIFETIME = 240;
    /** How far below the blow it looks for ground to lie on. */
    private static final double REACH = 3.0;
    private static final EntityDataAccessor<Float> DATA_SIZE =
            SynchedEntityData.defineId(SeraphBlood.class, EntityDataSerializers.FLOAT);

    public SeraphBlood(EntityType<? extends SeraphBlood> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Spills a pool this many blocks across on the ground at or just under a spot. None if there is no ground. */
    static void spill(Level level, Vec3 at, float size, Entity from) {
        BlockHitResult ground = level.clip(new ClipContext(at.add(0.0, 0.5, 0.0), at.add(0.0, -REACH, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from));
        if (ground.getType() == HitResult.Type.MISS) {
            return;
        }
        SeraphBlood pool = new SeraphBlood(RodoviaRegistry.SERAPH_BLOOD.get(), level);
        pool.setPos(ground.getLocation());
        pool.entityData.set(DATA_SIZE, size);
        level.addFreshEntity(pool);
    }

    public float size() {
        return this.entityData.get(DATA_SIZE);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.tickCount > LIFETIME) {
            this.discard();
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SIZE, 1.0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
