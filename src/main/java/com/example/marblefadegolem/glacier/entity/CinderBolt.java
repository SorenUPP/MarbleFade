package com.example.marblefadegolem.glacier.entity;

import net.minecraft.world.entity.OwnableEntity;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/** Ember's thrown spear of Cinderblight. It follows its target and explodes where it lands, hurting and withering but leaving blocks alone. */
public class CinderBolt extends AbstractHurtingProjectile {
    private static final float DIRECT_DAMAGE = 10.0F;
    /** Falls to half at the edge. */
    private static final float BLAST_DAMAGE = 8.0F;
    private static final double BLAST_RADIUS = 3.0;
    /** What the spears of a player's air strike do to creatures. */
    private static final float STRIKE_DIRECT_DAMAGE = 12.0F;
    private static final float STRIKE_BLAST_DAMAGE = 8.0F;
    /** And to players, well under the boss's own. */
    private static final float STRIKE_ON_PLAYERS = 0.4F;
    /** Only for whoever the spear itself strikes. */
    private static final int BLIND_TICKS = 100;
    private static final int LIFETIME = 100;
    /** Entity id it is homing on, 0 for none. Synced so the client steers the same way. */
    private static final EntityDataAccessor<Integer> DATA_TARGET =
            SynchedEntityData.defineId(CinderBolt.class, EntityDataSerializers.INT);

    /** MarbleFade's rain spears fly twice as fast. Synced so the client flies them at the same speed. */
    private static final EntityDataAccessor<Boolean> DATA_SWIFT =
            SynchedEntityData.defineId(CinderBolt.class, EntityDataSerializers.BOOLEAN);

    /** A rain spear's landing spot, which it curves round to. Zero once it has nothing left to steer for. */
    private static final EntityDataAccessor<Vector3f> DATA_POINT =
            SynchedEntityData.defineId(CinderBolt.class, EntityDataSerializers.VECTOR3);

    /** A spear from a player's strike steers twice as hard. Synced so the client steers the same way. */
    private static final EntityDataAccessor<Boolean> DATA_KEEN =
            SynchedEntityData.defineId(CinderBolt.class, EntityDataSerializers.BOOLEAN);

    /** Server side only: whom the landing spot moves along with. */
    @Nullable
    private Entity sought;

    /** A lobbed spear, server side only: who it comes down on, and when it picks the spot. */
    @Nullable
    private Entity lobbedAt;
    private int diveAt;
    private double scatter;

    /**
     * The same on both sides, so the client's flight matches.
     */
    public CinderBolt(EntityType<? extends CinderBolt> type, Level level) {
        super(type, level);
        this.accelerationPower = 0.06;
    }

