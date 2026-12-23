package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.SerpentTrail;
import com.example.marblefadegolem.thuylei.potential.TruePotential;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A player in the dragon's shape, as their serpent is drawn. The player is its head, and steers it: it faces where
 * they look. The body is a chain of links dragged along behind, each kept its length from the one before. In the air it
 * floats where it was left, holding its curves; out of the air it sinks under its own weight, and it lies over the
 * ground and whatever it is dragged across rather than passing through it.
 */
public class PlayerSerpent implements SerpentBody {
    /** The length of each link of the body, in blocks. */
    private static final double LINK = 0.4;
    /** How much of its motion each link keeps from one tick to the next, and how fast it sinks, flying or not. */
    private static final double DRIFT_FLYING = 0.55;
    private static final double DRIFT = 0.8;
    private static final double SINK = 0.06;
    /** Passes made each tick to bring every link back to its length. */
    private static final int PASSES = 3;

    private final SerpentTrail trail = new SerpentTrail();
    private final int links;
    private final Vec3[] points;
    private final Vec3[] last;
    private final Vec3[] before;
    private Player player;
    private float grounded;
    private boolean started;

    public PlayerSerpent(Player player) {
        this.player = player;
        double length = SerpentModel.length(TruePotential.SIZE) + 1.0;
        this.links = (int) Math.ceil(length / LINK) + 1;
        this.points = new Vec3[this.links];
        this.last = new Vec3[this.links];
        this.before = new Vec3[this.links];
    }

    /** Where the head is: the player, a little over their feet. */
    private Vec3 head(float partialTick) {
        return this.player.getPosition(partialTick).add(0.0, TruePotential.HEAD_UP, 0.0);
    }

    /** Client side, each tick: the head moves with the player, and the body is dragged after it. */
    public void tick(Player player) {
        this.player = player;
        Vec3 head = this.head(1.0F);
        if (!this.started) {
            // Laid out straight behind where they face, to settle from there
            Vec3 back = player.getLookAngle().multiply(1.0, 0.0, 1.0);
            back = back.lengthSqr() > 1.0E-4 ? back.normalize().scale(-LINK) : new Vec3(0.0, 0.0, LINK);
            for (int i = 0; i < this.links; i++) {
                this.points[i] = head.add(back.scale(i));
                this.last[i] = this.points[i];
                this.before[i] = this.points[i];
            }
            this.started = true;
        }
        for (int i = 0; i < this.links; i++) {
            this.before[i] = this.points[i];
        }
        boolean flying = player.getAbilities().flying;
        double drift = flying ? DRIFT_FLYING : DRIFT;
        double sink = flying ? 0.0 : SINK;
        this.points[0] = head;
        this.last[0] = head;
        for (int i = 1; i < this.links; i++) {
            Vec3 point = this.points[i];
            Vec3 moved = point.subtract(this.last[i]).scale(drift);
            this.last[i] = point;
            this.points[i] = point.add(moved).add(0.0, -sink, 0.0);
        }
        Level level = player.level();
        for (int pass = 0; pass < PASSES; pass++) {
            for (int i = 1; i < this.links; i++) {
                Vec3 off = this.points[i].subtract(this.points[i - 1]);
                double length = off.length();
                Vec3 way = length > 1.0E-6 ? off.scale(1.0 / length) : new Vec3(0.0, -1.0, 0.0);
                this.points[i] = this.points[i - 1].add(way.scale(LINK));
                this.points[i] = this.rest(level, this.points[i], this.radius(i));
            }
        }
        this.trail.push(head, 0.0F, player.getLookAngle());
        this.grounded += ((player.onGround() ? 1.0F : 0.0F) - this.grounded) * 0.15F;
    }

    /** About how thick the body is at the given link: broad at the chest, thin at the tail. */
    private double radius(int link) {
        double along = (double) link / (this.links - 1);
        return Mth.lerp(along, 0.45, 0.12);
    }

    /** Lifts a point of the body out of anything solid it has sunk into, to lie on top of it. */
    private Vec3 rest(Level level, Vec3 point, double radius) {
        BlockPos under = BlockPos.containing(point.x, point.y - radius, point.z);
        VoxelShape shape = level.getBlockState(under).getCollisionShape(level, under);
        if (shape.isEmpty()) {
            return point;
        }
        double top = under.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        // Only out of what it is in, not up onto what it merely brushes the side of
        if (point.y - radius < top && top - (point.y - radius) < 1.2) {
            return new Vec3(point.x, top + radius, point.z);
        }
        return point;
    }

    public boolean isEmpty() {
        return !this.started;
    }

    @Override
    public float size() {
        return TruePotential.SIZE;
    }

    @Override
    public Vec3 origin(float partialTick) {
        return this.player.getPosition(partialTick);
    }

    /**
     * Measured from the middle of the body as the model counts it. Ahead of the head is the way they look; behind it,
     * the chain.
     */
    @Override
    public Vec3 along(double arc, float partialTick) {
        Vec3 head = this.head(partialTick);
        double behind = arc + SerpentModel.head(TruePotential.SIZE);
        if (behind <= 0.0 || !this.started) {
            return head.add(this.player.getViewVector(partialTick).scale(-behind));
        }
        double index = behind / LINK;
        int i = (int) index;
        if (i >= this.links - 1) {
            Vec3 end = this.at(this.links - 1, partialTick);
            Vec3 way = end.subtract(this.at(this.links - 2, partialTick));
            way = way.lengthSqr() > 1.0E-9 ? way.normalize() : new Vec3(0.0, 0.0, 1.0);
            return end.add(way.scale((index - (this.links - 1)) * LINK));
        }
        return this.at(i, partialTick).lerp(this.at(i + 1, partialTick), index - i);
    }

    /** A link between the last tick and this one; the first is always the head. */
    private Vec3 at(int link, float partialTick) {
        if (link == 0) {
            return this.head(partialTick);
        }
        return this.before[link].lerp(this.points[link], partialTick);
    }

    @Override
    public Vec3 heading(float partialTick) {
        return this.player.getViewVector(partialTick);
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

    /** Thrown open while lightning pours out of it, then shut again. */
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
        return t < 3.0F ? Math.min(1.0F, t / 2.0F + 0.5F) : 1.0F - (t - 3.0F) / 7.0F;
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
