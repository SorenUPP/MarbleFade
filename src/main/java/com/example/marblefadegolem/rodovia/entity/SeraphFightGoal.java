package com.example.marblefadegolem.rodovia.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Seraph's fight: she keeps her target at a middle distance and throws halos at it from her free left hand. Now and
 * then she instead turns her back, looks to the sky and sweeps that arm up, calling three spears that hunt it down,
 * or holds still with the arm raised to charge a circle of light under its feet. Once both hands are free she
 * throws four halos that cannot miss, calls twice the spears, charges circles sooner, and clasps her hands to
 * close a cage of lasers round it. Once serious she also blinks about it, firing a beam from each new spot, with two copies
 * of herself doing the same.
 */
final class SeraphFightGoal extends Goal {
    /** Ticks from raising the arm to the throw, and to lowering it again. */
    private static final int THROW = 16;
    private static final int DONE = 24;
    private static final int PAUSE = 30;
    /** The spear call: when the arm's sweep makes them, and when she has turned back. */
    private static final int SUMMON = 22;
    private static final int SUMMON_DONE = 46;
    /** Ticks between one call and the next, and before the first. */
    private static final int SPEAR_WAIT = 220;
    private static final int FIRST_SPEARS = 100;
    /** The circle: ticks her arm stays down after it goes off, between one and the next, and before the first. */
    private static final int SIGIL_AFTER = 12;
    private static final int SIGIL_WAIT = 300;
    private static final int FIRST_SIGIL = 200;
    /** Between one run of ground bursts and the next, and before the first. */
    private static final int BOOM_WAIT = 300;
    private static final int FIRST_BOOM = 160;
    /** The cage: from her hands meeting to parting, between one and the next, and before the first. */
    private static final int CAGE_DONE = SeraphCage.WARNING + SeraphCage.BURNING;
    private static final int CAGE_WAIT = 400;
    private static final int FIRST_CAGE = 60;
    /** The blinking beams: how many in a row, ticks for each, and between one run and the next. */
    private static final int SHOTS = 6;
    private static final int SHOT_TICKS = SeraphBeam.FIRE + 6;
    private static final int BEAM_WAIT = 400;
    private static final int FIRST_BEAM = 20;
    /** How far from the target she reappears. */
    private static final double BLINK_RANGE = 8.0;
    private static final double RANGE = 24.0;
    private static final double TOO_FAR = 12.0;
    private static final double TOO_NEAR = 6.0;
    /** Blocks a tick. */
    private static final double SPEED = 0.13;

    /** Root, third and fifth. */
    private static final float[] CHORD = {1.0F, 1.26F, 1.498F};

    private final Seraph seraph;
    private int wait;
    private int cast;
    private int spearWait;
    private boolean summoning;
    private int sigilWait;
    /** Ticks the circle now charging was given. */
    private int charge;
    /** The spot being charged, or null. */
    private Vec3 marked;
    private int cageWait;
    private boolean caging;
    private final SeraphBoom boom;
    private int boomWait;
    private boolean booming;
    private int beamWait;
    private int shots;
    private boolean beaming;
    /** The likenesses helping with the beams. */
    private final List<Seraph> copies = new ArrayList<>();

    SeraphFightGoal(Seraph seraph) {
        this.seraph = seraph;
        this.boom = new SeraphBoom(seraph);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.seraph.getTarget();
        return !this.seraph.hasFallen() && target != null && target.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.wait = 20;
        this.cast = 0;
        this.spearWait = FIRST_SPEARS;
        this.summoning = false;
        this.sigilWait = FIRST_SIGIL;
        this.marked = null;
        this.cageWait = FIRST_CAGE;
        this.caging = false;
        this.boomWait = FIRST_BOOM;
        this.booming = false;
        this.beamWait = FIRST_BEAM;
        this.beaming = false;
    }

    @Override
    public void stop() {
        this.seraph.gliding = false;
        this.seraph.setAttack(Seraph.RESTING);
        this.dismiss();
    }

