package com.example.marblefadegolem.rodovia.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How Seraph's loose parts lag behind her movement. Each spring chases how fast she is going, overshoots a little
 * and settles, so starting, stopping and turning all carry through. Only the client uses it, for drawing.
 */
public class SeraphSway {
    /** The speeds that count as 1: blocks a tick level and upward, and degrees of turn a tick. */
    private static final float SPEED = 0.13F;
    private static final float RISE = 0.08F;
    private static final float TURN = 8.0F;

    /** A value on a spring: how stiff it is, and how much of its swing it keeps each tick. */
    public static final class Spring {
        private final float stiffness;
        private final float keep;
        private float value;
        private float last;
        private float speed;

        private Spring(float stiffness, float keep) {
            this.stiffness = stiffness;
            this.keep = keep;
        }

        private void pull(float target) {
            this.last = this.value;
            this.speed = (this.speed + (target - this.value) * this.stiffness) * this.keep;
            this.value += this.speed;
        }

        public float at(float partialTick) {
            return Mth.lerp(partialTick, this.last, this.value);
        }
    }

    /** Forward speed as felt by her trunk, her limbs, and her cloth and hair: each looser than the one before. */
    public final Spring body = new Spring(0.10F, 0.80F);
    public final Spring limbs = new Spring(0.07F, 0.85F);
    public final Spring cloth = new Spring(0.045F, 0.90F);
    /** Sideways speed (positive to her right), turning (positive to the right) and climbing. */
    public final Spring side = new Spring(0.06F, 0.86F);
    public final Spring turn = new Spring(0.06F, 0.86F);
    public final Spring rise = new Spring(0.08F, 0.84F);

    void tick(Vec3 moved, float bodyYaw, float turned) {
        Vec3 ahead = Vec3.directionFromRotation(0.0F, bodyYaw);
        float forward = clamp((float) (moved.x * ahead.x + moved.z * ahead.z) / SPEED);
        float right = clamp((float) (moved.z * ahead.x - moved.x * ahead.z) / SPEED);
        this.body.pull(forward);
        this.limbs.pull(forward);
        this.cloth.pull(forward);
        this.side.pull(right);
        this.turn.pull(clamp(turned / TURN));
        this.rise.pull(clamp((float) moved.y / RISE));
    }

    private static float clamp(float value) {
        return Mth.clamp(value, -1.5F, 1.5F);
    }
}
