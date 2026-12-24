package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The line a serpent's body is strung along, the places the middle of it has been one a tick, newest
 * first, with the way it faces and how it feels its flight, each eased so that the body changes what it does smoothly.
 */
public class SerpentTrail {
    /** The most places it remembers. */
    private static final int LENGTH = 400;

    private final Deque<Vec3> points = new ArrayDeque<>();
    private Vec3 heading = new Vec3(0.0, 0.0, -1.0);
    private Vec3 headingO = this.heading;
    private float cycle;
    private float cycleO;
    private float climb;
    private float glide;
    private float dive;

    /**
     * Adds where it is now. When it hardly moves, it turns to face the given way instead, if one is given; the flare
     * counts as climbing, for a serpent throwing itself up to land.
     */
    public void push(Vec3 at, float flare, @Nullable Vec3 still) {
        this.headingO = this.heading;
        this.points.addFirst(at);
        this.feel(flare);
        if (this.points.size() > LENGTH) {
            this.points.removeLast();
        }
        Vec3[] last = this.points.toArray(new Vec3[Math.min(this.points.size(), 8)]);
        Vec3 along = last.length > 6 && last[6] != null ? last[0].subtract(last[6]).multiply(1.0, 0.4, 1.0) : Vec3.ZERO;
        if (along.lengthSqr() > 0.01) {
            // Eased toward the new way rather than snapped to it
            this.heading = this.heading.lerp(along.normalize(), 0.35).normalize();
        } else if (still != null && still.lengthSqr() > 1.0E-4) {
            this.heading = this.heading.lerp(still.normalize(), 0.2).normalize();
        }
    }

    /** Turns it toward the given way whether it moves or not, at the given rate each tick. */
    public void face(Vec3 way, float rate) {
        if (way.lengthSqr() > 1.0E-6) {
            this.heading = this.heading.lerp(way.normalize(), rate).normalize();
        }
    }

    /** Whether the given place is further than the given distance from where it last was. */
    public boolean jumped(Vec3 at, double distance) {
        Vec3 last = this.points.peekFirst();
        return last != null && last.distanceToSqr(at) > distance * distance;
    }

    /** Forgets where it has been, so that its body runs straight back from the given way it now faces. */
    public void reset(Vec3 facing) {
        this.points.clear();
        if (facing.lengthSqr() > 1.0E-6) {
            this.heading = facing.normalize();
            this.headingO = this.heading;
        }
    }

    /** Whether it remembers nowhere at all yet. */
    public boolean blank() {
        return this.points.isEmpty();
    }

    public boolean isEmpty() {
        return this.points.size() < 2;
    }

    /**
     * Where it is the given number of blocks along its body from the middle of it, which is drawn at the given place:
     * negative is ahead of it, and past what it remembers the body runs straight back.
     */
    public Vec3 along(Vec3 here, double arc, float partialTick) {
        Vec3 facing = this.heading(partialTick);
        if (arc <= 0.0) {
            return here.add(facing.scale(-arc));
        }
        Vec3 from = here;
        double left = arc;
        Vec3 direction = facing.scale(-1.0);
        // The newest point is where it is at the end of this tick, ahead of where it is drawn: start behind it
        boolean first = true;
        for (Vec3 point : this.points) {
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

    private void feel(float flare) {
        Vec3 velocity = Vec3.ZERO;
        int i = 0;
        Vec3 newest = null;
        for (Vec3 point : this.points) {
            if (i == 0) {
                newest = point;
            } else if (i == 4) {
                velocity = newest.subtract(point).scale(0.25);
                break;
            }
            i++;
        }
        float rising = (float) velocity.y;
        this.climb += (Math.max(Mth.clamp((rising - 0.05F) / 0.25F, 0.0F, 1.0F), flare) - this.climb) * 0.1F;
        this.glide += (Mth.clamp((-rising - 0.08F) / 0.3F, 0.0F, 1.0F) - this.glide) * 0.08F;
        this.dive += (Mth.clamp((-rising - 0.45F) / 0.35F, 0.0F, 1.0F) - this.dive) * 0.12F;
        this.cycleO = this.cycle;
        // Hard, quick strokes climbing, slow ones gliding, all but still in a dive
        this.cycle += (0.1F + 0.08F * this.climb) * (1.0F - 0.75F * this.glide) * (1.0F - 0.8F * this.dive);
    }

    /** How far along its swimming stroke it is. */
    public float cycle(float partialTick) {
        return Mth.lerp(partialTick, this.cycleO, this.cycle);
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

    /** The way it faces, between the last tick and this one. */
    public Vec3 heading(float partialTick) {
        Vec3 between = this.headingO.lerp(this.heading, partialTick);
        return between.lengthSqr() > 1.0E-6 ? between.normalize() : this.heading;
    }
}
