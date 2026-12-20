package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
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
    /** How far out and how high above the ground it circles, and how far round ahead it aims, in radians. */
    private static final double RADIUS = 36.0;
    private static final double HEIGHT = 26.0;
    private static final double LEAD = 0.55;
    private static final double RANGE = 160.0;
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
            this.trail.addFirst(this.position());
            if (this.trail.size() > TRAIL) {
                this.trail.removeLast();
            }
            Vec3[] last = this.trail.toArray(new Vec3[0]);
            if (last.length > 6) {
                Vec3 along = last[0].subtract(last[6]).multiply(1.0, 0.4, 1.0);
                if (along.lengthSqr() > 0.01) {
                    this.heading = along.normalize();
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
        if (arc <= 0.0) {
            return here.add(this.heading.scale(-arc));
        }
        Vec3 from = here;
        double left = arc;
        Vec3 direction = this.heading.scale(-1.0);
        for (Vec3 point : this.trail) {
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

    public Vec3 heading() {
        return this.heading;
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
            double height = ground + HEIGHT + Math.sin(this.tickCount * 0.025) * 6.0;
            aim = new Vec3(centre.x + Math.cos(angle) * RADIUS, height, centre.z + Math.sin(angle) * RADIUS);
            if (target != null && this.modeTicks > CIRCLE_TIME && this.random.nextInt(50) == 0) {
                this.diving = true;
                this.modeTicks = 0;
                this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 6.0F, 0.6F);
            } else if (target != null && this.modeTicks > 40 && this.modeTicks % FIRE_GAP == 0) {
                this.spit(target);
            }
        }
        if (!this.diving && this.getY() < ground + 8.0) {
            // Never left skimming the ground: straight back up
            aim = new Vec3(aim.x, Math.max(aim.y, ground + HEIGHT), aim.z);
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, 0.08, 0.0));
        }
        // The vanilla flight barely climbs or sinks, so the wyrm steers its own height: steep in a dive, easier round
        double rise = Mth.clamp((aim.y - this.getY()) * (this.diving ? 0.08 : 0.04), this.diving ? -0.9 : -0.4, 0.5);
        Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(motion.x, motion.y + (rise - motion.y) * 0.2, motion.z);
        if (phase != EnderDragonPhase.CHARGING_PLAYER) {
            this.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
        }
        this.getPhaseManager().getPhase(EnderDragonPhase.CHARGING_PLAYER).setTarget(aim);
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

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
