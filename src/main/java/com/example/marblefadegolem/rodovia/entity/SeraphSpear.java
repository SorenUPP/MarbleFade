package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.ItemParticleOption;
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
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * One of Seraph's halo spears. It takes shape hanging in the air, then launches and chases its target, turning only
 * so fast, so it can still be dodged. It bursts on whatever it meets, or when its time runs out. The burst hurts and
 * lifts off the ground, but leaves blocks alone.
 */
public class SeraphSpear extends Projectile {
    private static final float DAMAGE = 6.0F;
    /** One thrown from her blade stuns and lifts for this long instead. */
    private static final int STUN_TICKS = 100;
    /** Thrown from her blade by someone else. Server side only. */
    private boolean fromBlade;
    private static final double BLAST_RADIUS = 2.5;
    /** How long whoever it hurts floats upward. */
    private static final int LIFT_TICKS = 40;
    /** Ticks of flight before it bursts anyway. */
    private static final int FLIGHT = 90;
    private static final double START_SPEED = 0.25;
    private static final double TOP_SPEED = 0.75;
    /** How much of the way it swings toward the target each tick. */
    private static final double TURN = 0.11;

    private static final EntityDataAccessor<Integer> DATA_TARGET =
            SynchedEntityData.defineId(SeraphSpear.class, EntityDataSerializers.INT);
    /** Ticks it hangs before launching. */
    private static final EntityDataAccessor<Integer> DATA_DELAY =
            SynchedEntityData.defineId(SeraphSpear.class, EntityDataSerializers.INT);
    /** Which way it points while it hangs, and sets off. */
    private static final EntityDataAccessor<Vector3f> DATA_FACING =
            SynchedEntityData.defineId(SeraphSpear.class, EntityDataSerializers.VECTOR3);

    public SeraphSpear(EntityType<? extends SeraphSpear> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public SeraphSpear(LivingEntity owner, Vec3 at, Vec3 facing, Entity target, int delay, Level level) {
        this(RodoviaRegistry.SERAPH_SPEAR.get(), level);
        this.setOwner(owner);
        this.setPos(at);
        this.entityData.set(DATA_TARGET, target.getId());
        this.entityData.set(DATA_DELAY, delay);
        this.entityData.set(DATA_FACING, facing.normalize().toVector3f());
    }

    /** A spear called by whoever carries her blade. It spares their friends, and stuns what it strikes. */
    public static SeraphSpear fromBlade(LivingEntity owner, Vec3 at, Vec3 facing, Entity target, int delay, Level level) {
        SeraphSpear spear = new SeraphSpear(owner, at, facing, target, delay, level);
        spear.fromBlade = true;
        return spear;
    }

    /** Whom the blade's spears pass by: the bearer, their side, their animals, and stands. */
    public static boolean isFriend(LivingEntity owner, Entity other) {
        return other == owner || other instanceof ArmorStand || owner.isAlliedTo(other)
                || other instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())
                || owner instanceof Player player && other instanceof Player victim && !player.canHarmPlayer(victim);
    }

