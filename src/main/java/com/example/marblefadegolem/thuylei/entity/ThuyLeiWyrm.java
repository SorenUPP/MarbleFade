package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.example.marblefadegolem.thuylei.world.CourtEnd;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The great dragon that takes Thuy Lei's place in the second phase. It flies and fights the way the Ender Dragon does,
 * so every one of its moves is the vanilla dragon's, but it is drawn as his own: a long armoured serpent with silk
 * wings, strung along the line it has flown.
 */
public class ThuyLeiWyrm extends EnderDragon {
    /** The most places of its own flight it remembers for the body to follow, one a tick. */
    private static final int TRAIL = 400;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    /** Client side: where the middle of it has been, newest first. */
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Vec3 heading = new Vec3(0.0, 0.0, -1.0);
    private Vec3 headingO = this.heading;
    /**
     * Client side: how far along its wingbeat it is, and how much it is climbing, gliding down or diving just now,
     * each eased so the wings change what they do smoothly.
     */
    private float wingPhase;
    private float wingPhaseO;
    private float climb;
    private float glide;
    private float dive;
    /** How far out and how high above the ground it circles, and how far round ahead it aims, in radians. */
    private static final double RADIUS = 36.0;
    private static final double HEIGHT = 26.0;
    /** The lowest it ever flies above the ground beneath it. */
    private static final double FLOOR = 5.0;
    private static final double LEAD = 0.55;
    private static final double RANGE = 160.0;
    /** The extra push each tick along the way it flies. */
    private static final double THRUST = 0.035;
    /** The least time it circles before it may dive, the longest a dive lasts, and the time between its fire. */
    private static final int CIRCLE_TIME = 140;
    private static final int DIVE_TIME = 120;
    private static final int FIRE_GAP = 70;
    private boolean diving;
    private boolean clockwise = true;
    private int modeTicks;

