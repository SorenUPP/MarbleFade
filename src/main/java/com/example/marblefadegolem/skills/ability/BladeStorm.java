package com.example.marblefadegolem.skills.ability;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Blade Bending: a prison of blades, copies of the caster's sword, about a foe struck back by the caster's palm. Where
 * the foe comes down a ring of blades falls from the sky and is driven into the ground round it, bars it cannot pass,
 * and whatever else stands within is caged with it, while the foes about it are dragged in against the bars. Rings of
 * blades are called up inside, wheeling round the foe, lifting it off its feet; they close in, tremble, and at the end
 * the bars and rings plunge into it together and burst, the shards flying on into every foe near.
 */
public class BladeStorm extends Entity {
    /** When the prison settles where its foe has come down, in ticks from when it is called. */
    public static final int ANCHOR = 8;
    /** How many bars the prison has, how long apart they fall, and how long each takes to come down. */
    public static final int BARS = 12;
    public static final float BAR_STEP = 0.6F;
    public static final float BAR_FALL = 3.0F;
    /** How many rings of blades there are inside, one over another, how many blades in each, and when they come. */
    public static final int RINGS = 3;
    public static final int PER_RING = 6;
    public static final int RINGS_FROM = 12;
    /** When the blades plunge in, and when they burst, in ticks from when they are called. */
    public static final int PLUNGE = 36;
    public static final int BURST = 40;
    /** How many foes about it the shards fly on into, one every two ticks, and how far they reach. */
    public static final int SEEKERS = 6;
    private static final double SEEK = 8.0;
    /** How long the last of the shards are left to fly before it is gone. */
    private static final int GONE = BURST + SEEKERS * 2 + 4;
    /** How hard the burst hits its foe, on top of the caster's own attack, and how far round it others are caught. */
    private static final float DAMAGE = 8.0F;
    private static final double SPLASH = 3.0;
    /** How far round the prison foes are dragged in against its bars. */
    private static final double DRAG = 5.0;
    /** The most health a foe may have to be lifted off its feet, and to be held in the prison at all. */
    private static final float BINDS = 100.0F;
    public static final float BOSS = 300.0F;
    /** How high the caged foe is lifted. */
    private static final double LIFT = 0.6;

