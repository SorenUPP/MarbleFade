package com.example.marblefadegolem.skills.ability;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Returning Blade: a spinning copy of the caster's sword, hurled out after a foe. It cuts through everything on its way,
 * grinds where it stops, pulling the foes about into it, and flies back to the caster's hand, cutting again on the way,
 * the foe it was thrown at hooked on it and dragged back too.
 */
public class ThrownBlade extends Entity {
    /** Ticks it flies out, and grinds where it stops; after them it comes back. */
    public static final int OUT = 10;
    public static final int GRIND = 8;
    /** The most ticks it may fly before it is gone, caught or not. */
    private static final int LIFE = 70;
    /** How heavy a foe may be to be dragged back with it. */
    private static final float HOOKS = 120.0F;

    private static final EntityDataAccessor<ItemStack> WEAPON =
            SynchedEntityData.defineId(ThrownBlade.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> OWNER =
            SynchedEntityData.defineId(ThrownBlade.class, EntityDataSerializers.INT);

    @Nullable
    private UUID owner;
    private int target = -1;
    private Vec3 from = Vec3.ZERO;
    private Vec3 way = new Vec3(0.0, 0.0, 1.0);
    private Vec3 stop = Vec3.ZERO;
    private int flow = 1;
    private double speed;
    private boolean hooked;
    private final Set<Integer> cutOut = new HashSet<>();
    private final Set<Integer> cutBack = new HashSet<>();
    /** On the client: where it has been the last few ticks, newest first, for its trail. */
    public final Deque<Vec3> trail = new ArrayDeque<>();

    public ThrownBlade(EntityType<? extends ThrownBlade> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ThrownBlade(Level level, ServerPlayer owner, @Nullable LivingEntity target, Vec3 way, ItemStack weapon,
                       int flow) {
        this(Abilities.THROWN_BLADE.get(), level);
        this.owner = owner.getUUID();
        this.target = target == null ? -1 : target.getId();
        this.way = way;
        this.flow = flow;
        this.entityData.set(WEAPON, weapon.isEmpty() ? new ItemStack(Items.IRON_SWORD) : weapon);
        this.entityData.set(OWNER, owner.getId());
        this.from = owner.position().add(0.0, 1.1, 0.0).add(way.scale(0.8));
        this.setPos(this.from);
        this.stop = this.reach(level, owner, target);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WEAPON, new ItemStack(Items.IRON_SWORD));
        builder.define(OWNER, -1);
    }

    public ItemStack weapon() {
        return this.entityData.get(WEAPON);
    }

    /** The one who threw it, on either side. */
    @Nullable
    public Entity thrower() {
        return this.level().getEntity(this.entityData.get(OWNER));
    }

    /** Where it flies out to: its foe's middle, or as far as it reaches ahead, short of a wall. */
    private Vec3 reach(Level level, ServerPlayer owner, @Nullable LivingEntity target) {
        Vec3 end = target != null ? target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
                : this.from.add(this.way.scale(Techniques.THROW_RANGE * 0.75)).add(0.0, owner.getLookAngle().y * 6.0, 0.0);
        HitResult hit = level.clip(new ClipContext(this.from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                owner));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().subtract(this.way.scale(0.4));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.trail.addFirst(this.position());
            while (this.trail.size() > 7) {
                this.trail.removeLast();
            }
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        ServerPlayer owner = this.owner == null ? null
                : level.getPlayerByUUID(this.owner) instanceof ServerPlayer player ? player : null;
        if (owner == null || !owner.isAlive() || owner.level() != level || this.tickCount > LIFE) {
            this.discard();
            return;
        }
        LivingEntity target = level.getEntity(this.target) instanceof LivingEntity living && living.isAlive()
                ? living : null;
        Vec3 before = this.position();
        int t = this.tickCount;
        if (t <= OUT) {
            // Out after the foe, wherever it goes, slowing as it nears
            if (target != null) {
                this.stop = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
            }
            float k = t / (float) OUT;
            this.setPos(this.from.lerp(this.stop, 1.0 - (1.0 - k) * (1.0 - k)));
            this.cut(level, owner, before, this.position(), this.cutOut, 1.2F, false);
        } else if (t <= OUT + GRIND) {
            // Grinding where it stopped, the foes about it pulled into its edge
            if (target != null && target.distanceToSqr(this.position()) < 9.0) {
                this.setPos(target.position().add(0.0, target.getBbHeight() * 0.5, 0.0));
            }
            this.grind(level, owner, t);
        } else {
            // Back to the hand, faster and faster
            if (t == OUT + GRIND + 1) {
                this.hooked = target != null && target.getMaxHealth() <= HOOKS
                        && target.distanceToSqr(this.position()) < 6.25;
                this.speed = 0.5;
                this.sound(level, SoundEvents.TRIDENT_RETURN, 1.0F, 1.2F);
            }
            this.speed = Math.min(2.4, this.speed * 1.28);
            Vec3 hand = owner.position().add(0.0, 1.1, 0.0);
            Vec3 to = hand.subtract(before);
            double distance = to.length();
            if (distance <= Math.max(1.2, this.speed)) {
                this.caught(level, owner, target);
                return;
            }
            this.setPos(before.add(to.scale(this.speed / distance)));
            this.cut(level, owner, before, this.position(), this.cutBack, 1.0F, true);
            if (this.hooked && target != null) {
                if (hand.distanceTo(this.position()) > 3.2) {
                    // Hooked on the blade and dragged along behind it
                    Vec3 behind = this.position().subtract(to.normalize().scale(target.getBbWidth() * 0.5 + 0.5))
                            .subtract(0.0, target.getBbHeight() * 0.5, 0.0);
                    Vec3 pull = behind.subtract(target.position());
                    target.setDeltaMovement(pull.scale(0.8).add(0.0, 0.06, 0.0));
                    target.fallDistance = 0.0F;
                    target.hurtMarked = true;
                } else {
                    // Let go, flung the rest of the way to land at the caster's feet
                    Vec3 rest = Abilities.flat(owner.position().subtract(target.position()));
                    double gap = rest.length() - target.getBbWidth() * 0.5 - 2.2;
                    Vec3 fling = gap > 0.0 && rest.lengthSqr() > 1.0E-4
                            ? rest.normalize().scale(Math.min(1.2, gap / 6.0)) : Vec3.ZERO;
                    target.setDeltaMovement(fling.add(0.0, 0.35, 0.0));
                    target.hurtMarked = true;
                    this.hooked = false;
                }
            }
        }
        if (t % 3 == 0) {
            this.sound(level, SoundEvents.PLAYER_ATTACK_SWEEP, 0.45F, 1.6F + level.random.nextFloat() * 0.3F);
        }
        Vec3 at = this.position();
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 2, 0.25, 0.05, 0.25, 0.02);
    }

