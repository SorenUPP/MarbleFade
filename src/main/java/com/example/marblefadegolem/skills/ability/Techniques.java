package com.example.marblefadegolem.skills.ability;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

/**
 * The later sword techniques, played out on the server: the Returning Blade thrown and caught, the Riposte's guard and
 * the counter struck from it, and the flurry of Thousand Cuts.
 */
public final class Techniques {
    /** Returning Blade: how far it can be thrown, and when it leaves the hand. */
    public static final double THROW_RANGE = 16.0;
    public static final int THROW_AT = 6;
    /** Riposte: the ticks of the stance in which a blow is turned. */
    public static final int GUARD_FROM = 2;
    public static final int GUARD_TO = 23;
    /**
     * The counter: the blink behind the attacker, its three cuts, the leap after it thrown up, the cut that brings it
     * down, and the blade sheathed, every cut opening again.
     */
    public static final int BLINK = 4;
    public static final int[] COUNTER_CUTS = {7, 11, 15};
    public static final int COUNTER_LEAP = 20;
    public static final int COUNTER_DOWN = 27;
    public static final int COUNTER_SHEATHE = 38;
    /** Thousand Cuts: how far its foes can be, how many, and how many cuts it makes among them, how far apart. */
    private static final double CUTS_RANGE = 12.0;
    private static final int CUTS_FOES = 6;
    public static final int CUTS = 8;
    public static final int CUTS_FROM = 8;
    public static final int CUTS_STEP = 4;
    public static final int CUTS_END = CUTS_FROM + CUTS * CUTS_STEP;
    public static final int CUTS_SHEATHE = 50;

    private Techniques() {
    }

    // Returning Blade