    private static final EntityDataAccessor<Integer> TARGET =
            SynchedEntityData.defineId(BladeStorm.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> WEAPON =
            SynchedEntityData.defineId(BladeStorm.class, EntityDataSerializers.ITEM_STACK);
    /** The prison's reach, fixed when it settles, and the foes the shards fly on to, as their ids. */
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(BladeStorm.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> SEEKING =
            SynchedEntityData.defineId(BladeStorm.class, EntityDataSerializers.STRING);

    @Nullable
    private UUID owner;
    /** On the server: where the prison settled, and the foes the shards will fly to, in turn. */
    @Nullable
    private Vec3 bound;
    private final List<LivingEntity> seekers = new ArrayList<>();

    public BladeStorm(EntityType<? extends BladeStorm> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public BladeStorm(Level level, Player owner, LivingEntity target, ItemStack weapon) {
        this(Abilities.BLADE_STORM.get(), level);
        this.owner = owner.getUUID();
        this.entityData.set(TARGET, target.getId());
        this.entityData.set(WEAPON, weapon.isEmpty() ? new ItemStack(Items.IRON_SWORD) : weapon);
        this.setPos(target.getX(), target.getY(), target.getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(TARGET, -1);
        builder.define(WEAPON, new ItemStack(Items.IRON_SWORD));
        builder.define(RADIUS, 1.6F);
        builder.define(SEEKING, "");
    }

    /** The blade the prison is made of. */
    public ItemStack weapon() {
        return this.entityData.get(WEAPON);
    }

    @Nullable
    public LivingEntity target() {
        return this.level().getEntity(this.entityData.get(TARGET)) instanceof LivingEntity living ? living : null;
    }

    /** How tall the rings stand: as tall as its foe. */
    public float height() {
        LivingEntity target = this.target();
        return target == null ? 1.8F : Math.max(0.8F, target.getBbHeight());
    }

    /** How wide the rings start: wider round wide foes. */
    public float width() {
        LivingEntity target = this.target();
        return target == null ? 0.6F : target.getBbWidth();
    }

    /** How far from its middle the prison's bars stand. */
    public float radius() {
        return this.entityData.get(RADIUS);
    }

    /** The foes the shards fly on to after the burst, in turn; null where one is no longer in sight. */
    public List<Entity> seeking() {
        String ids = this.entityData.get(SEEKING);
        List<Entity> found = new ArrayList<>();
        if (!ids.isEmpty()) {
            for (String id : ids.split(",")) {
                found.add(this.level().getEntity(Integer.parseInt(id)));
            }
        }
        return found;
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity target = this.target();
        if (target != null && this.tickCount < ANCHOR) {
            // Following the foe as it is thrown back, till it comes down
            this.setPos(target.getX(), target.getY(), target.getZ());
        }
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.tickCount > BURST) {
            this.seek(level);
            if (this.tickCount >= GONE) {
                this.discard();
            }
            return;
        }
        if (target == null || (!target.isAlive() && this.tickCount < PLUNGE)) {
            // Its foe gone before the end: the blades fall apart
            this.shatter(level);
            this.discard();
            return;
        }
        if (this.tickCount == ANCHOR) {
            this.settle(target);
        }
        if (this.bound != null) {
            this.cage(level, target);
        }
        this.sounds(level);
        if (this.tickCount == BURST) {
            this.burst(level, target);
        }
    }

    private void sounds(ServerLevel level) {
        if (this.tickCount == 1) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_RETURN,
                    SoundSource.PLAYERS, 1.0F, 0.8F);
        }
        // Each bar driven into the ground in turn
        float bars = this.tickCount - ANCHOR - BAR_FALL;
        if (bars >= 0.0F && bars < BARS * BAR_STEP && this.tickCount % 2 == 0) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_HIT_GROUND,
                    SoundSource.PLAYERS, 0.8F, 0.9F + bars * 0.06F);
        }
        if (this.tickCount == ANCHOR + (int) (BAR_FALL + BARS * BAR_STEP) + 1) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS,
                    1.0F, 0.5F);
        }
        if (this.tickCount >= RINGS_FROM && this.tickCount % 6 == 0 && this.tickCount < PLUNGE) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.5F, 1.4F + this.tickCount * 0.015F);
        }
        if (this.tickCount == PLUNGE) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THROW.value(),
                    SoundSource.PLAYERS, 1.0F, 0.6F);
        }
    }

    @Nullable
    private Player owner(ServerLevel level) {
        return this.owner != null && level.getPlayerByUUID(this.owner) instanceof Player player ? player : null;
    }

    private boolean foe(Entity entity, @Nullable Player owner) {
        return entity instanceof LivingEntity living && living.isAlive() && entity != owner && !entity.isSpectator()
                && !(entity instanceof ArmorStand)
                && !(entity instanceof OwnableEntity pet && owner != null && pet.getOwner() == owner);
    }

    /** The prison settled where its foe has come down, as wide as the foe needs. */
    private void settle(LivingEntity target) {
        this.bound = target.position();
        this.setPos(this.bound.x, this.bound.y, this.bound.z);
        this.entityData.set(RADIUS, Math.max(1.6F, target.getBbWidth() * 0.5F + 1.1F));
        if (target.getMaxHealth() <= BINDS) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BURST - ANCHOR + 4, 9, false, false));
        }
    }

    /**
     * The prison holding: its foe lifted off its feet, unless it is too great; all within it kept inside its bars,
     * unless they are greater still; and the foes about it dragged in against the bars.
     */
    private void cage(ServerLevel level, LivingEntity target) {
        Vec3 middle = this.bound;
        float radius = this.radius();
        Player owner = this.owner(level);
        boolean lifted = target.getMaxHealth() <= BINDS;
        if (lifted && this.tickCount < PLUNGE) {
            float k = Math.min(1.0F, (this.tickCount - ANCHOR) / 12.0F);
            Vec3 aim = middle.add(0.0, LIFT * k * k * (3.0F - 2.0F * k), 0.0);
            target.setDeltaMovement(aim.subtract(target.position()).scale(0.4).add(0.0, 0.08, 0.0));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
        }
        boolean closed = this.tickCount >= ANCHOR + BAR_FALL;
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(radius + DRAG, 3.0, radius + DRAG), entity -> this.foe(entity, owner))) {
            if (near.getMaxHealth() > BOSS || (near == target && lifted)) {
                continue;
            }
            Vec3 off = near.position().subtract(middle);
            double gap = Math.sqrt(off.x * off.x + off.z * off.z);
            Vec3 out = gap > 1.0E-3 ? new Vec3(off.x / gap, 0.0, off.z / gap) : Vec3.ZERO;
            double inner = radius - near.getBbWidth() * 0.5 - 0.15;
            double outer = radius + near.getBbWidth() * 0.5 + 0.25;
            boolean inside = near == target || gap < radius;
            if (inside) {
                if (closed && gap > inner) {
                    // Against the bars from within: thrown back off them
                    Vec3 motion = near.getDeltaMovement();
                    double along = motion.x * out.x + motion.z * out.z;
                    near.setDeltaMovement(motion.subtract(out.scale(Math.max(0.0, along) + 0.12)));
                    near.hurtMarked = true;
                    this.clash(level, middle.add(out.scale(radius)).add(0.0, near.getBbHeight() * 0.5, 0.0));
                }
            } else if (gap > outer + 0.2 && gap < radius + DRAG && this.tickCount < PLUNGE) {
                // Dragged in toward the bars
                near.setDeltaMovement(near.getDeltaMovement().multiply(0.5, 1.0, 0.5).add(out.scale(-0.14)));
                near.hurtMarked = true;
                if (this.tickCount % 4 == 0) {
                    for (int i = 1; i < 6; i++) {
                        Vec3 at = near.position().add(0.0, near.getBbHeight() * 0.5, 0.0)
                                .add(out.scale(-(gap - outer) * i / 6.0));
                        level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.0);
                    }
                }
            } else if (gap <= outer + 0.2 && closed) {
                // Pinned against the bars from without
                Vec3 motion = near.getDeltaMovement();
                double along = motion.x * out.x + motion.z * out.z;
                near.setDeltaMovement(motion.subtract(out.scale(Math.min(0.0, along) - 0.06)));
                near.hurtMarked = true;
            }
        }
    }

    /** Sparks where something strikes the bars. */
    private void clash(ServerLevel level, Vec3 at) {
        if (this.tickCount % 3 == 0) {
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.1, 0.2, 0.1, 0.2);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.5F, 1.4F);
        }
    }

    private void burst(ServerLevel level, LivingEntity target) {
        Player player = this.owner(level);
        float attack = player != null ? (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) : 4.0F;
        float damage = (DAMAGE + attack * 1.5F) * Abilities.flowPower(player);
        DamageSource source = player != null ? this.damageSources().playerAttack(player) : this.damageSources().magic();
        Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        target.invulnerableTime = 0;
        target.hurt(source, damage);
        if (target.getMaxHealth() <= BINDS) {
            target.setDeltaMovement(0.0, 0.55, 0.0);
            target.hurtMarked = true;
        }
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(SPLASH),
                entity -> entity != target && this.foe(entity, player))) {
            near.invulnerableTime = 0;
            near.hurt(source, damage * 0.4F);
            Vec3 away = near.position().subtract(target.position());
            if (away.lengthSqr() > 1.0E-4) {
                away = away.normalize();
                near.knockback(0.6, -away.x, -away.z);
            }
        }
        // The nearest foes about it, that the shards fly on to
        level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(SEEK),
                        entity -> entity != target && this.foe(entity, player) && entity.distanceTo(target) <= SEEK)
                .stream().sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(target))).limit(SEEKERS)
                .forEach(this.seekers::add);
        this.entityData.set(SEEKING, this.seekers.stream().map(entity -> String.valueOf(entity.getId()))
                .collect(Collectors.joining(",")));
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 2, 0.3, 0.3, 0.3, 0.0);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 8, 0.8, 0.8, 0.8, 0.0);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 40, 0.5, 0.7, 0.5, 0.8);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 40, 0.5, 0.7, 0.5, 0.8);
        this.shatter(level);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 1.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.7F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.0F, 0.5F);
    }

    /** A shard from the burst striking the next foe about it, one every two ticks, as it arrives. */
    private void seek(ServerLevel level) {
        int n = this.tickCount - BURST - 1;
        if (n % 2 != 1 || n / 2 >= this.seekers.size()) {
            return;
        }
        LivingEntity near = this.seekers.get(n / 2);
        if (!near.isAlive()) {
            return;
        }
        Player owner = this.owner(level);
        float attack = owner != null ? (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) : 4.0F;
        DamageSource source = owner != null ? this.damageSources().playerAttack(owner) : this.damageSources().magic();
        Vec3 from = this.position().add(0.0, this.height() * 0.5, 0.0);
        Vec3 to = near.position().add(0.0, near.getBbHeight() * 0.5, 0.0);
        near.invulnerableTime = 0;
        if (near.hurt(source, (DAMAGE + attack * 1.5F) * 0.45F * Abilities.flowPower(owner))) {
            Vec3 away = to.subtract(from);
            if (away.lengthSqr() > 1.0E-4) {
                away = away.normalize();
                near.knockback(0.5, -away.x, -away.z);
            }
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, this.weapon()), to.x, to.y, to.z, 10, 0.15,
                0.2, 0.15, 0.15);
        level.sendParticles(ParticleTypes.CRIT, to.x, to.y, to.z, 8, 0.2, 0.3, 0.2, 0.3);
        level.playSound(null, to.x, to.y, to.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.8F, 1.3F + n * 0.05F);
    }

    /** Shards of the blades thrown every way. */
    private void shatter(ServerLevel level) {
        Vec3 at = this.position().add(0.0, this.height() * 0.5, 0.0);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, this.weapon()), at.x, at.y, at.z, 50, 0.6, 0.6,
                0.6, 0.3);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0 * 96.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