    @Override
    public void tick() {
        LivingEntity target = this.seraph.getTarget();
        if (target == null) {
            return;
        }
        boolean sees = this.seraph.getSensing().hasLineOfSight(target);
        if (this.spearWait > 0) {
            this.spearWait--;
        }
        if (this.sigilWait > 0) {
            this.sigilWait--;
        }
        if (this.cageWait > 0 && this.seraph.isUnbound()) {
            this.cageWait--;
        }
        if (this.beamWait > 0 && this.seraph.isSerious()) {
            this.beamWait--;
        }
        if (this.boomWait > 0) {
            this.boomWait--;
        }
        if (this.booming) {
            this.erupt(target);
            return;
        }
        if (this.beaming) {
            this.volley(target);
            return;
        }
        if (this.caging) {
            this.hold(target);
            return;
        }
        if (this.marked != null) {
            this.channel();
            return;
        }
        if (this.summoning) {
            this.summon(target);
            return;
        }
        this.seraph.getLookControl().setLookAt(target, 30.0F, 40.0F);
        Vec3 to = target.position().subtract(this.seraph.position()).multiply(1.0, 0.0, 1.0);
        float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F;
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(), yaw, 12.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
        this.move(to, sees);

        if (this.cast == 0) {
            if (this.wait > 0) {
                this.wait--;
            } else if (sees && this.seraph.distanceTo(target) <= RANGE) {
                this.cast = 1;
                if (this.beamWait == 0 && this.seraph.isSerious()) {
                    this.beaming = true;
                    this.shots = 0;
                    this.cast = 0;
                    this.seraph.setAttack(Seraph.BEAMING);
                    return;
                }
                if (this.spearWait == 0) {
                    this.summoning = true;
                    this.seraph.setAttack(Seraph.CALLING_SPEARS);
                    this.seraph.playSound(SoundEvents.BEACON_ACTIVATE, 2.0F, 1.5F);
                    return;
                }
                if (this.sigilWait == 0) {
                    this.mark(target);
                    return;
                }
                if (this.boomWait == 0) {
                    this.booming = true;
                    this.boom.start();
                    this.cast = 0;
                    this.seraph.setAttack(Seraph.CHARGING_SIGIL);
                    return;
                }
                // Never on someone floating: they could not keep still
                if (this.cageWait == 0 && this.seraph.isUnbound() && !target.hasEffect(MobEffects.LEVITATION)) {
                    this.cage(target);
                    return;
                }
                this.seraph.setAttack(Seraph.THROWING_HALO);
                this.seraph.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.0F, 1.4F);
            }
            return;
        }
        this.cast++;
        if (this.cast < THROW) {
            this.gather();
        } else if (this.cast == THROW) {
            this.throwHalo(target);
        } else if (this.cast >= DONE) {
            this.cast = 0;
            this.wait = PAUSE;
            this.seraph.setAttack(Seraph.RESTING);
        }
    }

    /** Back turned on the target and hanging still, she calls the spears out of the sky. */
    private void summon(LivingEntity target) {
        this.cast++;
        Vec3 to = target.position().subtract(this.seraph.position());
        float away = (float) Math.toDegrees(Math.atan2(to.z, to.x)) + 90.0F;
        // Round she goes, and back again at the end
        float yaw = this.cast < SUMMON_DONE - 10 ? away : away + 180.0F;
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(), yaw, 18.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
        this.seraph.yHeadRot = this.seraph.getYRot();
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.gliding = false;
        this.seraph.setDeltaMovement(motion.x * 0.8, motion.y, motion.z * 0.8);

        if (this.cast == SUMMON) {
            this.callSpears(target);
        } else if (this.cast >= SUMMON_DONE) {
            this.cast = 0;
            this.summoning = false;
            this.wait = PAUSE;
            this.spearWait = SPEAR_WAIT;
            this.seraph.setAttack(Seraph.RESTING);
        }
    }

    /** Hanging still and watching them, she draws the lines that burst. */
    private void erupt(LivingEntity target) {
        this.seraph.gliding = false;
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.setDeltaMovement(motion.x * 0.8, motion.y, motion.z * 0.8);
        this.seraph.getLookControl().setLookAt(target, 60.0F, 60.0F);
        Vec3 to = target.position().subtract(this.seraph.position());
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(),
                (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F, 18.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
        if (this.boom.tick(target)) {
            this.booming = false;
            this.wait = PAUSE;
            this.boomWait = BOOM_WAIT;
            this.seraph.setAttack(Seraph.RESTING);
        }
    }

    /** Blink, take aim, fire; over and over, she and her copies together. */
    private void volley(LivingEntity target) {
        this.cast++;
        this.seraph.gliding = false;
        this.seraph.setDeltaMovement(Vec3.ZERO);
        if (this.cast == 1) {
            this.scatter(target);
        }
        this.seraph.getLookControl().setLookAt(target, 60.0F, 60.0F);
        this.copies.removeIf(Entity::isRemoved);
        this.pointAt(this.seraph, target);
        for (Seraph copy : this.copies) {
            this.pointAt(copy, target);
        }
        if (this.cast == 2) {
            this.seraph.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.0F, 1.8F);
        }
        if (this.cast >= SHOT_TICKS) {
            this.cast = 0;
            if (++this.shots >= SHOTS) {
                this.beaming = false;
                this.wait = PAUSE;
                this.beamWait = BEAM_WAIT;
                this.seraph.setAttack(Seraph.RESTING);
                this.dismiss();
            }
        }
    }

    /** Turns one of them square on to the target, holds it there once the line has locked, and fires. */
    private void pointAt(Seraph shooter, LivingEntity target) {
        if (this.cast < SeraphBeam.LOCK + 2) {
            Vec3 to = target.position().subtract(shooter.position());
            float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F;
            shooter.setYRot(yaw);
            shooter.yBodyRot = yaw;
            shooter.yHeadRot = yaw;
        }
        if (this.cast == 2) {
            shooter.level().addFreshEntity(new SeraphBeam(shooter, shooter.castingHand(0), target, shooter.level()));
        }
    }

    /** Sends her and her copies to new places round the target, a third of the circle apart. */
    private void scatter(LivingEntity target) {
        double start = this.seraph.getRandom().nextDouble() * Math.PI * 2;
        List<Vec3> taken = new ArrayList<>();
        Vec3 own = this.spot(this.seraph, target, start, taken);
        if (own != null) {
            this.vanish();
            this.seraph.teleportTo(own.x, own.y, own.z);
            this.vanish();
        }
        taken.add(own != null ? own : this.seraph.position());
        // The copies are made with the first blink, and a burst one is not replaced
        boolean summon = this.shots == 0;
        for (int i = 0; i < (summon ? 2 : this.copies.size()); i++) {
            Seraph copy = summon ? this.seraph.copy() : this.copies.get(i);
            Vec3 there = this.spot(copy, target, start + (i + 1) * Math.PI * 2 / 3, taken);
            if (there == null) {
                continue;
            }
            taken.add(there);
            if (summon) {
                copy.moveTo(there.x, there.y, there.z, this.seraph.getYRot(), 0.0F);
                copy.setAttack(Seraph.BEAMING);
                this.seraph.level().addFreshEntity(copy);
                this.copies.add(copy);
            } else {
                copy.teleportTo(there.x, there.y, there.z);
            }
        }
    }

    /**
     * A place near this angle round the target: not far up or down, with room, a clear line to the target, and well
     * away from the others. Null if there is none to be had.
     */
    private Vec3 spot(Seraph who, LivingEntity target, double wanted, List<Vec3> taken) {
        for (int attempt = 0; attempt < 16; attempt++) {
            // Strays further from the wanted angle the harder a place is to find
            double angle = wanted + (who.getRandom().nextDouble() - 0.5) * (0.6 + attempt * 0.4);
            Vec3 at = target.position().add(Math.cos(angle) * BLINK_RANGE, 1.5, Math.sin(angle) * BLINK_RANGE);
            Vec3 there = new Vec3(at.x, who.hoverHeight(at), at.z);
            if (Math.abs(there.y - target.getY()) > 5.0
                    || taken.stream().anyMatch(other -> other.distanceTo(there) < 4.0)
                    || !who.level().noCollision(who, who.getType().getDimensions().makeBoundingBox(there))
                    || who.level().clip(new ClipContext(there.add(0.0, 2.2, 0.0), target.getBoundingBox().getCenter(),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType()
                            != HitResult.Type.MISS) {
                continue;
            }
            return there;
        }
        return null;
    }

    private void dismiss() {
        for (Seraph copy : this.copies) {
            if (!copy.isRemoved()) {
                copy.burst();
            }
        }
        this.copies.clear();
    }

    /** The burst she leaves behind, and arrives in. */
    private void vanish() {
        if (this.seraph.level() instanceof ServerLevel level) {
            level.sendParticles(SeraphHalo.LIGHT, this.seraph.getX(), this.seraph.getY() + 1.5, this.seraph.getZ(),
                    40, 0.5, 0.9, 0.5, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.seraph.getX(), this.seraph.getY() + 1.5,
                    this.seraph.getZ(), 15, 0.2, 0.6, 0.2, 0.05);
        }
        this.seraph.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.5F, 1.6F);
    }

    private void cage(LivingEntity target) {
        this.caging = true;
        this.seraph.setAttack(Seraph.CASTING_CAGE);
        this.seraph.level().addFreshEntity(new SeraphCage(this.seraph, target, this.seraph.level()));
        this.seraph.playSound(SoundEvents.BEACON_ACTIVATE, 2.5F, 1.8F);
        this.sing();
    }

    /** Hangs with her hands clasped for as long as the cage burns, and does nothing else. */
    private void hold(LivingEntity target) {
        this.cast++;
        this.seraph.getLookControl().setLookAt(target, 30.0F, 40.0F);
        Vec3 to = target.position().subtract(this.seraph.position());
        float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F;
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(), yaw, 12.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.gliding = false;
        this.seraph.setDeltaMovement(motion.x * 0.8, motion.y, motion.z * 0.8);
        if (this.cast >= CAGE_DONE) {
            this.cast = 0;
            this.caging = false;
            this.wait = PAUSE;
            this.cageWait = CAGE_WAIT;
            this.seraph.setAttack(Seraph.RESTING);
        }
    }

    /** Draws the circle on the ground under where the target stands now. */
    private void mark(LivingEntity target) {
        Vec3 feet = target.position();
        HitResult ground = this.seraph.level().clip(new ClipContext(feet.add(0.0, 0.5, 0.0), feet.add(0.0, -12.0, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, target));
        this.marked = ground.getType() == HitResult.Type.MISS ? feet : ground.getLocation();
        this.seraph.setAttack(Seraph.CHARGING_SIGIL);
        this.charge = this.seraph.sigilCharge();
        this.seraph.level().addFreshEntity(
                new SeraphSigil(this.seraph, this.marked, this.charge, this.seraph.level()));
        this.seraph.playSound(SoundEvents.BEACON_ACTIVATE, 2.0F, 1.2F);
    }

    /** Hangs still, facing the circle, until it has gone off. */
    private void channel() {
        this.cast++;
        this.seraph.getLookControl().setLookAt(this.marked.x, this.marked.y + 1.0, this.marked.z, 30.0F, 40.0F);
        Vec3 to = this.marked.subtract(this.seraph.position());
        float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F;
        this.seraph.setYRot(Mth.approachDegrees(this.seraph.getYRot(), yaw, 12.0F));
        this.seraph.yBodyRot = this.seraph.getYRot();
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.gliding = false;
        this.seraph.setDeltaMovement(motion.x * 0.8, motion.y, motion.z * 0.8);
        if (this.cast >= this.charge + SIGIL_AFTER) {
            this.cast = 0;
            this.marked = null;
            this.wait = PAUSE;
            this.sigilWait = SIGIL_WAIT;
            this.seraph.setAttack(Seraph.RESTING);
        }
    }

    /** Three spears, fanned out above her, that launch one after another. */
    private void callSpears(LivingEntity target) {
        Vec3 toward = target.position().subtract(this.seraph.position()).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 across = new Vec3(-toward.z, 0.0, toward.x);
        Vec3 eyes = this.seraph.getEyePosition();
        boolean twice = this.seraph.isUnbound();
        int count = twice ? 6 : 3;
        for (int i = 0; i < count; i++) {
            // Spread from one side to the other, -1 to 1
            double side = 2.0 * i / (count - 1) - 1.0;
            // Six stand in two ranks, so they have room
            double height = twice ? (i % 2 == 0 ? 3.7 : 5.2) : (i == 1 ? 4.6 : 3.8);
            Vec3 at = this.seraph.position().add(across.scale(side * (twice ? 3.6 : 2.2))).add(0.0, height, 0.0);
            // Under a low ceiling they form below it
            HitResult roof = this.seraph.level().clip(new ClipContext(eyes, at, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this.seraph));
            if (roof.getType() != HitResult.Type.MISS) {
                at = eyes.lerp(roof.getLocation(), 0.7);
            }
            Vec3 facing = new Vec3(0.0, 1.0, 0.0).add(across.scale(side * 0.5)).add(toward.scale(0.35));
            this.seraph.level().addFreshEntity(new SeraphSpear(this.seraph, at, facing, target, 16 + (twice ? 5 : 7) * i,
                    this.seraph.level()));
        }
        this.seraph.playSound(SoundEvents.TRIDENT_RETURN, 2.0F, 1.6F);
        if (!this.seraph.isSerious()) {
            this.seraph.playSound(RodoviaRegistry.SERAPH_LAUGH.get(), 2.5F, 1.0F);
        }
        this.sing();
    }

    /** Closes in when far or out of sight, backs off when crowded, and otherwise hangs still. */
    private void move(Vec3 to, boolean sees) {
        double distance = to.length();
        Vec3 wanted = Vec3.ZERO;
        if (!sees || distance > TOO_FAR) {
            wanted = to.normalize().scale(SPEED);
        } else if (distance < TOO_NEAR) {
            wanted = to.normalize().scale(-SPEED);
        }
        Vec3 motion = this.seraph.getDeltaMovement();
        this.seraph.gliding = true;
        this.seraph.setDeltaMovement(Mth.lerp(0.12, motion.x, wanted.x), motion.y,
                Mth.lerp(0.12, motion.z, wanted.z));
    }

    /** Light drawn in round the raised hand, tighter as the throw comes. */
    private void gather() {
        if (this.seraph.level() instanceof ServerLevel level) {
            double radius = 0.6 * (1.0 - (double) this.cast / THROW) + 0.15;
            for (int side : this.hands()) {
                Vec3 hand = this.seraph.castingHand(side);
                for (int i = 0; i < 3; i++) {
                    double angle = this.cast * 0.7 + i * Mth.TWO_PI / 3;
                    level.sendParticles(SeraphHalo.LIGHT, hand.x + Math.cos(angle) * radius,
                            hand.y + Math.sin(angle) * radius, hand.z, 1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        }
    }

    /** Which hands are free to throw with: 1 her left, -1 her right. */
    private int[] hands() {
        return this.seraph.isUnbound() ? new int[] {1, -1} : new int[] {1};
    }

    private void throwHalo(LivingEntity target) {
        boolean following = this.seraph.isUnbound();
        double half = RodoviaRegistry.SERAPH_HALO.get().getHeight() * 0.5;
        for (int side : this.hands()) {
            Vec3 from = this.seraph.castingHand(side);
            // Never from the far side of a wall her arm reaches through
            if (this.seraph.level().clip(new ClipContext(this.seraph.getEyePosition(), from,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.seraph)).getType()
                    != HitResult.Type.MISS) {
                from = this.seraph.getEyePosition();
            }
            Vec3 aim = target.getBoundingBox().getCenter().subtract(from).normalize();
            // Two from each hand once both are free: they set off wide and curve back in
            for (int i = 0; i < (following ? 2 : 1); i++) {
                Vec3 way = following ? aim.yRot((0.3F + 0.35F * i) * side).add(0.0, 0.3 * i, 0.0).normalize() : aim;
                // The halo's box sits above its position
                SeraphHalo halo = new SeraphHalo(this.seraph, from.subtract(0.0, half, 0.0), way,
                        this.seraph.level());
                if (following) {
                    halo.follow(target);
                }
                this.seraph.level().addFreshEntity(halo);
            }
        }
        this.sing();
    }

    /** The sound of the throw: a high major chord of chimes over a beacon's hum and ringing crystal. */
    private void sing() {
        for (float pitch : CHORD) {
            this.seraph.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6F, pitch);
        }
        this.seraph.playSound(SoundEvents.BEACON_POWER_SELECT, 1.2F, 1.6F);
        this.seraph.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 1.2F);
    }
}
