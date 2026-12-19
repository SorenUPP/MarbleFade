package com.example.marblefadegolem.glacier.world;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

/**
 * The dragon wound about the mountain: its tail lies at the foot in the north west, its body climbs once round between
 * the turns of the road, and its head rears over the northern rim to look down on the arena. It is charcoal and grey, veined with the colours of lava.
 */
public class DragonPiece extends StructurePiece {
    private static final int REACH = 116;
    /** How far below the road it runs, at the same bearing. */
    private static final double UNDER_ROAD = 40.0;
    /** Where along its climb the tail begins and the neck leaves the mountain, in turns from due south. */
    private static final double TAIL = 0.38;
    private static final double NECK = 1.38;
    private static final double GIRTH = 7.0;

    private enum Part { SCALE, PLATE, BELLY, EMBER, GLOW, TOOTH, EYE, PUPIL, MAW, BONE }

    /** A ball of one part of the beast. */
    private record Ball(double x, double y, double z, double r, Part part) {
    }

    private final BlockPos foot;
    private final List<Ball> balls = new ArrayList<>();

    public DragonPiece(BlockPos foot) {
        super(GlacierRegistry.CALDERA_DRAGON.get(), 0, new BoundingBox(foot.getX() - REACH, foot.getY() - 8,
                foot.getZ() - REACH, foot.getX() + REACH, foot.getY() + CalderaStructure.RISE + 64, foot.getZ() + REACH));
        this.foot = foot;
        this.shape();
    }

