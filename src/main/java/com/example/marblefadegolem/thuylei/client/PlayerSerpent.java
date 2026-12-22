package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.SerpentTrail;
import com.example.marblefadegolem.thuylei.potential.TruePotential;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A player in the dragon's shape, as their serpent is drawn: strung along where they have flown, eyes where they look. */
public class PlayerSerpent implements SerpentBody {
    private final SerpentTrail trail = new SerpentTrail();
    private Player player;
    private float grounded;

    public PlayerSerpent(Player player) {
        this.player = player;
    }

    /** Client side, each tick: where the middle of the body is now. */
    public void tick(Player player) {
        this.player = player;
        Vec3 look = player.getLookAngle();
        this.trail.push(player.position().add(0.0, TruePotential.BODY_UP, 0.0), 0.0F, look.multiply(1.0, 0.4, 1.0));
        this.grounded += ((player.onGround() ? 1.0F : 0.0F) - this.grounded) * 0.15F;
    }

    public boolean isEmpty() {
        return this.trail.isEmpty();
    }

    @Override
    public float size() {
        return TruePotential.SIZE;
    }

    @Override
    public Vec3 origin(float partialTick) {
        return this.player.getPosition(partialTick);
    }

    @Override
    public Vec3 along(double arc, float partialTick) {
        return this.trail.along(this.origin(partialTick).add(0.0, TruePotential.BODY_UP, 0.0), arc, partialTick);
    }

    @Override
    public Vec3 heading(float partialTick) {
        return this.trail.heading(partialTick);
    }

    @Override
    public float age(float partialTick) {
        return this.player.tickCount + partialTick;
    }

    @Override
    public float cycle(float partialTick) {
        return this.trail.cycle(partialTick);
    }

    @Override
    public float climb() {
        return this.trail.climb();
    }

    @Override
    public float glide() {
        return this.trail.glide();
    }

    @Override
    public float dive() {
        return this.trail.dive();
    }

    @Override
    public float grounded() {
        return this.grounded;
    }

    @Override
    public float seated() {
        return 0.0F;
    }

    @Override
    public float flare() {
        return 0.0F;
    }

    /** Thrown open with each bolt, then shut again. */
    @Override
    public float gape(float partialTick) {
        Long thrown = TruePotential.THROWN.get(this.player.getId());
        if (thrown == null) {
            return 0.0F;
        }
        float t = this.player.level().getGameTime() - thrown + partialTick;
        if (t < 0.0F || t > 10.0F) {
            return 0.0F;
        }
        return t < 3.0F ? t / 3.0F : 1.0F - (t - 3.0F) / 7.0F;
    }

    @Override
    public float rear(float partialTick) {
        return 0.0F;
    }

    @Override
    public float glow(float partialTick) {
        return Mth.clamp(0.25F + this.gape(partialTick), 0.0F, 1.0F);
    }

    @Override
    public Vec3 lookAt(float partialTick) {
        return this.player.getEyePosition(partialTick).add(this.player.getViewVector(partialTick).scale(12.0));
    }

    @Override
    public double lookReach() {
        return 100.0;
    }

    @Override
    public Level level() {
        return this.player.level();
    }
}
