package com.example.marblefadegolem.spiderqueen.entity;

import com.example.marblefadegolem.spiderqueen.registry.SpiderQueenRegistry;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A clot of web flying straight. It wraps whoever it hits and leaves blocks as they were. */
public class WebShot extends Projectile {
    static final double SPEED = 1.3;
    private static final float DAMAGE = 4.0F;
    private static final int LIFETIME = 40;

    public WebShot(EntityType<? extends WebShot> type, Level level) {
        super(type, level);
    }

    WebShot(LivingEntity owner, Vec3 from, Vec3 direction) {
        this(SpiderQueenRegistry.WEB_SHOT.get(), owner.level());
        this.setOwner(owner);
        this.setPos(from);
        this.setDeltaMovement(direction.scale(SPEED));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                this.hitTargetOrDeflectSelf(hit);
            }
            if (this.tickCount > LIFETIME) {
                this.discard();
            }
        }
        if (!this.isRemoved()) {
            this.setPos(this.position().add(this.getDeltaMovement()));
            if (this.level().isClientSide) {
                this.level().addParticle(ParticleTypes.WHITE_ASH, this.getX(), this.getY() + 0.25, this.getZ(),
                        0.0, 0.0, 0.0);
            }
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !(target instanceof Spiderling) && !(target instanceof SpiderQueen);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity owner = this.getOwner();
        // A raised shield turns it aside
        if (result.getEntity() instanceof LivingEntity target && target.hurt(
                this.damageSources().mobProjectile(this, owner instanceof LivingEntity living ? living : null), DAMAGE)
                && target.isAlive()) {
            WebWrap.wrap(target);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel level) {
            Vec3 at = result.getLocation();
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.COBWEB)),
                    at.x, at.y, at.z, 16, 0.25, 0.25, 0.25, 0.08);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.COBWEB_BREAK, SoundSource.HOSTILE, 1.5F, 0.8F);
            this.discard();
        }
    }
}