    /** Cuts every foe the blade passed through between two points, each once on each way. */
    private void cut(ServerLevel level, ServerPlayer owner, Vec3 a, Vec3 b, Set<Integer> done, float power,
                     boolean back) {
        AABB sweep = new AABB(a, b).inflate(1.0);
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, sweep,
                entity -> Abilities.foe(owner, entity) && !done.contains(entity.getId()))) {
            AABB box = foe.getBoundingBox().inflate(0.6);
            if (!box.contains(a) && !box.contains(b) && box.clip(a, b).isEmpty()) {
                continue;
            }
            done.add(foe.getId());
            if (this.hurt(owner, foe, power)) {
                Vec3 push = b.subtract(a);
                if (!back && push.lengthSqr() > 1.0E-4 && foe.getId() != this.target) {
                    // Thrown aside off its line
                    Vec3 side = new Vec3(-push.z, 0.0, push.x).normalize();
                    double sign = side.dot(foe.position().subtract(a)) >= 0.0 ? 1.0 : -1.0;
                    foe.setDeltaMovement(side.scale(0.4 * sign).add(0.0, 0.2, 0.0));
                    foe.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, foe.getX(), foe.getY(0.5), foe.getZ(), 1, 0.0, 0.0,
                        0.0, 0.0);
                level.sendParticles(ParticleTypes.CRIT, foe.getX(), foe.getY(0.5), foe.getZ(), 10, 0.3, 0.3, 0.3, 0.4);
                this.sound(level, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F, back ? 0.9F : 1.3F);
            }
        }
    }

    /** The grinding at the end of its flight: the foes about pulled in, those at its edge cut again and again. */
    private void grind(ServerLevel level, ServerPlayer owner, int t) {
        Vec3 at = this.position();
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(4.5),
                entity -> Abilities.foe(owner, entity))) {
            Vec3 middle = foe.position().add(0.0, foe.getBbHeight() * 0.5, 0.0);
            Vec3 in = at.subtract(middle);
            double distance = in.length();
            if (distance > 4.5) {
                continue;
            }
            if (distance > foe.getBbWidth() * 0.5 + 0.9 && foe.getMaxHealth() <= HOOKS) {
                foe.setDeltaMovement(in.normalize().scale(Math.min(0.45, distance * 0.15)).add(0.0, 0.05, 0.0));
                foe.hurtMarked = true;
            }
            if (t % 2 == 0 && distance < foe.getBbWidth() * 0.5 + 1.6) {
                this.hurt(owner, foe, 0.35F);
                level.sendParticles(ParticleTypes.CRIT, middle.x, middle.y, middle.z, 4, 0.2, 0.2, 0.2, 0.5);
            }
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0.3, 0.1, 0.3, 0.0);
        if (t % 2 == 0) {
            this.sound(level, SoundEvents.GRINDSTONE_USE, 0.5F, 1.6F);
        }
    }

    private boolean hurt(ServerPlayer owner, LivingEntity foe, float power) {
        float damage = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * power * Abilities.flowPower(this.flow);
        foe.invulnerableTime = 0;
        // Its own pull and drag move the foe, not the blow's knockback
        Vec3 motion = foe.getDeltaMovement();
        boolean hurt = foe.hurt(this.damageSources().playerAttack(owner), damage);
        if (hurt) {
            foe.setDeltaMovement(motion);
            foe.hurtMarked = true;
        }
        return hurt;
    }

    /** Back in the caster's hand. */
    private void caught(ServerLevel level, ServerPlayer owner, @Nullable LivingEntity target) {
        if (this.hooked && target != null) {
            target.setDeltaMovement(target.getDeltaMovement().scale(0.2));
            target.hurtMarked = true;
        }
        Vec3 hand = owner.position().add(0.0, 1.1, 0.0);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, hand.x, hand.y, hand.z, 14, 0.3, 0.3, 0.3, 0.3);
        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(),
                SoundSource.PLAYERS, 1.0F, 1.4F);
        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS,
                0.6F, 1.6F);
        this.discard();
    }

    private void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** How fast it spins, in degrees a tick: fast out, faster grinding, a blur coming back. */
    public float spin() {
        return this.tickCount <= OUT ? 55.0F : this.tickCount <= OUT + GRIND ? 75.0F : 62.0F;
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

    /** Eases a share of the way, slow at both ends. */
    static float ease(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }
}