    public ThuyLeiWyrm(EntityType<? extends EnderDragon> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return EnderDragon.createAttributes().add(Attributes.MAX_HEALTH, 300.0);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.headingO = this.heading;
            this.trail.addFirst(this.position());
            this.feelFlight();
            if (this.trail.size() > TRAIL) {
                this.trail.removeLast();
            }
            Vec3[] last = this.trail.toArray(new Vec3[0]);
            if (last.length > 6) {
                Vec3 along = last[0].subtract(last[6]).multiply(1.0, 0.4, 1.0);
                if (along.lengthSqr() > 0.01) {
                    // Eased toward the new way rather than snapped to it
                    this.heading = this.heading.lerp(along.normalize(), 0.35).normalize();
                }
            }
        }
    }

    /**
     * Where it is the given number of blocks along its body from the middle of it, on the line it has flown: negative
     * is ahead of it, and past what it remembers the body runs straight back.
     */
    public Vec3 along(double arc, float partialTick) {
        Vec3 here = this.getPosition(partialTick);
        Vec3 facing = this.heading(partialTick);
        if (arc <= 0.0) {
            return here.add(facing.scale(-arc));
        }
        Vec3 from = here;
        double left = arc;
        Vec3 direction = facing.scale(-1.0);
        // The newest point is where it is at the end of this tick, ahead of where it is drawn: start behind it
        boolean first = true;
        for (Vec3 point : this.trail) {
            if (first) {
                first = false;
                continue;
            }
            double gap = from.distanceTo(point);
            if (gap > 1.0E-4) {
                direction = point.subtract(from).normalize();
                if (gap >= left) {
                    return from.add(direction.scale(left));
                }
                left -= gap;
                from = point;
            }
        }
        return from.add(direction.scale(left));
    }

    private void feelFlight() {
        Vec3 velocity = Vec3.ZERO;
        int i = 0;
        Vec3 newest = null;
        for (Vec3 point : this.trail) {
            if (i == 0) {
                newest = point;
            } else if (i == 4) {
                velocity = newest.subtract(point).scale(0.25);
                break;
            }
            i++;
        }
        float rising = (float) velocity.y;
        this.climb += (Mth.clamp((rising - 0.05F) / 0.25F, 0.0F, 1.0F) - this.climb) * 0.1F;
        this.glide += (Mth.clamp((-rising - 0.08F) / 0.3F, 0.0F, 1.0F) - this.glide) * 0.08F;
        this.dive += (Mth.clamp((-rising - 0.45F) / 0.35F, 0.0F, 1.0F) - this.dive) * 0.12F;
        this.wingPhaseO = this.wingPhase;
        // Hard, quick beats climbing, slow ones gliding, all but still in a dive
        this.wingPhase += (0.1F + 0.08F * this.climb) * (1.0F - 0.75F * this.glide) * (1.0F - 0.8F * this.dive);
    }

    public float wingPhase(float partialTick) {
        return Mth.lerp(partialTick, this.wingPhaseO, this.wingPhase);
    }

    public float climb() {
        return this.climb;
    }

    public float glide() {
        return this.glide;
    }

    public float dive() {
        return this.dive;
    }

    public Vec3 heading() {
        return this.heading;
    }

    /** The way it faces, between the last tick and this one. */
    public Vec3 heading(float partialTick) {
        Vec3 between = this.headingO.lerp(this.heading, partialTick);
        return between.lengthSqr() > 1.0E-6 ? between.normalize() : this.heading;
    }

    /**
     * The Ender Dragon's own brain only knows the End: it flies between points laid out round the middle of the world,
     * low over the ground, and with no fight of the End to keep it up it lands. So the wyrm decides for itself where to
     * fly, and the vanilla flight only carries it there: it circles high over whoever it fights, now and then dives on
     * them, and spits fire at them as it goes round.
     */
    @Override
    public void aiStep() {
        super.aiStep();
        // The dragon's aiStep never reaches the usual server AI hook, so the bar is kept here
        if (!this.level().isClientSide) {
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
            this.fly();
        }
    }

    private void fly() {
        EnderDragonPhase<?> phase = this.getPhaseManager().getCurrentPhase().getPhase();
        if (phase == EnderDragonPhase.DYING) {
            return;
        }
        this.modeTicks++;
        Player target = this.level().getNearestPlayer(this.getX(), this.getY(), this.getZ(), RANGE,
                EntitySelector.NO_CREATIVE_OR_SPECTATOR);
        Vec3 centre = target != null ? target.position() : Vec3.atBottomCenterOf(this.getFightOrigin());
        double ground = this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(centre)).getY();
        ground = Math.max(ground, centre.y);
        Vec3 aim;
        if (this.diving && target != null) {
            aim = target.position().add(0.0, 1.0, 0.0);
            double reach = this.position().subtract(aim).horizontalDistance();
            if (reach < 7.0 || this.modeTicks > DIVE_TIME) {
                // Through them and back up into the sky, turning the other way round
                this.diving = false;
                this.modeTicks = 0;
                this.clockwise = !this.clockwise;
            }
        } else {
            this.diving = false;
            double angle = Math.atan2(this.getZ() - centre.z, this.getX() - centre.x)
                    + (this.clockwise ? LEAD : -LEAD);
            // Never a flat circle: it weaves in and out and swoops up and down on long, slow curves
            double weave = RADIUS + Math.sin(this.tickCount * 0.021) * 12.0 + Math.sin(this.tickCount * 0.047) * 5.0;
            double height = ground + HEIGHT + Math.sin(this.tickCount * 0.019) * 9.0
                    + Math.sin(this.tickCount * 0.053 + 1.7) * 3.5;
            aim = new Vec3(centre.x + Math.cos(angle) * weave, height, centre.z + Math.sin(angle) * weave);
            if (target != null && this.modeTicks > CIRCLE_TIME && this.random.nextInt(50) == 0) {
                this.diving = true;
                this.modeTicks = 0;
                this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 6.0F, 0.6F);
            } else if (target != null && this.modeTicks > 40 && this.modeTicks % FIRE_GAP == 0) {
                this.spit(target);
            }
        }
        // Never closer than FLOOR to the ground under it, or just ahead of it, dive or not
        Vec3 ahead = this.position().add(this.getDeltaMovement().multiply(6.0, 0.0, 6.0));
        double below = Math.max(this.groundAt(this.position()), this.groundAt(ahead));
        double floor = below + FLOOR;
        aim = new Vec3(aim.x, Math.max(aim.y, floor + 1.0), aim.z);
        if (!this.diving && this.getY() < ground + 8.0) {
            // Never left skimming the ground: straight back up
            aim = new Vec3(aim.x, Math.max(aim.y, ground + HEIGHT), aim.z);
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, 0.08, 0.0));
        }
        // The vanilla flight barely climbs or sinks, so the wyrm steers its own height: steep in a dive, easier round
        double rise = Mth.clamp((aim.y - this.getY()) * (this.diving ? 0.08 : 0.04), this.diving ? -0.9 : -0.4, 0.5);
        Vec3 motion = this.getDeltaMovement();
        double lift = 0.2;
        if (this.getY() < floor) {
            // Too low: pulled straight up, harder the deeper it sank
            rise = Math.max(rise, 0.25 + (floor - this.getY()) * 0.3);
            lift = 0.6;
            if (this.diving) {
                this.diving = false;
                this.modeTicks = 0;
                this.clockwise = !this.clockwise;
            }
        }
        // A push along the way it already flies, on top of the vanilla thrust: it is faster than the Ender Dragon
        Vec3 along = new Vec3(motion.x, 0.0, motion.z);
        Vec3 push = along.lengthSqr() > 1.0E-4 ? along.normalize().scale(THRUST) : Vec3.ZERO;
        this.setDeltaMovement(motion.x + push.x, motion.y + (rise - motion.y) * lift, motion.z + push.z);
        if (phase != EnderDragonPhase.CHARGING_PLAYER) {
            this.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
        }
        this.getPhaseManager().getPhase(EnderDragonPhase.CHARGING_PLAYER).setTarget(aim);
    }

    private double groundAt(Vec3 at) {
        return this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at)).getY();
    }

    /** A ball of its fire from the head, at where they stand. */
    private void spit(Player target) {
        Vec3 ahead = this.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        ahead = ahead.lengthSqr() > 1.0E-4 ? ahead.normalize() : Vec3.ZERO;
        Vec3 mouth = this.position().add(ahead.scale(10.0)).add(0.0, 1.5, 0.0);
        Vec3 to = target.position().add(0.0, 1.0, 0.0).subtract(mouth);
        if (to.lengthSqr() > 90.0 * 90.0 || !this.hasLineOfSight(target)) {
            return;
        }
        DragonFireball ball = new DragonFireball(this.level(), this, to.normalize());
        ball.moveTo(mouth.x, mouth.y, mouth.z, 0.0F, 0.0F);
        this.level().addFreshEntity(ball);
        if (!this.isSilent()) {
            this.level().levelEvent(null, 1017, this.blockPosition(), 0);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    /** The name carries Thuy Lei's mark, so that the client draws his bar for it. */
    @Override
    public Component getDisplayName() {
        return super.getDisplayName().copy().withStyle(style -> style.withInsertion(ThuyLei.BAR));
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    /** The Ender Dragon's constructor takes no type but its own, so it has to be said again here. */
    @Override
    public EntityType<?> getType() {
        return ThuyLeiRegistry.THUY_LEI_WYRM.get();
    }

    /** As he finally falls in his court, the End opens for those who beat him. */
    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (this.dragonDeathTime == 200 && this.level() instanceof ServerLevel server) {
            CourtEnd.victory(server);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
