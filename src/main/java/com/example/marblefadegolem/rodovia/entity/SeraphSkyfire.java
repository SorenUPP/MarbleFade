package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Anastasia's last resort. She rises into the sky and sends copies of herself out all round above the fight, which
 * fire red beams down at everyone in it, fly to new places and fire again, three times over. She hangs above it all
 * and then sinks back to her feet. A copy bursts at a blow, taking its beam with it.
 */
final class SeraphSkyfire {
    /** How high she hangs and how high her copies do, above the ground, and how far out from the fight they are. */
    private static final double SOAR = 10.0;
    private static final double HEIGHT = 6.0;
    private static final double WIDE = 9.0;
    private static final int COPIES = 6;
    private static final int WAVES = 3;
    /** Ticks to rise, for copies to fly to their places, and to sink back down. */
    private static final int RISE = 25;
    private static final int FLY = 14;
    private static final int SINK = 20;
    /**
     * Within a volley: when half of them take aim, and when the other half do. Far enough apart that the first
     * beam's grace does not shield anyone from the second.
     */
    private static final int FIRST_AIM = 2;
    private static final int SECOND_AIM = 14;
    private static final int VOLLEY = SECOND_AIM + SeraphBeam.FIRE + SeraphBeam.FADE;
    private static final int WAVE = FLY + VOLLEY;
    /** How far off a player can be and still be fired on. */
    private static final double REACH = 24.0;
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.55F, 0.02F, 0.04F), 1.6F);

    /** One copy and the leg of its flight it is on. */
    private static final class Gunner {
        private final Seraph who;
        private Vec3 from;
        private Vec3 to;
        private LivingEntity mark;

        private Gunner(Seraph who) {
            this.who = who;
        }
    }

    private final Seraph seraph;
    private final List<Gunner> gunners = new ArrayList<>();
    private Vec3 ground = Vec3.ZERO;
    private double height;
    private double turned;
    private int ticks;

    SeraphSkyfire(Seraph seraph) {
        this.seraph = seraph;
    }

    /** Takes off. False if there is no room overhead for it. */
    boolean start() {
        double clear = 0.0;
        while (clear < SOAR && this.seraph.level().noCollision(this.seraph,
                this.seraph.getBoundingBox().move(0.0, clear + 1.0, 0.0))) {
            clear += 1.0;
        }
        if (clear < 3.0) {
            return false;
        }
        this.ticks = 0;
        this.ground = this.seraph.position();
        this.height = this.seraph.getY() + clear;
        this.turned = this.seraph.getRandom().nextDouble() * Math.PI * 2;
        this.seraph.setNoGravity(true);
        this.seraph.setAttack(Seraph.SOARING);
        this.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2.5F, 0.6F);
        this.sound(SoundEvents.GHAST_SCREAM, 3.0F, 0.6F);
        return true;
    }

    /** True once she is back on her feet. */
    boolean tick(LivingEntity target) {
        this.ticks++;
        int since = this.ticks - RISE;
        if (since >= WAVES * WAVE) {
            return this.sink(since - WAVES * WAVE);
        }
        this.seraph.gliding = true;
        this.seraph.setDeltaMovement(0.0, (this.height - this.seraph.getY()) * 0.15, 0.0);
        face(this.seraph, target.position());
        ServerLevel level = (ServerLevel) this.seraph.level();
        // Blood drawn in to her as she directs it
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4 + this.ticks * 0.2;
            double out = 3.0 - (this.ticks % 10) * 0.28;
            level.sendParticles(BLOOD, this.seraph.getX() + Math.cos(angle) * out, this.seraph.getY() + 1.5,
                    this.seraph.getZ() + Math.sin(angle) * out, 1, 0.0, 0.2, 0.0, 0.0);
        }
        if (since < 0) {
            return false;
        }
        if (since == 0) {
            this.split();
        }
        int at = since % WAVE;
        if (at == 0) {
            this.place(target);
        }
        this.drive(level, at);
        return false;
    }

    /** Her copies come out of her. */
    private void split() {
        for (int i = 0; i < COPIES; i++) {
            Seraph copy = this.seraph.copy();
            copy.setFallState(Seraph.FALLEN);
            copy.setNoGravity(true);
            copy.setPos(this.seraph.position());
            this.seraph.level().addFreshEntity(copy);
            this.gunners.add(new Gunner(copy));
        }
        this.sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 3.0F, 0.6F);
    }

    /** Whoever she is after first, then any other players near. */
    private List<LivingEntity> victims(LivingEntity target) {
        List<LivingEntity> found = new ArrayList<>();
        found.add(target);
        for (Player player : this.seraph.level().players()) {
            if (player != target && player.isAlive() && !player.isCreative() && !player.isSpectator()
                    && player.distanceTo(this.seraph) <= REACH) {
                found.add(player);
            }
        }
        return found;
    }

    /** New places for all of them, part way round from the last, and someone for each to fire on. */
    private void place(LivingEntity target) {
        List<LivingEntity> victims = this.victims(target);
        Vec3 middle = Vec3.ZERO;
        for (LivingEntity victim : victims) {
            middle = middle.add(victim.position());
        }
        middle = middle.scale(1.0 / victims.size());
        this.turned += Math.PI * 2 / COPIES * (0.5 + this.seraph.getRandom().nextDouble() * 1.5);
        for (int i = 0; i < this.gunners.size(); i++) {
            Gunner gunner = this.gunners.get(i);
            if (!gunner.who.isAlive()) {
                continue;
            }
            double angle = this.turned + i * Math.PI * 2 / COPIES;
            // High and low in turn, and drawn in where a wall is in the way
            double up = HEIGHT + (i % 2) * 2.0;
            Vec3 there = middle.add(Math.cos(angle) * WIDE, up, Math.sin(angle) * WIDE);
            for (double wide = WIDE - 2.0; wide >= 1.0 && !this.seraph.level().noCollision(gunner.who,
                    gunner.who.getType().getDimensions().makeBoundingBox(there)); wide -= 2.0) {
                there = middle.add(Math.cos(angle) * wide, Math.min(up, wide), Math.sin(angle) * wide);
            }
            gunner.from = gunner.who.position();
            gunner.to = there;
            gunner.mark = victims.get(i % victims.size());
            gunner.who.setAttack(Seraph.SOARING);
        }
        this.sound(SoundEvents.ENDERMAN_TELEPORT, 2.0F, 0.6F);
    }

    /** Flies them to their places, then has them take aim and fire. */
    private void drive(ServerLevel level, int at) {
        for (int i = 0; i < this.gunners.size(); i++) {
            Gunner gunner = this.gunners.get(i);
            Seraph who = gunner.who;
            if (!who.isAlive() || gunner.to == null) {
                continue;
            }
            if (at < FLY) {
                double share = (at + 1.0) / FLY;
                // Quick off the mark, easing in
                who.setPos(gunner.from.lerp(gunner.to, share * (2.0 - share)));
                face(who, gunner.mark.position());
                level.sendParticles(BLOOD, who.getX(), who.getY() + 1.2, who.getZ(), 4, 0.25, 0.5, 0.25, 0.0);
                continue;
            }
            int volley = at - FLY;
            int aim = i % 2 == 0 ? FIRST_AIM : SECOND_AIM;
            if (volley < aim + SeraphBeam.LOCK) {
                face(who, gunner.mark.position());
                Vec3 to = gunner.mark.getBoundingBox().getCenter().subtract(who.castingHand(0));
                who.setXRot((float) Math.toDegrees(-Math.atan2(to.y, to.horizontalDistance())));
                who.setAttack(Seraph.BEAMING);
            }
            if (volley == aim) {
                SeraphBeam ray = new SeraphBeam(who, who.castingHand(0), gunner.mark, level);
                ray.redden();
                level.addFreshEntity(ray);
                if (i < 2) {
                    this.sound(SoundEvents.WARDEN_SONIC_CHARGE, 2.0F, 1.5F);
                }
            }
        }
    }

    /** Her copies go out, and she comes down to where she rose from. */
    private boolean sink(int since) {
        this.dismiss();
        this.seraph.setAttack(Seraph.RESTING);
        double share = Math.min(1.0, (since + 1.0) / SINK);
        this.seraph.setDeltaMovement(0.0, (this.ground.y - this.seraph.getY()) * Math.max(0.2, share), 0.0);
        if (share < 1.0) {
            return false;
        }
        this.stop();
        return true;
    }

    /** Called off, or over: nothing is left in the air. */
    void stop() {
        this.dismiss();
        this.seraph.setNoGravity(false);
        this.seraph.gliding = false;
    }

    private void dismiss() {
        for (Gunner gunner : this.gunners) {
            if (gunner.who.isAlive()) {
                gunner.who.burst();
            }
        }
        this.gunners.clear();
    }

    private static void face(Seraph who, Vec3 at) {
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - who.getZ(), at.x - who.getX())) - 90.0F;
        who.setYRot(yaw);
        who.yBodyRot = yaw;
        who.yHeadRot = yaw;
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.seraph.level().playSound(null, this.seraph.getX(), this.seraph.getY(), this.seraph.getZ(), sound,
                this.seraph.getSoundSource(), volume, pitch);
    }
}
