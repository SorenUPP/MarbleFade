package com.example.marblefadegolem.milicia;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The Bow of Milicia's lock: it finds what its holder aims at, and every arrow it looses flies to that and nothing
 * else, turning after it however it moves, passing through whatever stands in the way.
 */
public final class Homing {
    /** How far it locks on, and how far off the line of sight a target may be, in degrees. */
    public static final double RANGE = 96.0;
    private static final double CONE = 25.0;
    /** The least speed a tracking arrow flies at, how sharply it turns, and how long it keeps after its target. */
    private static final double SPEED = 2.6;
    private static final double TURN = 0.35;
    private static final int LIFE = 200;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(0.1F, 0.85F, 1.0F), 0.9F);

    private static final Map<Projectile, Lock> LOCKS = new HashMap<>();

    private record Lock(Entity target, int[] age) {
    }

    private Homing() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(Homing::impact);
    }

    /** What the given archer aims at: the nearest to their line of sight, in sight, within reach, or null. */
    @Nullable
    public static Entity find(LivingEntity archer) {
        Vec3 eye = archer.getEyePosition();
        Vec3 look = archer.getLookAngle();
        AABB around = archer.getBoundingBox().expandTowards(look.scale(RANGE))
                .inflate(RANGE * Math.sin(Math.toRadians(CONE)));
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        double cos = Math.cos(Math.toRadians(CONE));
        for (Entity entity : archer.level().getEntities(archer, around, candidate -> valid(archer, candidate))) {
            Vec3 to = centre(entity).subtract(eye);
            double distance = to.length();
            if (distance > RANGE || distance < 1.0E-3) {
                continue;
            }
            double facing = to.dot(look) / distance;
            if (facing < cos) {
                continue;
            }
            // Closest to the crosshair first, the nearer of two alike
            double score = (1.0 - facing) * 1000.0 + distance * 0.01;
            if (score < bestScore && sees(archer, eye, entity)) {
                best = entity;
                bestScore = score;
            }
        }
        return best;
    }

    private static boolean valid(LivingEntity archer, Entity entity) {
        if (!entity.isAlive() || entity.isSpectator() || entity.isPassengerOfSameVehicle(archer)) {
            return false;
        }
        if (entity instanceof PartEntity<?> part) {
            return part.getParent() != archer && part.getParent().isAlive() && part.isPickable();
        }
        if (!(entity instanceof LivingEntity living) || living.isInvisible() || archer.isAlliedTo(entity)) {
            return false;
        }
        if (entity instanceof Player player && (player.isCreative() || !(archer instanceof Player shooter)
                || !shooter.canHarmPlayer(player))) {
            return false;
        }
        return !(entity instanceof OwnableEntity pet && pet.getOwner() == archer);
    }

    private static boolean sees(Entity from, Vec3 eye, Entity target) {
        return from.level().clip(new ClipContext(eye, centre(target), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, from)).getType() == HitResult.Type.MISS;
    }

    public static Vec3 centre(Entity entity) {
        return entity.getBoundingBox().getCenter();
    }

    /** Sets an arrow after a target. */
    public static void track(Projectile arrow, Entity target) {
        LOCKS.put(arrow, new Lock(target, new int[1]));
        arrow.setNoGravity(true);
    }

    private static boolean gone(Entity target) {
        if (target instanceof PartEntity<?> part) {
            return !part.getParent().isAlive() || part.getParent().isRemoved();
        }
        return !target.isAlive() || target.isRemoved();
    }

    /** Whether something the arrow hit is its target, or of it. */
    private static boolean of(Entity hit, Entity target) {
        Entity body = target instanceof PartEntity<?> part ? part.getParent() : target;
        Entity struck = hit instanceof PartEntity<?> part ? part.getParent() : hit;
        return hit == target || struck == body;
    }

    private static void tick() {
        Iterator<Map.Entry<Projectile, Lock>> each = LOCKS.entrySet().iterator();
        while (each.hasNext()) {
            Map.Entry<Projectile, Lock> entry = each.next();
            Projectile arrow = entry.getKey();
            Lock lock = entry.getValue();
            Entity target = lock.target();
            if (arrow.isRemoved() || ++lock.age()[0] > LIFE || gone(target)
                    || arrow.getDeltaMovement().lengthSqr() < 1.0E-4) {
                // Let go: back under its own weight, and stopped by walls again
                let(arrow);
                each.remove();
                continue;
            }
            Vec3 at = arrow.position();
            Vec3 to = centre(target).subtract(at);
            double distance = to.length();
            Vec3 motion = arrow.getDeltaMovement();
            double speed = Math.max(SPEED, motion.length());
            Vec3 wanted = to.scale(speed / Math.max(distance, 1.0E-3));
            // Turning after it, and dead on it once near
            Vec3 now = distance < 8.0 ? wanted : motion.normalize().lerp(wanted.normalize(), TURN).normalize().scale(speed);
            arrow.setDeltaMovement(now);
            arrow.hasImpulse = true;
            // Through whatever stands between it and its target, and solid again once the way is clear
            if (arrow instanceof AbstractArrow shot) {
                boolean clear = arrow.level().clip(new ClipContext(at, centre(target), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, arrow)).getType() == HitResult.Type.MISS
                        && arrow.level().getBlockState(arrow.blockPosition()).getCollisionShape(arrow.level(),
                        arrow.blockPosition()).isEmpty();
                shot.setNoPhysics(!clear);
            }
            if (arrow.level() instanceof ServerLevel level) {
                level.sendParticles(TRAIL, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.0);
                if (lock.age()[0] % 3 == 0) {
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.02);
                }
            }
        }
    }

    private static void let(Projectile arrow) {
        arrow.setNoGravity(false);
        if (arrow instanceof AbstractArrow shot && shot.isNoPhysics()) {
            shot.setNoPhysics(false);
        }
    }

    /** It strikes its target and nothing else on the way; striking it, it breaks into light. */
    private static void impact(ProjectileImpactEvent event) {
        Projectile arrow = event.getProjectile();
        Lock lock = LOCKS.get(arrow);
        if (lock == null) {
            return;
        }
        if (event.getRayTraceResult() instanceof EntityHitResult hit) {
            if (!of(hit.getEntity(), lock.target())) {
                event.setCanceled(true);
                return;
            }
            LOCKS.remove(arrow);
            let(arrow);
            if (arrow.level() instanceof ServerLevel level) {
                Vec3 at = hit.getLocation();
                level.sendParticles(TRAIL, at.x, at.y, at.z, 24, 0.4, 0.4, 0.4, 0.1);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 16, 0.3, 0.3, 0.3, 0.3);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.9F);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.6F);
            }
        }
    }
}