    public DragonPiece(CompoundTag tag) {
        super(GlacierRegistry.CALDERA_DRAGON.get(), tag);
        this.foot = BlockPos.of(tag.getLong("Foot"));
        this.shape();
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Foot", this.foot.asLong());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (Ball ball : this.balls) {
            int x0 = Math.max(box.minX(), Mth.floor(ball.x - ball.r));
            int x1 = Math.min(box.maxX(), Mth.ceil(ball.x + ball.r));
            int z0 = Math.max(box.minZ(), Mth.floor(ball.z - ball.r));
            int z1 = Math.min(box.maxZ(), Mth.ceil(ball.z + ball.r));
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = Mth.floor(ball.y - ball.r); y <= Mth.ceil(ball.y + ball.r); y++) {
                        double dx = x - ball.x;
                        double dy = y - ball.y;
                        double dz = z - ball.z;
                        if (dx * dx + dy * dy + dz * dz <= ball.r * ball.r && !level.isOutsideBuildHeight(at.set(x, y, z))) {
                            level.setBlock(at, this.block(ball.part, x, y, z).defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
    }

    /** Charcoal and grey from nose to tail, with the red and orange of lava breaking through. */
    private Block block(Part part, int x, int y, int z) {
        // Scales in rows, two shades of them
        boolean shade = Math.floorMod(x + 2 * y + z, 5) < 2;
        return switch (part) {
            case SCALE -> shade ? Blocks.GRAY_CONCRETE : Blocks.BLACK_CONCRETE;
            case PLATE -> shade ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.POLISHED_ANDESITE;
            case BELLY -> Math.floorMod(x - z + y, 5) == 0 ? Blocks.MAGMA_BLOCK : Blocks.GRAY_CONCRETE;
            case EMBER -> shade ? Blocks.ORANGE_TERRACOTTA : Blocks.RED_CONCRETE;
            case GLOW -> Blocks.ORANGE_CONCRETE;
            case TOOTH -> Blocks.QUARTZ_BLOCK;
            case EYE -> Blocks.SHROOMLIGHT;
            case MAW -> Blocks.MAGMA_BLOCK;
            case PUPIL, BONE -> Blocks.BLACK_CONCRETE;
        };
    }

    private void ball(Vec3 at, double r, Part part) {
        this.balls.add(new Ball(at.x, at.y, at.z, r, part));
    }

    /** A thick tapering stroke from one point to another. */
    private void limb(Vec3 from, Vec3 to, double r0, double r1, Part part) {
        int steps = (int) (from.distanceTo(to) * 1.6) + 1;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            this.ball(from.lerp(to, t), Mth.lerp(t, r0, r1), part);
        }
    }

    /** A point by bearing (90 is south), distance from the middle and height above the foot. */
    private Vec3 polar(double degrees, double out, double up) {
        double a = Math.toRadians(degrees);
        return new Vec3(this.foot.getX() + Math.cos(a) * out, this.foot.getY() + up, this.foot.getZ() + Math.sin(a) * out);
    }

    /** The middle of the body where it has climbed this many turns. */
    private Vec3 coil(double turns, double girth) {
        double height = 3.0 + (CalderaStructure.RISE - 3.0) * turns - UNDER_ROAD + 2.5 * Math.sin(turns * 22.0);
        return this.polar(90.0 + 360.0 * turns, MountainPiece.radius((int) Math.max(0.0, height)) + girth * 0.55, height);
    }

    private void shape() {
        double floor = CalderaStructure.RISE;
        List<Vec3> spine = new ArrayList<>();
        List<Double> girths = new ArrayList<>();
        for (double t = TAIL; t <= NECK; t += 0.0016) {
            double girth = Math.min(GIRTH, 1.2 + (t - TAIL) * 17.0);
            spine.add(this.coil(t, girth));
            girths.add(girth);
        }
        // The neck: off the mountain's shoulder, up, and over the northern rim
        Vec3 from = spine.get(spine.size() - 1);
        Vec3 lift = this.polar(248.0, 90.0, floor + 24.0);
        Vec3 crest = this.polar(266.0, 82.0, floor + 50.0);
        Vec3 head = this.polar(270.0, 61.0, floor + 37.0);
        for (int i = 1; i <= 110; i++) {
            double t = i / 110.0;
            double s = 1.0 - t;
            spine.add(from.scale(s * s * s).add(lift.scale(3 * s * s * t)).add(crest.scale(3 * s * t * t)).add(head.scale(t * t * t)));
            girths.add(GIRTH - 1.5 * t);
        }
        for (int i = 0; i < spine.size(); i++) {
            this.ball(spine.get(i), girths.get(i), Part.SCALE);
        }
        this.hide(spine, girths);
        this.lines(spine, girths);
        this.marks(spine, girths);
        this.mane(spine, girths, spine.size() - 110);
        this.tail(spine.get(0), spine.get(12));
        for (double t : new double[] {0.6, 0.82, 1.06, 1.3}) {
            this.leg(t);
        }
        this.head(head);
    }

    /** What covers the body: rows of raised scales, the belly's plates, the spines at its sides and the finned crest. */
    private void hide(List<Vec3> spine, List<Double> girths) {
        int row = 0;
        Vec3 lastCrest = null;
        for (int i = 4; i + 1 < spine.size(); i += 4, row++) {
            Vec3 at = spine.get(i);
            double girth = girths.get(i);
            Vec3[] frame = this.frame(spine, i);
            Vec3 along = frame[0];
            Vec3 away = frame[1];
            Vec3 up = frame[2];
            // Scales, each row set half a step from the last
            for (int k = -3; k <= 2; k++) {
                double angle = Math.toRadians(k * 34.0 + (row % 2 == 0 ? 0.0 : 17.0));
                Vec3 face = away.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                this.ball(at.add(face.scale(girth * 0.86)), girth * 0.2, (row + k & 1) == 0 ? Part.PLATE : Part.SCALE);
            }
            // The belly: one ridged plate after another
            Vec3 under = away.scale(0.6).subtract(up.scale(0.8));
            this.ball(at.add(under.scale(girth * 0.55)), girth * 0.62, Part.BELLY);
            if (row % 2 == 1 && girth > 3.0) {
                // A bright rim to every other plate, and a lesser spine between the great ones
                Vec3 low = at.add(under.scale(girth * 1.17));
                this.limb(low.add(up.scale(girth * 0.2)).add(away.scale(girth * 0.12)),
                        low.subtract(up.scale(girth * 0.2)).subtract(away.scale(girth * 0.22)), 0.65, 0.65, Part.GLOW);
                Vec3 side = at.add(away.scale(girth * 0.9)).add(up.scale(girth * 0.3));
                this.limb(side, side.add(away.scale(girth * 0.38)).subtract(along.scale(girth * 0.3)), 0.8, 0.3, Part.EMBER);
            }
            if (row % 2 == 0 && girth > 3.0) {
                Vec3 low = at.add(under.scale(girth * 1.05));
                this.limb(low.add(up.scale(girth * 0.25)), low.subtract(up.scale(girth * 0.25)).subtract(away.scale(girth * 0.3)),
                        0.8, 0.8, Part.EMBER);
                // A spine standing out from the flank
                Vec3 side = at.add(away.scale(girth * 0.95));
                Vec3 point = side.add(away.scale(girth * 0.55)).subtract(along.scale(girth * 0.5));
                this.limb(side, point, girth * 0.14, 0.3, Part.EMBER);
                this.ball(point, 0.6, Part.GLOW);
            }
            // The crest: tall and short spines by turns, with a sail of hide between them
            if (i >= 16 && row % 2 == 0) {
                double tall = girth * (row % 4 == 0 ? 1.15 : 0.7);
                Vec3 root = at.add(up.scale(girth * 0.85)).add(away.scale(girth * 0.3));
                Vec3 tip = root.add(up.scale(tall)).add(away.scale(tall * 0.35)).subtract(along.scale(tall * 0.6));
                this.limb(root, tip, girth * 0.22, 0.3, Part.EMBER);
                this.limb(root.lerp(tip, 0.72), tip, 0.7, 0.4, Part.GLOW);
                Vec3 middle = root.lerp(tip, 0.55);
                if (lastCrest != null && lastCrest.distanceTo(middle) < girth * 2.5) {
                    for (int s = 0; s <= 8; s++) {
                        Vec3 edge = lastCrest.lerp(middle, s / 8.0);
                        this.limb(edge, edge.subtract(up.scale(tall * 0.4)), 0.7, 0.7, Part.PLATE);
                    }
                }
                lastCrest = middle;
            }
        }
    }

    /** Unbroken seams of orange running the length of the body, along each shoulder of the back and where the belly begins. */
    private void lines(List<Vec3> spine, List<Double> girths) {
        for (int i = 8; i + 1 < spine.size(); i++) {
            Vec3 at = spine.get(i);
            double girth = girths.get(i);
            if (girth < 3.0) {
                continue;
            }
            Vec3[] frame = this.frame(spine, i);
            for (double degrees : new double[] {48.0, -24.0}) {
                double angle = Math.toRadians(degrees);
                Vec3 face = frame[1].scale(Math.cos(angle)).add(frame[2].scale(Math.sin(angle)));
                this.ball(at.add(face.scale(girth * 1.02)), 0.85, Part.GLOW);
            }
        }
    }

    /** The way the body runs at one point, then the way out from the rock and the way up, all square to each other. */
    private Vec3[] frame(List<Vec3> spine, int i) {
        Vec3 at = spine.get(i);
        Vec3 along = spine.get(i + 1).subtract(at).normalize();
        Vec3 away = new Vec3(at.x - this.foot.getX(), 0.0, at.z - this.foot.getZ()).normalize();
        away = away.subtract(along.scale(away.dot(along))).normalize();
        Vec3 up = along.cross(away).normalize();
        return new Vec3[] {along, away, up.y < 0.0 ? up.scale(-1.0) : up};
    }

    /** A row of diamonds down the flank, between the two seams: red hearts with orange points. */
    private void marks(List<Vec3> spine, List<Double> girths) {
        for (int i = 20; i + 1 < spine.size(); i += 14) {
            double girth = girths.get(i);
            if (girth < 5.0) {
                continue;
            }
            Vec3[] frame = this.frame(spine, i);
            double angle = Math.toRadians(12.0);
            Vec3 face = frame[1].scale(Math.cos(angle)).add(frame[2].scale(Math.sin(angle)));
            Vec3 heart = spine.get(i).add(face.scale(girth * 1.05));
            this.ball(heart, 1.5, Part.EMBER);
            for (Vec3 point : new Vec3[] {frame[0].scale(2.3), frame[0].scale(-2.3), frame[2].scale(2.0), frame[2].scale(-2.0)}) {
                this.ball(heart.add(point), 0.65, Part.GLOW);
            }
        }
    }

    /** Long locks streaming back from both sides of the neck. */
    private void mane(List<Vec3> spine, List<Double> girths, int neck) {
        for (int i = neck, lock = 0; i + 1 < spine.size(); i += 5, lock++) {
            double girth = girths.get(i);
            Vec3[] frame = this.frame(spine, i);
            double length = girth * (lock % 2 == 0 ? 1.5 : 1.0);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 root = spine.get(i).add(frame[1].scale(side * girth * 0.8)).add(frame[2].scale(girth * 0.55));
                Vec3 bend = root.add(frame[1].scale(side * length * 0.4)).subtract(frame[0].scale(length * 0.5));
                Vec3 tip = bend.subtract(frame[0].scale(length * 0.6)).add(frame[2].scale(length * 0.3));
                this.limb(root, bend, 1.3, 0.8, lock % 2 == 0 ? Part.EMBER : Part.PLATE);
                this.limb(bend, tip, 0.8, 0.3, Part.EMBER);
                if (lock % 2 == 0) {
                    this.limb(bend.lerp(tip, 0.6), tip, 0.65, 0.4, Part.GLOW);
                }
            }
        }
    }