    private boolean spares(Entity other) {
        return this.fromBlade && this.getOwner() instanceof LivingEntity owner && isFriend(owner, other);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_TARGET, 0);
        builder.define(DATA_DELAY, 0);
        builder.define(DATA_FACING, new Vector3f(0.0F, 1.0F, 0.0F));
    }

    /** How far it has taken shape, 0 to 1. */
    public float formed(float partialTick) {
        return Math.min(1.0F, (this.tickCount + partialTick) / 10.0F);
    }

    /** Which way the point faces. */
    public Vec3 facing() {
        Vec3 motion = this.getDeltaMovement();
        return motion.lengthSqr() > 1.0E-4 ? motion.normalize() : new Vec3(this.entityData.get(DATA_FACING));
    }

    @Override
    public void tick() {
        super.tick();
        int flown = this.tickCount - this.entityData.get(DATA_DELAY);
        if (flown < 0) {
            this.sparkle(1);
            return;
        }
        Vec3 motion = this.getDeltaMovement();
        if (flown == 0 || motion.lengthSqr() < 1.0E-4) {
            motion = new Vec3(this.entityData.get(DATA_FACING)).scale(START_SPEED);
            if (!this.level().isClientSide && flown == 0) {
                this.playSound(SoundEvents.TRIDENT_THROW.value(), 1.5F, 1.4F);
                this.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5F, 1.8F);
            }
        }
        Entity target = this.level().getEntity(this.entityData.get(DATA_TARGET));
        Vec3 way = motion.normalize();
        if (target != null && target.isAlive()) {
            Vec3 wanted = target.getBoundingBox().getCenter()
                    .subtract(this.getBoundingBox().getCenter()).normalize();
            // It comes round harder the longer it has flown, so it cannot circle for ever
            way = way.lerp(wanted, Math.min(0.35, TURN + flown * 0.002)).normalize();
        }
        this.setDeltaMovement(way.scale(Math.min(TOP_SPEED, motion.length() + 0.03)));

        if (!this.level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                this.burst(hit.getLocation());
                return;
            }
            if (flown > FLIGHT) {
                this.burst(this.getBoundingBox().getCenter());
                return;
            }
        }
        this.setPos(this.position().add(this.getDeltaMovement()));
        this.sparkle(3);
    }

    private void sparkle(int count) {
        if (!this.level().isClientSide) {
            return;
        }
        Vec3 middle = this.getBoundingBox().getCenter();
        for (int i = 0; i < count; i++) {
            Vec3 at = middle.subtract(this.facing().scale(0.4 + i * 0.3));
            this.level().addParticle(SeraphHalo.LIGHT, at.x + this.random.nextGaussian() * 0.08,
                    at.y + this.random.nextGaussian() * 0.08, at.z + this.random.nextGaussian() * 0.08, 0.0, 0.0, 0.0);
        }
        if (this.random.nextInt(3) == 0) {
            this.level().addParticle(ParticleTypes.END_ROD, middle.x, middle.y, middle.z,
                    this.random.nextGaussian() * 0.03, this.random.nextGaussian() * 0.03,
                    this.random.nextGaussian() * 0.03);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target != this.getOwner() && !(target instanceof SeraphSpear)
                && !this.spares(target);
    }

    /** The explosion: damage that walls give cover from, and light, but no broken or burning blocks. */
    private void burst(Vec3 at) {
        ServerLevel level = (ServerLevel) this.level();
        LivingEntity owner = this.getOwner() instanceof LivingEntity living ? living : null;
        // Step back out of whatever it struck, so the blast is not hidden inside it
        Vec3 centre = at.subtract(this.getDeltaMovement().normalize().scale(0.3));
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(centre, centre).inflate(BLAST_RADIUS), e -> e.isAlive() && e != owner && !this.spares(e))) {
            double distance = Math.sqrt(victim.getBoundingBox().distanceToSqr(centre));
            if (distance > BLAST_RADIUS || Explosion.getSeenPercent(centre, victim) <= 0.0F) {
                continue;
            }
            // Falls to half at the edge
            float damage = DAMAGE * (float) (1.0 - 0.5 * distance / BLAST_RADIUS);
            // Each spear of a volley counts, however close together they land
            victim.invulnerableTime = 0;
            if (victim.hurt(level.damageSources().mobProjectile(this, owner), damage)) {
                victim.addEffect(new MobEffectInstance(MobEffects.LEVITATION, this.fromBlade ? STUN_TICKS : LIFT_TICKS), this);
                if (this.fromBlade) {
                    victim.addEffect(new MobEffectInstance(RodoviaRegistry.STUNNED, STUN_TICKS), this);
                }
                victim.knockback(0.5, centre.x - victim.getX(), centre.z - victim.getZ());
                victim.hurtMarked = true;
            }
        }
        this.blastEffect(level, centre);
        this.discard();
    }

    private void blastEffect(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, 0.6, 0.6, 0.6, 0.0);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(SeraphHalo.LIGHT, at.x, at.y, at.z, 60, 0.9, 0.9, 0.9, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 30, 0.1, 0.1, 0.1, 0.22);
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24;
            // A count of 0 sends one particle flying in the given direction
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 0, Math.cos(angle), 0.0, Math.sin(angle),
                    0.3);
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.FEATHER)),
                at.x, at.y, at.z, 10, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F, 1.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.5F, 2.0F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.0F, 0.8F);
    }

    /** A spear mid-fight is not worth keeping across a reload. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }
}