    static void hurl(ServerLevel level, ServerPlayer player, Abilities.Cast cast, int t) {
        LivingEntity focus = focus(level, cast);
        if (focus != null && t <= THROW_AT) {
            cast.facing = Abilities.toward(player, focus, cast.facing);
        }
        player.fallDistance = 0.0F;
        if (t == 0) {
            Abilities.push(player, Vec3.ZERO, 0.0);
            Abilities.sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8F, 1.2F);
        }
        if (t == 3) {
            Abilities.sound(level, player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.5F, 1.6F);
        }
        if (t == THROW_AT) {
            Vec3 way = cast.facing;
            if (focus != null) {
                Vec3 to = focus.position().add(0.0, focus.getBbHeight() * 0.5, 0.0).subtract(player.getEyePosition());
                way = to.lengthSqr() > 1.0E-4 ? Abilities.flat(to).normalize() : way;
            }
            level.addFreshEntity(new ThrownBlade(level, player, focus, way, player.getMainHandItem().copyWithCount(1),
                    cast.flow));
            Abilities.sound(level, player, SoundEvents.TRIDENT_THROW.value(), 1.0F, 1.1F);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.4F);
            Vec3 hand = player.position().add(way.scale(0.9)).add(0.0, 1.2, 0.0);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, hand.x, hand.y, hand.z, 1, 0.0, 0.0, 0.0, 0.0);
            // Thrown with the whole body: a step after it
            Abilities.push(player, way.scale(0.25), 0.0);
        }
    }

    // Riposte

    static void stance(ServerLevel level, ServerPlayer player, Abilities.Cast cast, int t) {
        if (t == 0) {
            Abilities.push(player, Vec3.ZERO, 0.0);
            Abilities.sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 0.8F);
            Abilities.sound(level, player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.3F, 2.0F);
        }
        if (t >= GUARD_FROM && t <= GUARD_TO && t % 3 == 0) {
            // The guard: a ring of light before them, faint and still
            Vec3 forward = cast.facing;
            Vec3 at = player.position().add(forward.scale(0.9)).add(0.0, 1.1, 0.0);
            for (int i = 0; i < 6; i++) {
                double a = Mth.TWO_PI * (i + t * 0.2) / 6;
                Vec3 off = new Vec3(-forward.z * Math.cos(a) * 0.7, Math.sin(a) * 0.7, forward.x * Math.cos(a) * 0.7);
                level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x + off.x, at.y + off.y, at.z + off.z, 1, 0.0, 0.0,
                        0.0, 0.0);
            }
        }
        if (t == GUARD_TO + 1) {
            Abilities.sound(level, player, SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.6F, 1.4F);
        }
    }

    /** A blow on a player in the Riposte's guard: turned aside, and the attacker countered if it can be reached. */
    static void guard(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Abilities.Cast cast = Abilities.ACTIVE.get(player.getUUID());
        if (cast == null || cast.ability != Ability.RIPOSTE
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        int t = (int) (player.level().getGameTime() - cast.start);
        if (t < GUARD_FROM || t > GUARD_TO || event.getSource().getEntity() == null) {
            return;
        }
        event.setCanceled(true);
        ServerLevel level = player.serverLevel();
        Vec3 spark = player.position().add(cast.facing.scale(0.7)).add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.CRIT, spark.x, spark.y, spark.z, 24, 0.2, 0.2, 0.2, 0.7);
        level.sendParticles(ParticleTypes.FLASH, spark.x, spark.y, spark.z, 1, 0.0, 0.0, 0.0, 0.0);
        Abilities.sound(level, player, SoundEvents.SHIELD_BLOCK, 1.0F, 0.8F);
        Abilities.sound(level, player, SoundEvents.ANVIL_LAND, 0.5F, 1.9F);
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player
                || !attacker.isAlive() || attacker.distanceTo(player) > 16.0F) {
            return;
        }
        // Into the counter
        Abilities.Cast counter = new Abilities.Cast(Ability.COUNTER, level.getGameTime());
        counter.focus = attacker.getId();
        counter.facing = Abilities.toward(player, attacker, cast.facing);
        counter.origin = player.position();
        counter.flow = cast.flow;
        Abilities.start(player, counter);
    }

    static void counter(ServerLevel level, ServerPlayer player, Abilities.Cast cast, int t) {
        LivingEntity focus = focus(level, cast);
        player.fallDistance = 0.0F;
        if (focus != null && t >= BLINK && (t < COUNTER_LEAP || t > COUNTER_DOWN + 2)) {
            cast.facing = Abilities.toward(player, focus, cast.facing);
        }
        Vec3 forward = cast.facing;
        if (t == 0) {
            Abilities.push(player, Vec3.ZERO, 0.0);
            Abilities.sound(level, player, SoundEvents.TRIDENT_RETURN, 1.0F, 0.6F);
            if (focus != null) {
                // Thrown off balance by the turned blow
                focus.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 5, false, false));
                focus.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1, false, false));
                focus.setDeltaMovement(forward.x * 0.3, 0.05, forward.z * 0.3);
                focus.hurtMarked = true;
            }
        }
        if (t == BLINK && focus != null) {
            // Gone, and behind it
            Vec3 way = Abilities.toward(player, focus, forward);
            Vec3 spot = open(level, player, focus.position(), way, focus.getBbWidth() * 0.5 + 1.3);
            if (spot != null) {
                trace(level, player.position(), spot);
                blink(player, spot, focus);
                cast.facing = way.scale(-1.0);
            }
            Abilities.sound(level, player, SoundEvents.ENDERMAN_TELEPORT, 0.6F, 1.8F);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 1.9F);
        }
        for (int i = 0; i < COUNTER_CUTS.length; i++) {
            if (t != COUNTER_CUTS[i]) {
                continue;
            }
            cast.blow = i == 0 ? 0 : i == 1 ? 2 : 1;
            for (LivingEntity target : Abilities.hitArc(level, player, cast, 3.4, 80.0, i == 2 ? 1.1F : 0.9F, 0.0F,
                    focus)) {
                if (i == 2 && target == focus && focus.getMaxHealth() < BladeStorm.BOSS) {
                    // The last of them throws it up
                    focus.setDeltaMovement(forward.x * 0.1, 0.9, forward.z * 0.1);
                    focus.hurtMarked = true;
                    cast.juggled = true;
                }
            }
            Abilities.sweepArc(level, player, cast.facing, 2.2, i == 1 ? -60.0 : 60.0, i == 1 ? 60.0 : -60.0,
                    i == 2 ? 0.6 : 0.0);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.1F + i * 0.15F);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_CRIT, 0.7F, 1.3F);
        }
        if (focus != null && cast.juggled && t > COUNTER_CUTS[2] + 1 && t < COUNTER_DOWN) {
            Vec3 aim = t < COUNTER_LEAP + 2
                    ? new Vec3(focus.getX(), cast.origin.y + 2.6, focus.getZ())
                    : player.position().add(cast.facing.scale(1.2 + focus.getBbWidth() * 0.5)).add(0.0, 0.4, 0.0);
            Abilities.hold(focus, aim, t < COUNTER_LEAP + 2 ? 0.3 : 0.55);
        }
        if (t == COUNTER_LEAP) {
            Vec3 along = cast.facing.scale(0.1);
            if (focus != null && cast.juggled) {
                Vec3 gap = Abilities.flat(focus.position().subtract(player.position()));
                along = gap.lengthSqr() > 1.0E-4 ? gap.normalize().scale(Mth.clamp(gap.length() - 1.4, 0.0, 4.0) / 4.1)
                        : along;
            }
            Abilities.push(player, along, 0.75);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F, 0.8F);
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 10, 0.4, 0.05,
                    0.4, 0.05);
        }
        if (t == COUNTER_DOWN - 2 || t == COUNTER_DOWN - 1) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x * 0.5, 0.02, motion.z * 0.5);
            player.hurtMarked = true;
        }
        if (t == COUNTER_DOWN) {
            // Cut down out of the air, the caster after it
            cast.blow = 3;
            if (focus != null && focus.distanceTo(player) < 5.0F) {
                Abilities.strike(level, player, cast, focus, 2.0F);
                if (focus.getMaxHealth() < BladeStorm.BOSS) {
                    focus.setDeltaMovement(forward.x * 0.2, -2.3, forward.z * 0.2);
                    focus.hurtMarked = true;
                }
            }
            Abilities.push(player, forward.scale(0.1), -1.6);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.6F);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.7F);
        }
        if (!cast.struck && t > COUNTER_DOWN && (player.onGround() || t >= COUNTER_DOWN + 6)) {
            cast.struck = true;
            Vec3 at = focus != null && focus.distanceTo(player) < 5.0F ? focus.position()
                    : player.position().add(forward.scale(1.5));
            level.sendParticles(ParticleTypes.CRIT, at.x, player.getY() + 0.5, at.z, 24, 0.6, 0.4, 0.6, 0.4);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, player.getY() + 0.2, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            Abilities.sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.6F);
            Abilities.sound(level, player, SoundEvents.ANVIL_LAND, 0.4F, 0.7F);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Abilities.Impact(player.getId(), at.x,
                    player.getY(), at.z, level.getGameTime(), 3.0F, true));
        }
        if (t == COUNTER_SHEATHE) {
            Abilities.sheathe(level, player, cast, 0.7F);
        }
    }

    // Thousand Cuts

    /** Picks the foes Thousand Cuts falls on, nearest first; whether there are any. */
    static boolean chain(ServerPlayer player, Abilities.Cast cast) {
        List<LivingEntity> foes = player.level().getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(CUTS_RANGE, 5.0, CUTS_RANGE),
                        entity -> Abilities.foe(player, entity) && entity.distanceTo(player) <= CUTS_RANGE
                                && player.hasLineOfSight(entity))
                .stream().sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(player))).limit(CUTS_FOES)
                .toList();
        if (foes.isEmpty()) {
            return false;
        }
        for (LivingEntity foe : foes) {
            cast.chain.add(foe.getId());
        }
        cast.focus = foes.get(0).getId();
        cast.facing = Abilities.toward(player, foes.get(0), cast.facing);
        // The way they first faced, kept to face again at the end
        cast.landing = cast.facing;
        return true;
    }

    static void cuts(ServerLevel level, ServerPlayer player, Abilities.Cast cast, int t) {
        player.fallDistance = 0.0F;
        if (t == 0) {
            Abilities.push(player, Vec3.ZERO, 0.0);
            Abilities.sound(level, player, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.8F);
            Abilities.sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 0.6F);
        }
        if (t < CUTS_SHEATHE) {
            // Time all but stopped for them
            for (int id : cast.chain) {
                if (level.getEntity(id) instanceof LivingEntity foe && foe.isAlive()) {
                    if (t == 0) {
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CUTS_SHEATHE + 6, 9, false,
                                false));
                        foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, CUTS_SHEATHE + 6, 0, false, false));
                    }
                    Vec3 motion = foe.getDeltaMovement();
                    foe.setDeltaMovement(motion.x * 0.1, Math.min(motion.y, 0.0) * 0.3, motion.z * 0.1);
                    foe.fallDistance = 0.0F;
                    foe.hurtMarked = true;
                }
            }
        }
        if (t > 1 && t < CUTS_FROM && t % 2 == 0) {
            // The stillness spreading out from them
            double radius = (t - 1) * 1.6;
            for (int i = 0; i < 24; i++) {
                double a = Mth.TWO_PI * i / 24;
                level.sendParticles(ParticleTypes.ENCHANTED_HIT, cast.origin.x + Math.cos(a) * radius, cast.origin.y + 0.2,
                        cast.origin.z + Math.sin(a) * radius, 1, 0.0, 0.02, 0.0, 0.0);
            }
        }
        if (t >= CUTS_FROM && t < CUTS_END && (t - CUTS_FROM) % CUTS_STEP == 0) {
            int n = (t - CUTS_FROM) / CUTS_STEP;
            LivingEntity foe = next(level, cast, n);
            if (foe == null) {
                return;
            }
            if (cast.focus != foe.getId()) {
                cast.focus = foe.getId();
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                        new Abilities.Focus(player.getId(), foe.getId()));
            }
            // Through it, a little off to one side or the other, to its far side
            Vec3 way = Abilities.toward(player, foe, cast.facing);
            Vec3 side = new Vec3(-way.z, 0.0, way.x).scale(n % 2 == 0 ? 0.7 : -0.7);
            Vec3 through = way.add(side).normalize();
            Vec3 spot = open(level, player, foe.position(), through, foe.getBbWidth() * 0.5 + 1.2);
            if (spot != null) {
                trace(level, player.position(), spot);
                blink(player, spot, foe);
            }
            cast.facing = through.scale(-1.0);
            cast.blow = n % 3;
            if (Abilities.strike(level, player, cast, foe, 0.75F)) {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, foe.getX(), foe.getY(0.5), foe.getZ(), 1, 0.0, 0.0,
                        0.0, 0.0);
            }
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.2F + n * 0.07F);
            Abilities.sound(level, player, SoundEvents.PLAYER_ATTACK_CRIT, 0.6F, 1.5F);
        }
        if (t == CUTS_END) {
            // Back where they began, facing the way they first faced, as though they never moved
            Vec3 at = cast.origin;
            trace(level, player.position(), at);
            cast.facing = cast.landing;
            float yaw = (float) (Mth.atan2(cast.facing.z, cast.facing.x) * Mth.RAD_TO_DEG) - 90.0F;
            player.connection.teleport(at.x, at.y, at.z, yaw, player.getXRot());
            player.setDeltaMovement(Vec3.ZERO);
            Abilities.sound(level, player, SoundEvents.ENDERMAN_TELEPORT, 0.4F, 2.0F);
        }
        if (t == CUTS_SHEATHE) {
            Abilities.sheathe(level, player, cast, 1.1F);
            Abilities.sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.8F);
            Abilities.sound(level, player, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.6F);
            for (int id : cast.chain) {
                if (level.getEntity(id) instanceof LivingEntity foe && foe.isAlive()) {
                    foe.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    Vec3 away = Abilities.flat(foe.position().subtract(player.position()));
                    away = away.lengthSqr() > 1.0E-4 ? away.normalize() : cast.facing;
                    foe.setDeltaMovement(away.scale(0.4).add(0.0, 0.3, 0.0));
                    foe.hurtMarked = true;
                }
            }
        }
    }

    /** The foe the given cut of Thousand Cuts falls on: round the chain in turn, passing over the fallen. */
    @Nullable
    private static LivingEntity next(ServerLevel level, Abilities.Cast cast, int n) {
        for (int i = 0; i < cast.chain.size(); i++) {
            int id = cast.chain.get((n + i) % cast.chain.size());
            if (level.getEntity(id) instanceof LivingEntity foe && foe.isAlive()) {
                return foe;
            }
        }
        return null;
    }

    // Shared

    @Nullable
    private static LivingEntity focus(ServerLevel level, Abilities.Cast cast) {
        return cast.focus >= 0 && level.getEntity(cast.focus) instanceof LivingEntity living && living.isAlive()
                ? living : null;
    }

    /**
     * Where the caster can stand the given distance beyond a point along a way, or nearer if a wall is in the way,
     * else null.
     */
    @Nullable
    private static Vec3 open(ServerLevel level, ServerPlayer player, Vec3 at, Vec3 way, double distance) {
        for (double d = distance; d >= 0.6; d -= 0.4) {
            for (double up : new double[]{0.0, 1.0, -1.0}) {
                Vec3 spot = at.add(way.scale(d)).add(0.0, up, 0.0);
                if (level.noCollision(player, player.getBoundingBox().move(spot.subtract(player.position())))) {
                    return spot;
                }
            }
        }
        return null;
    }

    /** Puts the caster at a spot in a blink, turned to face a foe. */
    private static void blink(ServerPlayer player, Vec3 spot, LivingEntity facing) {
        double dx = facing.getX() - spot.x;
        double dz = facing.getZ() - spot.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        player.connection.teleport(spot.x, spot.y, spot.z, yaw, player.getXRot());
        player.setYHeadRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
    }

    /** A streak of light where the caster went in a blink. */
    private static void trace(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = Math.max(4, (int) (from.distanceTo(to) * 3));
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(to, i / (double) steps).add(0.0, 1.0, 0.0);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 1, 0.05, 0.25, 0.05, 0.0);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1.0, from.z, 12, 0.3, 0.5, 0.3, 0.05);
    }
}