    /** A red blade at the end of the tail. */
    private void tail(Vec3 end, Vec3 before) {
        Vec3 back = end.subtract(before).normalize();
        Vec3 point = end.add(back.scale(11.0));
        this.limb(end, point, 1.4, 0.3, Part.EMBER);
        this.limb(end.lerp(point, 0.55), point, 0.7, 0.4, Part.GLOW);
        for (double lift : new double[] {5.0, -4.0}) {
            Vec3 barb = end.add(back.scale(2.0)).add(0.0, lift, 0.0);
            this.limb(end.add(back.scale(3.0)), barb, 1.2, 0.5, Part.EMBER);
            this.limb(barb, point, 0.8, 0.3, Part.EMBER);
            this.limb(end.add(back.scale(4.0)), barb.lerp(point, 0.35), 0.8, 0.8, Part.PLATE);
            this.ball(barb, 0.8, Part.GLOW);
        }
        Vec3 flank = back.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
        for (int k = -2; k <= 2; k++) { // a tassel fanned out about the blade
            Vec3 lock = end.add(back.scale(8.0 - Math.abs(k))).add(flank.scale(k * 2.2)).add(0.0, k * 0.8, 0.0);
            this.limb(end, lock, 0.9, 0.3, (k & 1) == 0 ? Part.EMBER : Part.PLATE);
            this.ball(lock, 0.6, Part.GLOW);
        }
    }

