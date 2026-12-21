package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A dragon of Thuy Lei's, never saved. It is either his own dragon shape, which flies a set line and which he is hurt
 * through, or one of the two smaller ones from his flanks, which hunt players down, or one he sends to seize a player and
 * slam them into the ground, or one of his barrage, which dives onto a set spot and bursts. The smaller ones can be struck
 * out of the air.
 * Summoned on its own, it has no owner and only circles where it was put, to be looked at, until a player strikes it.
 */
public class ThuyLeiDragon extends Entity {
    private static final EntityDataAccessor<Integer> OWNER =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> ANCHOR =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Vector3f> BURST =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> STRIKE =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Long> BORN =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.LONG);
    /**
     * 0 for his own shape, 2 for one that seizes. Otherwise its sign is the side it leaves from: 1 for a hunter and 3
     * for one of the barrage.
     */
    private static final EntityDataAccessor<Integer> FLANK =
            SynchedEntityData.defineId(ThuyLeiDragon.class, EntityDataSerializers.INT);
    private static final double CIRCLE = 7.0;
    private static final DustParticleOptions MARK =
            new DustParticleOptions(new Vector3f(0.75F, 0.05F, 0.05F), 1.8F);
    public static final int SEIZER = 2;
    /** Where the middle of its mouth is from the point of the spine in its head, in blocks at a size of one. */
    private static final double MOUTH_AHEAD = 1.12;
    private static final double MOUTH_BELOW = 0.3;
    private static final byte IMPACT_EVENT = 100;
    static final int HUNTER = 1;
    static final int BOMB = 3;
    /** One sent straight at someone from the top of his twisting flip, to burst where it strikes. */
    static final int RUSHER = 4;
    /** The longest a rusher flies before it bursts anyway, and how wide its burst reaches. */
    private static final int RUSH_TIME = 60;
    private static final double RUSH_BLAST = 3.5;
    private static final DustParticleOptions GOLD =
            new DustParticleOptions(new Vector3f(0.9F, 0.68F, 0.2F), 1.4F);
    /** Ticks a barrage dragon takes to reach its spot, and how wide it bursts. */
    static final int FALL = 20;
    private static final double BLAST = 3.0;
    /** How near a hunter's head has to come to catch someone. */
    private static final double BITE = 1.3;
    /** Ticks a hunter swings out before it turns on its prey, and the longest it chases. */
    private static final int SWING = 9;
    private static final int CHASE = 100;
    /** Ticks it flies on once it has bitten or given up. */
    private static final int PASS = 9;
    private static final double PREY_RANGE = 48.0;

    private DragonPath path;
    private Vector3f pathBurst;
    private Vector3f pathStrike;
    /** A hunter, on the server: how it is flying, who it is after, and the age at which it gave up the chase. */
    private Vec3 velocity = Vec3.ZERO;
    private LivingEntity prey;
    private int spent = -1;
    /** A seizer, on the server. */
    private DragonGrip grip;
    /** On the client, ticks since it drove someone into the ground. */
    private int impactTicks = 1000;
    /** A barrage dragon, on the server: what pulls its line out to the side. */
    private Vec3 bend = Vec3.ZERO;
    /** A hunter, on the client: where its head has been and how far along each point is. */
    private final List<Vec3> trail = new ArrayList<>();
    private final List<Double> marks = new ArrayList<>();
    private Vec3 sent;

    public ThuyLeiDragon(EntityType<? extends ThuyLeiDragon> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Server side, before it joins the level. */
    void set(ThuyLei owner, Vec3 burst, Vec3 strike) {
        this.setPos(burst);
        this.entityData.set(OWNER, owner.getId());
        this.entityData.set(ANCHOR, BlockPos.containing(burst));
        this.entityData.set(BURST, this.offset(burst));
        this.entityData.set(STRIKE, this.offset(strike));
        this.entityData.set(BORN, this.level().getGameTime());
    }

    /** Server side, before it joins the level: one of the pair, leaving to one side before it turns on its prey. */
    void flank(ThuyLei owner, Vec3 burst, Vec3 ahead, int side) {
        this.entityData.set(FLANK, side);
        this.set(owner, burst, burst);
        int way = Integer.signum(side);
        this.velocity = new Vec3(-ahead.z * way, 0.25, ahead.x * way).add(ahead.scale(-0.15)).normalize()
                .scale(0.75);
    }

    /** Server side, before it joins the level: one sent to seize a single mark. */
    void seize(ThuyLei owner, Vec3 burst, LivingEntity victim, Vec3 away) {
        this.entityData.set(FLANK, SEIZER);
        this.set(owner, burst, burst);
        this.grip = new DragonGrip(victim, away);
    }

    /** Server side, before it joins the level: one of the barrage, out to one side and then down onto its spot. */
    void bombard(ThuyLei owner, Vec3 burst, Vec3 spot, Vec3 ahead, int side) {
        this.entityData.set(FLANK, side * BOMB);
        this.set(owner, burst, spot);
        this.bend = burst.add(-ahead.z * side * 9.0, 5.0, ahead.x * side * 9.0);
    }

    /** Server side, before it joins the level: one sent at someone, a little up first and then straight down on them. */
    void rush(ThuyLei owner, Vec3 burst, LivingEntity prey) {
        this.entityData.set(FLANK, RUSHER);
        this.set(owner, burst, burst);
        this.prey = prey;
        Vec3 to = prey.getBoundingBox().getCenter().subtract(burst);
        this.velocity = to.normalize().add(0.0, 0.5, 0.0).normalize().scale(0.55);
    }

    public int flank() {
        return this.entityData.get(FLANK);
    }

    public float size() {
        return this.flank() == 0 ? 1.25F : this.flank() == SEIZER || this.flank() == RUSHER ? 0.9F : 0.75F;
    }

    /** Server side: move the spot it is making for. */
    void aim(Vec3 strike) {
        this.entityData.set(STRIKE, this.offset(strike));
    }

    private Vector3f offset(Vec3 at) {
        return at.subtract(Vec3.atLowerCornerOf(this.entityData.get(ANCHOR))).toVector3f();
    }

    private Vec3 spot(EntityDataAccessor<Vector3f> which) {
        Vector3f off = this.entityData.get(which);
        return Vec3.atLowerCornerOf(this.entityData.get(ANCHOR)).add(off.x, off.y, off.z);
    }

    void impact() {
        this.level().broadcastEntityEvent(this, IMPACT_EVENT);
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

    /** Which way the head points, with the length of one. */
    public Vec3 facing() {
        Vec3 way;
        if (this.level().isClientSide) {
            double arc = this.marks.isEmpty() ? 0.0 : this.marks.get(this.marks.size() - 1);
            way = this.along(arc).subtract(this.along(arc - 0.4));
        } else {
            way = this.grip == null ? Vec3.ZERO : this.grip.heading();
        }
        return way.lengthSqr() > 1.0E-6 ? way.normalize() : new Vec3(0.0, 1.0, 0.0);
    }

    /** Whoever it has seized is clamped crosswise between its jaws, wherever the head goes. */
    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction move) {
        Vec3 ahead = this.facing();
        Vec3 level = ahead.multiply(1.0, 0.0, 1.0);
        level = level.lengthSqr() > 1.0E-6 ? level.normalize() : new Vec3(0.0, 0.0, 1.0);
        Vec3 up = new Vec3(-level.x * ahead.y, Math.sqrt(Math.max(0.0, 1.0 - ahead.y * ahead.y)),
                -level.z * ahead.y);
        Vec3 mouth = this.position().add(ahead.scale(MOUTH_AHEAD * this.size()))
                .subtract(up.scale(MOUTH_BELOW * this.size()));
        move.accept(rider, mouth.x, mouth.y - rider.getBbHeight() * 0.5, mouth.z);
    }

    /** Whoever is in its mouth lies flat there and does not sit. */
    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    /** No getting down of one's own accord while it has hold. */
    public static void keep(EntityMountEvent event) {
        if (event.isDismounting() && !event.getLevel().isClientSide
                && event.getEntityBeingMounted() instanceof ThuyLeiDragon dragon && !dragon.isRemoved()
                && dragon.grip != null && dragon.grip.carrying()
                && event.getEntityMounting() instanceof Player player && player.isAlive() && player.isShiftKeyDown()) {
            event.setCanceled(true);
        }
    }

    public Vec3 strike() {
        return this.spot(STRIKE);
    }

    public boolean owned() {
        return this.entityData.get(OWNER) != 0;
    }

    public float age(float partialTick) {
        return this.owned() ? this.level().getGameTime() - this.entityData.get(BORN) + partialTick
                : this.tickCount + partialTick;
    }

    private DragonPath path() {
        Vector3f burst = this.entityData.get(BURST);
        Vector3f strike = this.entityData.get(STRIKE);
        if (this.path == null || !burst.equals(this.pathBurst) || !strike.equals(this.pathStrike)) {
            this.path = DragonPath.dive(this.spot(BURST), this.spot(STRIKE));
            this.pathBurst = burst;
            this.pathStrike = strike;
        }
        return this.path;
    }

    /** How far along its line the head is. */
    public double headArc(float age) {
        if (this.flank() != 0) {
            int last = this.marks.size() - 1;
            if (last < 1) {
                return 0.0;
            }
            return Mth.lerp(age - Mth.floor(age), this.marks.get(last - 1), this.marks.get(last));
        }
        return this.owned() ? this.path().headArc(age) : 100.0 + age * 0.35;
    }

    /** Whether the body that far along has come out of the burst and not yet gone into the ground. */
    public boolean shows(double arc) {
        if (this.flank() != 0) {
            return this.marks.size() > 1 && arc >= 0.0 && arc <= this.marks.get(this.marks.size() - 1);
        }
        return !this.owned() || arc >= 0.0 && arc <= this.path().length();
    }

    public Vec3 along(double arc) {
        if (this.flank() != 0) {
            return this.alongTrail(arc);
        }
        if (this.owned()) {
            return this.path().at(arc);
        }
        double angle = arc / CIRCLE;
        return this.spot(BURST).add(Math.cos(angle) * CIRCLE, 3.0 + Math.sin(arc * 0.22) * 1.2,
                Math.sin(angle) * CIRCLE);
    }

    private Vec3 alongTrail(double arc) {
        int i = this.trail.size() - 1;
        if (i < 1) {
            return this.position();
        }
        while (i > 1 && this.marks.get(i - 1) > arc) {
            i--;
        }
        double span = this.marks.get(i) - this.marks.get(i - 1);
        double share = span > 1.0E-6 ? Mth.clamp((arc - this.marks.get(i - 1)) / span, 0.0, 1.0) : 0.0;
        return this.trail.get(i - 1).lerp(this.trail.get(i), share);
    }

    @Override
    public void tick() {
        super.tick();
        this.impactTicks = Math.min(this.impactTicks + 1, 1000);
        if (!this.level().isClientSide) {
            // Summoned on its own, it takes where it was put as the middle of its circle
            if (!this.owned() && this.tickCount == 1) {
                this.entityData.set(ANCHOR, this.blockPosition());
                this.entityData.set(BURST, this.offset(this.position()));
            }
            if (this.owned()) {
                if (!(this.level().getEntity(this.entityData.get(OWNER)) instanceof ThuyLei owner && owner.isAlive()
                        && (this.flank() != 0 || owner.isDragon()))) {
                    this.discard();
                    return;
                }
                if (this.flank() == SEIZER) {
                    this.grasp(owner);
                    return;
                }
                if (this.flank() == RUSHER) {
                    this.charge(owner);
                    return;
                }
                if (Math.abs(this.flank()) == BOMB) {
                    this.plunge(owner);
                    return;
                }
                if (this.flank() != 0) {
                    this.hunt(owner);
                    return;
                }
            }
        }
        if (this.flank() != 0) {
            this.follow();
        } else if (this.tickCount > 1) {
            double arc = this.headArc(this.age(0.0F));
            this.setPos(this.along(this.owned() ? Math.min(arc, this.path().length()) : arc));
        }
    }

    /** A hunter on the server: out to its side, then round after its prey until it catches them or tires. */
    private void hunt(ThuyLei owner) {
        int age = (int) this.age(0.0F);
        if (this.spent >= 0 && age >= this.spent + PASS || age > CHASE + PASS) {
            this.vanish();
            return;
        }
        if (this.spent < 0 && age >= CHASE) {
            this.spent = age;
        }
        if (this.spent < 0 && age >= SWING) {
            if (this.prey == null || !this.prey.isAlive()) {
                this.prey = this.choosePrey(owner);
            }
            if (this.prey != null) {
                Vec3 to = this.prey.getBoundingBox().getCenter().subtract(this.position());
                // Lazy round the first turn, then sharper the nearer and the longer, so it never just circles
                double turn = to.length() < 6.0 ? 0.55 : Math.min(0.4, 0.14 + (age - SWING) * 0.012);
                double speed = Math.min(1.05, 0.7 + (age - SWING) * 0.008);
                Vec3 heading = this.velocity.normalize().lerp(to.normalize(), turn);
                this.velocity = (heading.lengthSqr() > 1.0E-6 ? heading.normalize() : to.normalize()).scale(speed);
            }
        }
        Vec3 from = this.position();
        this.setPos(from.add(this.velocity));
        if (this.spent < 0) {
            this.bite(owner, from, age);
        }
    }

    private void grasp(ThuyLei owner) {
        int age = (int) this.age(0.0F);
        if (this.grip == null || this.grip.done() && this.spent >= 0 && age >= this.spent + PASS) {
            this.vanish();
            return;
        }
        this.grip.tick(this, owner, age);
        if (this.grip.done() && this.spent < 0) {
            this.spent = age;
        }
    }

    /** The two go for different players where there is more than one. */
    private LivingEntity choosePrey(ThuyLei owner) {
        List<Player> players = new ArrayList<>(this.level().getEntitiesOfClass(Player.class,
                owner.getBoundingBox().inflate(PREY_RANGE),
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator()));
        if (players.isEmpty()) {
            return owner.getTarget();
        }
        players.sort(Comparator.comparingDouble(owner::distanceToSqr));
        return players.get((this.flank() > 0 ? 1 : 0) % players.size());
    }

    /** Whoever the head has just passed through, its prey or any player: one bite, and the chase is over. */
    private void bite(ThuyLei owner, Vec3 from, int age) {
        Vec3 to = this.position();
        AABB swept = new AABB(from, to).inflate(BITE);
        for (LivingEntity victim : this.level().getEntitiesOfClass(LivingEntity.class, swept,
                other -> other != owner && other.isAlive() && (other == this.prey || other instanceof Player))) {
            AABB reach = victim.getBoundingBox().inflate(BITE * 0.5);
            if (!reach.contains(to) && !reach.contains(from) && reach.clip(from, to).isEmpty()) {
                continue;
            }
            victim.invulnerableTime = 0;
            float damage = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.8F;
            if (victim.hurt(owner.damageSources().mobAttack(owner), damage)) {
                victim.knockback(1.1, -this.velocity.x, -this.velocity.z);
                victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.35, 0.0));
                victim.hurtMarked = true;
            }
            this.spent = age;
            // Up and away
            this.velocity = this.velocity.add(0.0, 0.45, 0.0);
            return;
        }
    }

    /**
     * A rusher on the server: swinging round onto its prey, faster and faster, and bursting on the first one it
     * reaches, on the ground, or when it has flown long enough.
     */
    private void charge(ThuyLei owner) {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        int age = (int) this.age(0.0F);
        if (this.prey != null && this.prey.isAlive()) {
            Vec3 to = this.prey.getBoundingBox().getCenter().subtract(this.position());
            double speed = Math.min(1.35, 0.55 + age * 0.05);
            Vec3 heading = this.velocity.normalize().lerp(to.normalize(), age < 4 ? 0.12 : 0.35);
            this.velocity = (heading.lengthSqr() > 1.0E-6 ? heading.normalize() : to.normalize()).scale(speed);
        }
        Vec3 from = this.position();
        Vec3 to = from.add(this.velocity);
        this.setPos(to);
        level.sendParticles(ParticleTypes.FLAME, to.x, to.y, to.z, 3, 0.2, 0.2, 0.2, 0.01);
        level.sendParticles(MARK, to.x, to.y, to.z, 2, 0.3, 0.3, 0.3, 0.0);
        boolean struck = !level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(BITE),
                other -> other != owner && other.isAlive() && (other == this.prey || other instanceof Player)
                        && clipped(other.getBoundingBox().inflate(BITE * 0.5), from, to)).isEmpty();
        BlockPos block = BlockPos.containing(to);
        boolean grounded = !level.getBlockState(block).getCollisionShape(level, block).isEmpty();
        if (struck || grounded || age > RUSH_TIME) {
            this.detonate(level, owner, to);
            this.discard();
        }
    }

    private static boolean clipped(AABB reach, Vec3 from, Vec3 to) {
        return reach.contains(from) || reach.contains(to) || reach.clip(from, to).isPresent();
    }

    /**
     * A rusher bursting: a ball of crimson, black and gold with a ring running out over the ground, and whoever it
     * catches thrown clear, set alight in dragon fire and slowed as it burns.
     */
    private void detonate(ServerLevel level, ThuyLei owner, Vec3 at) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(MARK, at.x, at.y, at.z, 90, 1.4, 1.2, 1.4, 0.3);
        level.sendParticles(GOLD, at.x, at.y, at.z, 60, 1.4, 1.2, 1.4, 0.3);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 40, 1.2, 0.8, 1.2, 0.05);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 16, 1.0, 0.4, 1.0, 0.0);
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI * 2.0 / 48.0;
            // A flat ring of fire thrown out from where it struck
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.2, at.z, 0, Math.cos(angle), 0.0,
                    Math.sin(angle), 0.45);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 0.2, at.z, 0, Math.cos(angle) * 0.6,
                    0.2, Math.sin(angle) * 0.6, 0.35);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.2F,
                0.7F + this.random.nextFloat() * 0.2F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDER_DRAGON_SHOOT, this.getSoundSource(), 1.6F, 0.8F);
        float damage = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.7F;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(RUSH_BLAST),
                other -> other != owner && other.isAlive() && other.getBoundingBox().getCenter().distanceTo(at)
                        <= RUSH_BLAST)) {
            victim.invulnerableTime = 0;
            if (victim.hurt(owner.damageSources().mobAttack(owner), damage)) {
                Vec3 away = victim.position().subtract(at);
                victim.knockback(1.0, -away.x, -away.z);
                victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.45, 0.0));
                victim.hurtMarked = true;
            }
            victim.igniteForSeconds(4.0F);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1), owner);
        }
    }

    /** A barrage dragon on the server: along a bent line to its spot, ever faster, and burst there. */
    private void plunge(ThuyLei owner) {
        int age = (int) this.age(0.0F);
        Vec3 spot = this.strike();
        double t = Math.min(1.0, age / (double) FALL);
        double share = t * (0.5 + 0.5 * t);
        Vec3 from = this.spot(BURST);
        this.setPos(from.scale((1 - share) * (1 - share)).add(this.bend.scale(2 * share * (1 - share)))
                .add(spot.scale(share * share)));
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (age < FALL) {
            // The ring where it will burst
            for (int i = 0; age % 2 == 0 && i < 14; i++) {
                double angle = i * Math.PI * 2.0 / 14.0;
                level.sendParticles(MARK, spot.x + Math.cos(angle) * BLAST * 0.8, spot.y + 0.15,
                        spot.z + Math.sin(angle) * BLAST * 0.8, 1, 0.02, 0.02, 0.02, 0.0);
            }
            return;
        }
        this.spent = age;
        this.explode(level, owner, spot);
        this.discard();
    }

    /** Harms whoever is in reach and no block. Blows that land together count as one. */
    private void explode(ServerLevel level, ThuyLei owner, Vec3 at) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 14, 0.8, 0.1, 0.8, 0.0);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.4, at.z, 40, 0.5, 0.3, 0.5, 0.18);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.6, at.z, 30, 1.0, 0.5, 1.0, 0.04);
        level.sendParticles(MARK, at.x, at.y + 1.0, at.z, 50, 1.2, 0.9, 1.2, 0.0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.8F,
                0.8F + this.random.nextFloat() * 0.4F);
        float damage = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.5F;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(BLAST),
                other -> other != owner && other.isAlive() && other.position().distanceTo(at) <= BLAST)) {
            if (victim.hurt(owner.damageSources().mobAttack(owner), damage)) {
                Vec3 away = victim.position().subtract(at);
                victim.knockback(0.7, -away.x, -away.z);
                victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.4, 0.0));
                victim.hurtMarked = true;
            }
        }
    }

    private void vanish() {
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY(), this.getZ(), 25, 0.6, 0.6, 0.6,
                    0.05);
        }
        this.discard();
    }

    /** A hunter on the client: take up where the server has it and remember the way, for the body to follow. */
    private void follow() {
        if (this.trail.isEmpty()) {
            this.trail.add(this.spot(BURST));
            this.marks.add(0.0);
        }
        if (this.sent != null) {
            this.setPos(this.sent);
        }
        Vec3 last = this.trail.get(this.trail.size() - 1);
        this.trail.add(this.position());
        this.marks.add(this.marks.get(this.marks.size() - 1) + last.distanceTo(this.position()));
        if (this.trail.size() > 60) {
            this.trail.remove(0);
            this.marks.remove(0);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide) {
            return true;
        }
        // A hunter can be struck out of the air
        if (this.flank() != 0) {
            // Whoever is in its jaws cannot strike their own way out
            if (source.getEntity() instanceof Player player
                    && (this.grip == null || !this.grip.carrying() || this.grip.victim() != player)) {
                this.vanish();
                return true;
            }
            return false;
        }
        if (!this.owned()) {
            if (source.getEntity() != null) {
                this.discard();
            }
            return true;
        }
        return this.level().getEntity(this.entityData.get(OWNER)) instanceof ThuyLei owner
                && source.getEntity() != owner && owner.hurtAsDragon(source, amount);
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    /** Only a hunter needs telling where it is: the others work out their own place. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (this.flank() != 0) {
            this.sent = new Vec3(x, y, z);
        }
    }

    /** Far longer than its hit box. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, 0);
        builder.define(FLANK, 0);
        builder.define(ANCHOR, BlockPos.ZERO);
        builder.define(BURST, new Vector3f());
        builder.define(STRIKE, new Vector3f());
        builder.define(BORN, 0L);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