    /**
     * About a block a tick: fast, but can be dodged.
     */
    public CinderBolt(LivingEntity owner, Vec3 direction, Level level) {
        super(GlacierRegistry.CINDER_BOLT.get(), owner, direction, level);
        this.accelerationPower = 0.06;
        this.setDeltaMovement(direction.scale(1.2));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TARGET, 0);
        builder.define(DATA_SWIFT, false);
        builder.define(DATA_POINT, new Vector3f());
        builder.define(DATA_KEEN, false);
    }

    /** Turns twice as sharply onto its landing spot. */
    public void sharpen() {
        this.entityData.set(DATA_KEEN, true);
    }

    /** Sharpened, and the landing spot goes wherever the target goes until the spear is all but there. */
    public void seek(Entity target) {
        this.sharpen();
        this.sought = target;
    }

    private void follow() {
        if (this.sought != null && !this.level().isClientSide && this.sought.isAlive()
                && this.entityData.get(DATA_POINT).lengthSquared() != 0.0F) {
            this.curveTo(this.sought.getBoundingBox().getCenter());
        }
    }

    public void makeSwift() {
        this.entityData.set(DATA_SWIFT, true);
        this.setDeltaMovement(this.getDeltaMovement().scale(2.0));
    }

    /** Bends the flight round to a fixed spot: gently at first, then ever more sharply. */
    public void curveTo(Vec3 point) {
        this.entityData.set(DATA_POINT, point.toVector3f());
    }

    /**
     * Nearly there: straight in, and on into the ground without circling back.
     */
    private void curve() {
        Vector3f point = this.entityData.get(DATA_POINT);
        if (point.lengthSquared() == 0.0F) {
            return;
        }
        Vec3 to = new Vec3(point).subtract(this.position());
        Vec3 velocity = this.getDeltaMovement();
        double speed = velocity.length();
        boolean arriving = to.length() <= speed * 1.5;
        double keen = this.entityData.get(DATA_KEEN) ? 2.0 : 1.0;
        double turn = arriving ? 1.0 : Math.min(1.0, keen * (0.08 + this.tickCount * 0.05));
        this.setDeltaMovement(velocity.normalize().lerp(to.normalize(), turn).normalize().scale(speed));
        if (arriving) {
            this.entityData.set(DATA_POINT, new Vector3f());
        }
    }

    /**
     * Flies on as thrown for diveAt ticks, then turns down onto where the target is by then, or up to scatter
     * blocks to the side. It doesn't follow after that.
     */
    public void lob(Entity target, int diveAt, double scatter) {
        this.lobbedAt = target;
        this.diveAt = diveAt;
        this.scatter = scatter;
    }

    private void dive() {
        if (this.lobbedAt == null || this.tickCount < this.diveAt || this.level().isClientSide) {
            return;
        }
        double angle = this.random.nextDouble() * Math.PI * 2;
        double out = this.scatter * (0.35 + 0.65 * this.random.nextDouble());
        this.curveTo(this.lobbedAt.position().add(Math.cos(angle) * out, -0.3, Math.sin(angle) * out));
        this.lobbedAt = null;
    }

    public void setHomingTarget(Entity target) {
        this.entityData.set(DATA_TARGET, target.getId());
    }

    /** Points the flight straight at the target every tick, so it cannot be sidestepped. */
    private void home() {
        int id = this.entityData.get(DATA_TARGET);
        if (id == 0) {
            return;
        }
        Entity target = this.level().getEntity(id);
        if (target == null || !target.isAlive()) {
            return;
        }
        Vec3 wanted = target.getBoundingBox().getCenter()
                .subtract(this.position().add(0.0, this.getBbHeight() * 0.5, 0.0)).normalize();
        this.setDeltaMovement(wanted.scale(this.getDeltaMovement().length()));
    }

    /** A spear punched back by a player flies where they sent it. */
    @Override
    protected void onDeflection(@Nullable Entity deflector, boolean fromAttack) {
        super.onDeflection(deflector, fromAttack);
        this.entityData.set(DATA_TARGET, 0);
        this.entityData.set(DATA_POINT, new Vector3f());
        this.lobbedAt = null;
        this.sought = null;
    }

    /**
     * Holds the doubled speed against drag.
     */
    @Override
    public void tick() {
        if (this.entityData.get(DATA_SWIFT)) {
            this.accelerationPower = 0.12;
        }
        this.home();
        this.dive();
        this.follow();
        this.curve();
        super.tick();
        if (!this.level().isClientSide && this.tickCount > LIFETIME) {
            this.discard();
        }
    }

    /**
     * Flies past the twins, and past other spears, whose paths cross its own.
     */
    @Override
    protected boolean canHitEntity(Entity target) {
        // A spear from a player's hand can strike the twins, which their own cannot
        return super.canHitEntity(target) && !(target instanceof CinderBolt)
                && !(this.getOwner() instanceof Player wearer ? friendOf(wearer, target) : target instanceof GolemBoss);
    }

    /**
     * Step back out of the block it struck, so the blast isn't hidden inside it.
     */
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel level) {
            Entity direct = result instanceof EntityHitResult hit ? hit.getEntity() : null;
            Vec3 centre = result.getLocation().subtract(this.getDeltaMovement().normalize().scale(0.2));
            explode(level, this, this.getOwner() instanceof LivingEntity owner ? owner : null, centre, direct);
            this.discard();
        }
    }

    /** Whom a player's spears leave be: themself, their pets and team, and players they may not harm. */
    private static boolean friendOf(Player wearer, Entity other) {
        return other == wearer || other.isAlliedTo(wearer)
                || other instanceof OwnableEntity pet && wearer.getUUID().equals(pet.getOwnerUUID())
                || other instanceof Player player && !wearer.canHarmPlayer(player);
    }

    /**
     * Ember's explosion. Also what the enraged Glacier's punches end in.
     *
     * The swift spears are the rain from MarbleFade's barrage.
     * Walls give cover, except to whoever the spear struck.
     * Like an axe, but before the damage: a raised shield is knocked aside and out of use for 5
     * seconds, so it stops nothing of this hit either.
     * MarbleFade's rain blinds by blast too.
     * Whoever the spear itself strikes is blinded no matter what: shielded, still flashing from the last
     * hit, or just saved by a totem. Added after the damage, so a totem it popped can't wipe it.
     */
    static void explode(ServerLevel level, Entity source, @Nullable LivingEntity owner, Vec3 centre,
                        @Nullable Entity direct) {
        boolean rain = source instanceof CinderBolt bolt && bolt.entityData.get(DATA_SWIFT);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(centre, centre).inflate(BLAST_RADIUS),
                e -> e.isAlive() && !(owner instanceof Player wearer ? friendOf(wearer, e) : e instanceof GolemBoss))) {
            double distance = Math.sqrt(victim.getBoundingBox().distanceToSqr(centre));
            if (victim != direct && (distance > BLAST_RADIUS || Explosion.getSeenPercent(centre, victim) <= 0.0F)) {
                continue;
            }
            // Other players take no more than they would from the boss
            boolean strike = rain && owner instanceof Player && !(victim instanceof Player);
            float damage = victim == direct ? (strike ? STRIKE_DIRECT_DAMAGE : DIRECT_DAMAGE)
                    : (strike ? STRIKE_BLAST_DAMAGE : BLAST_DAMAGE) * (float) (1.0 - 0.5 * distance / BLAST_RADIUS);
            if (rain && owner instanceof Player && victim instanceof Player) {
                damage *= STRIKE_ON_PLAYERS;
            }
            if (strike) {
                // The spears land faster than the pause after a hit, which would swallow most of them
                victim.invulnerableTime = 0;
            }
            if (victim instanceof Player player && player.isUsingItem()
                    && player.getUseItem().canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
                player.disableShield();
            }
            if (victim.hurt(level.damageSources().mobProjectile(source, owner), damage)) {
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), source);
                Vec3 push = victim.position().subtract(centre).multiply(1.0, 0.0, 1.0).normalize()
                        .scale(0.6 * (1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
                victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, 0.35, push.z));
                victim.hurtMarked = true;
            }
            if (rain && victim.isAlive()) {
                cloud(victim, MobEffects.BLINDNESS, BLIND_TICKS, source);
            }
        }
        if (!rain && direct instanceof LivingEntity struck && struck.isAlive() && !(struck instanceof GolemBoss)) {
            cloud(struck, MobEffects.BLINDNESS, BLIND_TICKS, source);
        }
        blastEffect(level, centre);
    }

    /**
     * Takes away someone's sight.
     *
     * Neither milk nor a totem popped afterwards lifts it.
     */
    private static void cloud(LivingEntity victim, Holder<MobEffect> effect, int ticks, Entity source) {
        MobEffectInstance instance = new MobEffectInstance(effect, ticks);
        instance.getCures().clear();
        victim.addEffect(instance, source);
    }

    /**
     * The theme's own explosion: a cluster of crimson fireballs, a ring of flame along the ground and a
     * shower of sparks.
     *
     * A count of 0 sends one particle flying in the given direction.
     * Molten splash and sizzle.
     */
    private static void blastEffect(ServerLevel level, Vec3 centre) {
        double x = centre.x, y = centre.y + 0.4, z = centre.z;
        level.sendParticles(GlacierRegistry.CINDER_BLAST.get(), x, y + 0.4, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(GlacierRegistry.CINDER_BLAST.get(), x, y + 0.3, z, 9, 1.2, 0.6, 1.2, 0.0);
        for (int i = 0; i < 40; i++) {
            double angle = Math.PI * 2 * i / 40;
            level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, centre.y + 0.15, z,
                    0, Math.cos(angle), 0.0, Math.sin(angle), 0.4);
        }
        level.sendParticles(GlacierRegistry.CINDERBLIGHT_PARTICLE.get(), x, y, z, 80, 0.3, 0.3, 0.3, 0.3);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 25, 0.9, 0.6, 0.9, 0.04);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0F, 0.7F);
        level.playSound(null, x, y, z, SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 1.5F, 0.5F);
        level.playSound(null, x, y, z, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.HOSTILE, 2.5F, 0.7F);
        level.playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE, 1.5F, 0.6F);
        level.playSound(null, x, y, z, SoundEvents.LAVA_POP, SoundSource.HOSTILE, 3.0F, 0.6F);
    }

    @Override
    protected boolean shouldBurn() {
        return false;
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return GlacierRegistry.CINDERBLIGHT_PARTICLE.get();
    }
}