    /** A leg reaching down from the body to clutch the rock. */
    private void leg(double turns) {
        Vec3 body = this.coil(turns, GIRTH);
        double bearing = 90.0 + 360.0 * turns;
        double height = body.y - this.foot.getY();
        Vec3 knee = this.polar(bearing + 6.0, MountainPiece.radius((int) height) + 11.0, height - 5.0);
        double low = Math.max(0.0, height - 14.0);
        Vec3 paw = this.polar(bearing + 2.0, MountainPiece.radius((int) low) + 1.0, low);
        this.ball(body, 8.0, Part.SCALE); // the haunch
        this.limb(body, knee, 4.8, 3.0, Part.SCALE);
        this.limb(knee, paw, 3.0, 2.4, Part.SCALE);
        this.ball(knee, 3.6, Part.PLATE);
        Vec3 out = new Vec3(knee.x - this.foot.getX(), 0.0, knee.z - this.foot.getZ()).normalize();
        this.limb(knee, knee.add(out.scale(6.0)).add(0.0, 4.0, 0.0), 1.4, 0.3, Part.EMBER); // elbow spur
        Vec3 ahead = this.coil(turns + 0.004, GIRTH).subtract(body).normalize();
        for (int k = 0; k <= 26; k++) { // a swirl on the haunch
            double angle = k * 0.42;
            double reach = 1.0 + k * 0.24;
            this.ball(body.add(out.scale(8.2 - reach * reach * 0.04)).add(ahead.scale(Math.cos(angle) * reach))
                    .add(0.0, Math.sin(angle) * reach, 0.0), 0.75, k < 9 ? Part.EMBER : Part.GLOW);
        }
        for (int k = 0; k < 3; k++) { // locks of hide blown back from the elbow
            Vec3 tip = knee.subtract(ahead.scale(8.0 - k)).add(out.scale(3.0)).add(0.0, 2.0 - k * 2.5, 0.0);
            this.limb(knee, tip, 1.1, 0.3, k == 1 ? Part.PLATE : Part.EMBER);
            this.ball(tip, 0.6, Part.GLOW);
        }
        for (double s : new double[] {0.3, 0.55, 0.8}) {
            this.ball(knee.lerp(paw, s).add(out.scale(2.4)), 1.3, Part.PLATE);
        }
        this.ball(paw, 3.6, Part.BONE);
        this.ball(paw.add(out.scale(2.0)), 1.8, Part.EMBER);
        for (int claw = 0; claw < 4; claw++) {
            double spread = claw * 2.6 - 3.9;
            Vec3 knuckle = this.polar(bearing + 2.0 + spread, MountainPiece.radius((int) low) + 3.5, low - 2.0);
            this.limb(paw, knuckle, 1.7, 1.2, Part.BONE);
            this.ball(knuckle, 1.5, Part.PLATE);
            this.limb(knuckle, knuckle.add(out.scale(3.0)).add(0.0, 1.0, 0.0), 0.8, 0.3, Part.GLOW);
            Vec3 talon = this.polar(bearing + 2.0 + spread * 1.3, MountainPiece.radius((int) Math.max(0.0, low - 7.0)), low - 7.0);
            this.limb(knuckle, talon, 1.1, 0.3, Part.EMBER);
            this.limb(knuckle.lerp(talon, 0.55), talon, 0.8, 0.4, Part.GLOW);
        }
    }

