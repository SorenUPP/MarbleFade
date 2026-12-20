package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The line the dive flies, worked out the same way on both sides from where it burst out and where it is to strike:
 * up and round, high over the spot, then down onto it.
 */
public final class DragonPath {
    /** Ticks after the burst: when the spot is settled, and when the head reaches it. */
    public static final int LOCK = 40;
    public static final int IMPACT = 58;
    /** How fast the body pours into the ground after the head, in blocks a tick. */
    private static final double SWALLOW = 2.2;
    private static final int PER_TICK = 4;
    private static final int[] DIVE = {0, 12, 24, 34, 44, IMPACT};
    private final int end;
    private final Vec3[] points;
    private final double[] arcs;

    private DragonPath(Vec3[] keys, int[] times) {
        this.end = times[times.length - 1];
        this.points = new Vec3[this.end * PER_TICK + 1];
        this.arcs = new double[this.points.length];
        for (int i = 0; i < this.points.length; i++) {
            this.points[i] = spline(keys, times, i / (double) PER_TICK);
            this.arcs[i] = i == 0 ? 0.0 : this.arcs[i - 1] + this.points[i].distanceTo(this.points[i - 1]);
        }
    }

    public static DragonPath dive(Vec3 burst, Vec3 strike) {
        Vec3 flat = strike.subtract(burst).multiply(1.0, 0.0, 1.0);
        Vec3 ahead = flat.lengthSqr() > 0.01 ? flat.normalize() : new Vec3(0.0, 0.0, 1.0);
        Vec3 side = new Vec3(-ahead.z, 0.0, ahead.x);
        Vec3[] keys = {
                burst,
                burst.add(side.scale(6.0)).add(0.0, 6.0, 0.0),
                strike.add(ahead.scale(7.0)).add(side.scale(2.0)).add(0.0, 13.0, 0.0),
                strike.add(side.scale(-8.0)).add(0.0, 15.0, 0.0),
                strike.add(ahead.scale(-9.0)).add(0.0, 12.0, 0.0),
                strike};
        return new DragonPath(keys, DIVE);
    }

    /** A smooth curve through the keys, each reached on its tick. */
    private static Vec3 spline(Vec3[] keys, int[] times, double tick) {
        int i = 0;
        while (i < times.length - 2 && tick > times[i + 1]) {
            i++;
        }
        double t = Mth.clamp((tick - times[i]) / (times[i + 1] - times[i]), 0.0, 1.0);
        Vec3 a = keys[Math.max(0, i - 1)];
        Vec3 b = keys[i];
        Vec3 c = keys[i + 1];
        Vec3 d = keys[Math.min(keys.length - 1, i + 2)];
        Vec3 first = c.subtract(a).scale(0.5);
        Vec3 second = d.subtract(b).scale(0.5);
        double t2 = t * t;
        double t3 = t2 * t;
        return b.scale(2 * t3 - 3 * t2 + 1).add(first.scale(t3 - 2 * t2 + t))
                .add(c.scale(-2 * t3 + 3 * t2)).add(second.scale(t3 - t2));
    }

    /** How far along the line the head has got. After the impact it carries on, and whatever passes the end is gone. */
    public double headArc(double tick) {
        double end = this.arcs[this.arcs.length - 1];
        if (tick >= this.end) {
            return end + (tick - this.end) * SWALLOW;
        }
        double at = Mth.clamp(tick, 0.0, this.end) * PER_TICK;
        int i = Math.min((int) at, this.arcs.length - 2);
        return Mth.lerp(at - i, this.arcs[i], this.arcs[i + 1]);
    }

    public double length() {
        return this.arcs[this.arcs.length - 1];
    }

    /** The point that far along the line. */
    public Vec3 at(double arc) {
        int low = 0;
        int high = this.arcs.length - 1;
        while (high - low > 1) {
            int middle = (low + high) / 2;
            if (this.arcs[middle] > arc) {
                high = middle;
            } else {
                low = middle;
            }
        }
        double span = this.arcs[high] - this.arcs[low];
        double share = span > 1.0E-6 ? Mth.clamp((arc - this.arcs[low]) / span, 0.0, 1.0) : 0.0;
        return this.points[low].lerp(this.points[high], share);
    }
}
