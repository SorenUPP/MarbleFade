package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import org.joml.Vector3f;

/**
 * What holds someone still in the air for his eyes to burn. It carries them up, hangs there while the two rays gather,
 * then fires and bursts. Unseen itself: the client draws the rays from his eyes to it.
 */
public class ThuyLeiSnare extends Entity {
    /** Ticks to carry them up, the tick the rays strike, the tick it bursts and the tick it is gone. */
    public static final int RISE = 16;
    public static final int FIRE = RISE + 100;
    public static final int BURST = FIRE + 6;
    public static final int END = BURST + 12;
    private static final double HEIGHT = 8.0;
    private static final float HIT = 1.5F;
    private static final double BLAST = 4.0;
    private static final byte IMPACT_EVENT = 100;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.85F, 0.05F, 0.06F), 1.4F);
    private static final EntityDataAccessor<Integer> OWNER =
            SynchedEntityData.defineId(ThuyLeiSnare.class, EntityDataSerializers.INT);

    private Vec3 from = Vec3.ZERO;
    private double rise;
    private LivingEntity victim;
    /** On the client, ticks since it burst. */
    private int impactTicks = 1000;

    public ThuyLeiSnare(EntityType<? extends ThuyLeiSnare> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Server side, once it is in the world: take hold of them. */
    void seize(ThuyLei owner, LivingEntity victim) {
        this.entityData.set(OWNER, owner.getId());
        this.victim = victim;
        this.from = victim.position();
        this.setPos(this.from);
        // Short of any ceiling there is
        Vec3 top = this.from.add(0.0, HEIGHT + victim.getBbHeight(), 0.0);
        HitResult roof = this.level().clip(new ClipContext(this.from.add(0.0, 0.5, 0.0), top,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
        this.rise = roof.getType() == HitResult.Type.MISS ? HEIGHT
                : Math.max(0.0, roof.getLocation().y - this.from.y - victim.getBbHeight() - 0.2);
    }

    private void mount() {
        if (!this.victim.startRiding(this, true)) {
            this.discard();
            return;
        }
        this.victim.addEffect(new MobEffectInstance(ThuyLeiRegistry.LAUNCHED, END + 40, 0, false, false, false));
        Reaction.tell(this.victim, Reaction.LAUNCHED);
        Reaction.tell(this.victim, Reaction.SUSPENDED);
    }

    public Entity owner() {
        return this.level().getEntity(this.entityData.get(OWNER));
    }

    public float impactTicks(float partialTick) {
        return this.impactTicks + partialTick;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == IMPACT_EVENT) {
            this.impactTicks = 0;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.impactTicks = Math.min(this.impactTicks + 1, 1000);
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (!(this.owner() instanceof ThuyLei boss && boss.isAlive()) || this.victim == null || this.tickCount >= END
                || this.tickCount <= BURST && (!this.victim.isAlive() || this.victim.level() != level)) {
            this.discard();
            return;
        }
        if (this.tickCount == 1) {
            this.mount();
        } else if (this.tickCount <= BURST && this.victim.getVehicle() != this) {
            this.discard();
            return;
        }
        if (this.tickCount <= RISE) {
            double left = 1.0 - (double) this.tickCount / RISE;
            this.setPos(this.from.add(0.0, this.rise * (1.0 - left * left * left), 0.0));
        }
        if (this.tickCount < FIRE) {
            this.gather(level, boss);
        } else if (this.tickCount == FIRE) {
            this.sound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 1.3F);
            this.sound(SoundEvents.TRIDENT_THUNDER.value(), 2.0F, 1.4F);
        } else if (this.tickCount == BURST) {
            this.burst(level, boss);
        }
    }

    /** Sparks drawn in to his face and about the one held, and a tone that climbs. */
    private void gather(ServerLevel level, ThuyLei boss) {
        float charge = (float) this.tickCount / FIRE;
        Vec3 face = boss.getEyePosition().add(boss.getViewVector(1.0F).scale(0.6));
        for (int i = 0; i < 1 + (int) (charge * 4); i++) {
            Vec3 off = new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian())
                    .normalize().scale(1.6);
            // With no count, the spread is taken as the way it flies
            level.sendParticles(ParticleTypes.FLAME, face.x + off.x, face.y + off.y, face.z + off.z, 0, -off.x,
                    -off.y, -off.z, 0.09);
        }
        double turn = this.tickCount * 0.35;
        double wide = 1.4 - charge;
        for (int i = 0; i < 3; i++) {
            double angle = turn + i * Math.PI * 2.0 / 3.0;
            level.sendParticles(RED, this.getX() + Math.cos(angle) * wide, this.getY() + 0.9,
                    this.getZ() + Math.sin(angle) * wide, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (this.tickCount % 20 == 1) {
            this.sound(SoundEvents.BEACON_POWER_SELECT, 2.0F, 0.5F + charge);
            this.sound(SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.8F + charge * 0.6F);
        }
        if (this.tickCount == FIRE - 30) {
            this.sound(SoundEvents.WARDEN_SONIC_CHARGE, 3.0F, 1.0F);
        }
    }

    /** Lets them go, hurts them and everyone close by, and throws them clear. Breaks nothing. */
    private void burst(ServerLevel level, ThuyLei boss) {
        LivingEntity held = this.victim;
        Vec3 at = held.position();
        held.stopRiding();
        if (held instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetPassengersPacket(this));
        }
        held.teleportTo(at.x, at.y, at.z);
        held.fallDistance = 0.0F;
        // Short, so that it is over soon after they are down
        held.removeEffect(ThuyLeiRegistry.LAUNCHED);
        held.addEffect(new MobEffectInstance(ThuyLeiRegistry.LAUNCHED, 30, 0, false, false, false));
        Reaction.tell(held, Reaction.LAUNCHED);
        Reaction.tell(held, Reaction.SLAMMED);
        float damage = (float) boss.getAttributeValue(Attributes.ATTACK_DAMAGE) * HIT;
        this.hurt(boss, held, damage);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, held.getBoundingBox().inflate(BLAST),
                other -> other != held && other != boss && other.isAlive() && !other.isPassenger()
                        && other instanceof Player)) {
            this.hurt(boss, near, damage * 0.5F);
        }
        Vec3 away = at.subtract(boss.position()).multiply(1.0, 0.0, 1.0);
        away = away.lengthSqr() > 1.0E-4 ? away.normalize() : new Vec3(0.0, 0.0, 1.0);
        held.setDeltaMovement(away.x * 0.7, -0.5, away.z * 0.7);
        held.hurtMarked = true;

        double y = at.y + 0.9;
        level.broadcastEntityEvent(this, IMPACT_EVENT);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, y, at.z, 2, 0.6, 0.4, 0.6, 0.0);
        level.sendParticles(ParticleTypes.FLASH, at.x, y, at.z, 2, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.FLAME, at.x, y, at.z, 140, 0.1, 0.1, 0.1, 0.45);
        level.sendParticles(ParticleTypes.LAVA, at.x, y, at.z, 30, 0.8, 0.8, 0.8, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, y, at.z, 80, 0.3, 0.3, 0.3, 0.18);
        level.sendParticles(RED, at.x, y, at.z, 120, 1.6, 1.6, 1.6, 0.0);
        this.sound(SoundEvents.GENERIC_EXPLODE.value(), 3.0F, 0.6F);
        this.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2.0F, 0.8F);
    }

    private void hurt(ThuyLei boss, LivingEntity who, float damage) {
        who.invulnerableTime = 0;
        who.hurt(boss.damageSources().mobAttack(boss), damage);
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), sound, this.getSoundSource(), volume,
                pitch);
    }

    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction move) {
        move.accept(rider, this.getX(), this.getY(), this.getZ());
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    /** No getting down of one's own accord. */
    public static void keep(EntityMountEvent event) {
        if (event.isDismounting() && !event.getLevel().isClientSide
                && event.getEntityBeingMounted() instanceof ThuyLeiSnare snare && !snare.isRemoved()
                && snare.tickCount < BURST && event.getEntityMounting() instanceof Player player && player.isAlive()
                && player.isShiftKeyDown()) {
            event.setCanceled(true);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