    /** The head, built looking south and a little down: forward, up and to the side of the given point. */
    private void head(Vec3 at) {
        this.ball(at, 8.5, Part.SCALE);
        this.limb(local(at, 4, 1, 0), local(at, 19, -1, 0), 5.2, 3.0, Part.SCALE); // snout
        this.limb(local(at, 2, -7, 0), local(at, 16, -11.5, 0), 3.6, 1.8, Part.SCALE); // the jaw, hanging open
        this.limb(local(at, 3, -5, 0), local(at, 13, -9, 0), 1.9, 1.1, Part.MAW);
        this.limb(local(at, 6, -7.5, 0), local(at, 19, -8.5, 0), 0.9, 0.7, Part.MAW); // forked tongue
        for (int side = -1; side <= 1; side += 2) {
            this.limb(local(at, 19, -8.5, 0), local(at, 23, -7, side * 2.0), 0.7, 0.3, Part.MAW);
            for (double f = 8; f <= 17; f += 2.2) {
                this.limb(local(at, f, -2.5, side * 3.1), local(at, f + 0.4, -5.0, side * 3.1), 0.8, 0.3, Part.TOOTH);
                double low = -9.2 - (f - 8) * 0.3;
                this.limb(local(at, f - 1.5, low, side * 2.4), local(at, f - 1.5, low + 2.4, side * 2.4), 0.7, 0.3, Part.TOOTH);
            }
            this.limb(local(at, 18, -2.5, side * 2.6), local(at, 19.5, -8.5, side * 2.8), 1.3, 0.3, Part.TOOTH); // fang
            this.ball(local(at, 19, 1.6, side * 2.0), 1.5, Part.PLATE); // nostril
            this.ball(local(at, 21, 1.6, side * 2.0), 0.7, Part.PUPIL);
            this.ball(local(at, 6.5, 3.4, side * 6.0), 2.2, Part.EYE);
            this.limb(local(at, 8.8, 4.6, side * 6.4), local(at, 8.8, 2.2, side * 6.4), 0.7, 0.7, Part.PUPIL); // slit
            this.limb(local(at, 10, 5.0, side * 4.0), local(at, 2, 7.6, side * 7.4), 1.8, 1.8, Part.PLATE); // brow
            this.limb(local(at, 8, -1.5, side * 4.8), local(at, -1, -4.0, side * 7.4), 2.0, 2.4, Part.PLATE); // cheek
            for (int k = 0; k < 4; k++) {
                this.limb(local(at, 8 - k * 3, 6.2 + k * 0.4, side * (4.5 + k)), local(at, 5 - k * 3, 9.5 + k, side * (5.5 + k)),
                        0.9, 0.3, Part.EMBER); // spikes over the eye
                this.limb(local(at, 7 - k * 2.5, -3.5 - k * 0.6, side * (6.0 + k * 0.4)),
                        local(at, 3 - k * 3, -5.0 - k * 2.2, side * (10.0 + k * 0.6)), 1.2, 0.3, k % 2 == 0 ? Part.EMBER : Part.BONE); // frill
            }
            // Two pairs of horns, the great ones ringed
            Vec3 bend = local(at, -10, 13, side * 9.5);
            this.limb(local(at, 0, 6, side * 4.5), bend, 2.8, 1.8, Part.EMBER);
            Vec3 point = local(at, -18, 22, side * 8.0);
            this.limb(bend, point, 1.8, 0.3, Part.EMBER);
            this.limb(bend.lerp(point, 0.55), point, 0.9, 0.4, Part.GLOW);
            for (double s : new double[] {0.3, 0.6, 0.9}) {
                this.ball(local(at, 0, 6, side * 4.5).lerp(bend, s), 3.1 - s * 1.2, Part.BONE);
            }
            this.limb(local(at, -3, 1, side * 7.0), local(at, -14, 3, side * 13.0), 2.0, 0.3, Part.EMBER);
            this.ball(local(at, -14, 3, side * 13.0), 0.8, Part.GLOW);
            this.limb(local(at, 10.5, 6.2, side * 4.4), local(at, 1, 9.0, side * 7.8), 0.8, 0.6, Part.GLOW); // brow line
            this.limb(local(at, 18, -3.0, side * 3.4), local(at, 3, -3.6, side * 6.8), 0.8, 0.8, Part.GLOW); // lip line
            for (int k = 0; k < 5; k++) { // spikes under the jaw
                this.limb(local(at, 13 - k * 2.8, -11.5 + k * 0.9, side * 2.4), local(at, 11 - k * 2.8, -14.5 + k * 0.6, side * 3.6),
                        0.9, 0.3, k % 2 == 0 ? Part.GLOW : Part.EMBER);
            }
            for (int k = 0; k < 3; k++) { // a fin of an ear, ribbed in orange
                Vec3 ear = local(at, -12 - k * 2, 9 - k * 5, side * (12.0 + k));
                this.limb(local(at, -3, 3, side * 7.0), ear, 1.0, 0.4, Part.GLOW);
                this.limb(local(at, -5, 2, side * 7.5), local(at, -10 - k * 2, 7 - k * 5, side * (11.0 + k)), 1.6, 0.8, Part.PLATE);
            }
            // Long whiskers, sweeping back from the snout
            this.limb(local(at, 17, -1, side * 3.0), local(at, 13, -4, side * 10.0), 0.8, 0.6, Part.EMBER);
            this.limb(local(at, 13, -4, side * 10.0), local(at, 4, -11, side * 13.0), 0.6, 0.3, Part.EMBER);
            this.limb(local(at, 14, -13, side * 1.5), local(at, 10, -19, side * 2.2), 1.1, 0.3, Part.EMBER); // beard
            this.limb(local(at, 9, -11, side * 2.0), local(at, 4, -16, side * 3.0), 1.0, 0.3, Part.BONE);
        }
        for (int side = -1; side <= 1; side += 2) {
            this.ball(local(at, 8.6, 4.9, side * 7.6), 0.65, Part.GLOW); // a glint in the eye
            this.limb(local(at, 4, 1.0, side * 7.6), local(at, 9, 0.6, side * 6.4), 0.9, 0.9, Part.BONE); // the lower lid
            Vec3 root = local(at, 0, 6, side * 4.5);
            Vec3 bend = local(at, -10, 13, side * 9.5);
            for (double s : new double[] {0.45, 0.75}) { // bright bands about the great horns
                this.limb(root.lerp(bend, s), root.lerp(bend, s + 0.05), 2.9 - s * 1.2, 2.9 - s * 1.2, Part.GLOW);
            }
            this.limb(local(at, 4, 7.5, side * 2.2), local(at, -2, 13.5, side * 3.0), 1.1, 0.3, Part.BONE); // lesser horns
            this.ball(local(at, -2, 13.5, side * 3.0), 0.6, Part.GLOW);
            for (int k = 0; k < 3; k++) { // overlapping scales on the cheek
                this.ball(local(at, 5 - k * 2.6, -1.0 - k * 0.5, side * (6.6 + k * 0.5)), 1.4, k % 2 == 0 ? Part.SCALE : Part.EMBER);
            }
            for (double s : new double[] {0.8, 2.4}) { // the front teeth
                this.limb(local(at, 20.5, -3.0, side * s), local(at, 20.8, -4.8, side * s), 0.7, 0.3, Part.TOOTH);
            }
        }
        // A jewel set in the brow, ringed in orange
        this.ball(local(at, 9.5, 7.2, 0), 1.6, Part.EYE);
        for (double[] ring : new double[][] {{2.4, 0}, {-2.4, 0}, {0, 2.4}, {0, -2.4}}) {
            this.ball(local(at, 9.5 + ring[0], 7.2 - ring[0] * 0.4, ring[1]), 0.8, Part.GLOW);
        }
        this.limb(local(at, 15, -12.5, 0), local(at, 17.5, -16.5, 0), 1.2, 0.3, Part.GLOW); // a horn on the chin
        for (int k = 0; k < 4; k++) { // ridges down the nose and brow
            this.limb(local(at, 16 - k * 4, 2.5 + k * 1.3, 0), local(at, 14 - k * 4, 6.0 + k * 1.6, 0), 1.3, 0.3, Part.EMBER);
            this.ball(local(at, 14 - k * 3, 3.2 + k, 0), 1.6, Part.PLATE);
        }
    }

    private static Vec3 local(Vec3 at, double forward, double up, double side) {
        double cos = 0.97;
        double sin = 0.243;
        return at.add(side, up * cos - forward * sin, forward * cos + up * sin);
    }
}
