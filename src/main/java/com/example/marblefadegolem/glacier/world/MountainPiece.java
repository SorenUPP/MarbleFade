package com.example.marblefadegolem.glacier.world;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The mountain under the arena, frozen to the west and burnt to the east, and the road that winds once round it from
 * the ground in the south up to the arena's gate. Everything here follows from where a column stands, so that each
 * chunk can raise its own part.
 */
public class MountainPiece extends StructurePiece {
    /** The radius at the summit (the arena's own) and at the foot. */
    private static final double SUMMIT = 70.0;
    private static final double FOOT = 104.0;
    private static final double ROAD = 8.0;
    /** How far from the middle anything here reaches. */
    private static final int REACH = 116;
    /** How far down it will go to meet ground that falls away. */
    private static final int ROOTS = 24;
    /** The road starts at the ground, which is this far above the foot. */
    private static final int ROAD_START = 3;

    private final BlockPos foot;

    public MountainPiece(BlockPos foot) {
        super(GlacierRegistry.CALDERA_MOUNTAIN.get(), 0, new BoundingBox(foot.getX() - REACH, foot.getY() - ROOTS,
                foot.getZ() - REACH, foot.getX() + REACH, foot.getY() + CalderaStructure.RISE + 8, foot.getZ() + REACH));
        this.foot = foot;
    }

    public MountainPiece(CompoundTag tag) {
        super(GlacierRegistry.CALDERA_MOUNTAIN.get(), tag);
        this.foot = BlockPos.of(tag.getLong("Foot"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Foot", this.foot.asLong());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int dx = x - this.foot.getX();
                int dz = z - this.foot.getZ();
                double d = Math.hypot(dx, dz);
                if (d > REACH) {
                    continue;
                }
                this.raise(level, at, x, z, dx, dz, d);
                this.pave(level, at, x, z, dx, dz, d);
            }
        }
    }

    /** The rock of one column. */
    private void raise(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int z, int dx, int dz, double d) {
        double angle = Math.atan2(dz, dx);
        int top = -1;
        // The arena's own tiles make up its topmost layers
        for (int h = 0; h <= CalderaStructure.RISE - 4; h++) {
            if (d <= radius(h) + 4.0 * (noise(angle * 14.0, h / 6.0, 1.0, 1) - 0.4)) {
                top = h;
            }
        }
        if (top < 0) {
            return;
        }
        for (int h = 0; h <= top; h++) {
            this.set(level, at.set(x, this.foot.getY() + h, z), rock(x, h, z, dx, h == top && h < CalderaStructure.RISE - 6));
        }
        for (int h = -1; h >= -ROOTS; h--) {
            at.set(x, this.foot.getY() + h, z);
            if (!level.getBlockState(at).canBeReplaced()) {
                break;
            }
            this.set(level, at, rock(x, h, z, dx, false));
        }
    }

    private static BlockState rock(int x, int h, int z, int dx, boolean ledge) {
        double r = random(x * 7 + h, z * 3 - h, 5);
        boolean band = Math.floorMod(h + (int) (noise(x, z, 9.0, 12) * 5), 9) == 0;
        if (Math.abs(dx) <= 2) {
            return state(Math.abs(dx) == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.DEEPSLATE_TILES);
        }
        if (dx < 0) {
            if (ledge) {
                return state(Blocks.SNOW_BLOCK);
            }
            if (band) {
                return state(r < 0.35 ? Blocks.DIORITE : Blocks.BLUE_ICE);
            }
            return state(noise(x + h, z - h, 4.0, 8) > 0.68 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
        }
        if (band) {
            return state(r < 0.6 ? Blocks.BASALT : Blocks.DEEPSLATE_TILES);
        }
        if (noise(x + h * 2, z + h, 4.0, 10) > 0.74 && r < 0.45) {
            return state(Blocks.MAGMA_BLOCK);
        }
        return state(noise(x * 2, h + z, 5.0, 9) > 0.58 ? Blocks.BASALT : Blocks.BLACKSTONE);
    }

    /** The part of the road, or of the landing before the gate, that crosses one column. */
    private void pave(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int z, int dx, int dz, double d) {
        // A turn starting due south and going round to end there again
        double turn = (Math.toDegrees(Math.atan2(dz, dx)) - 90.0 + 360.0) % 360.0 / 360.0;
        double climb = ROAD_START + Math.min(1.0, turn / 0.96) * (CalderaStructure.RISE - ROAD_START);
        // Rounded to half blocks, so that it can be walked without a jump
        int halves = (int) Math.round(climb * 2.0);
        double inner = radius(halves / 2) - 1.0;
        double outer = inner + ROAD;
        boolean landing = Math.abs(dx) <= 8 && dz >= 67 && dz <= 78;
        if (landing) {
            halves = CalderaStructure.RISE * 2;
        } else if (d < inner || d > outer) {
            return;
        }
        boolean ice = dx < 0;
        int full = this.foot.getY() + halves / 2;
        BlockState paving = state(ice ? Blocks.QUARTZ_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS);
        boolean edge = !landing && d > outer - 1.2;
        this.set(level, at.set(x, full, z), edge ? state(ice ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.GILDED_BLACKSTONE) : paving);
        // A ledge to carry it, thinner at its outer side
        int depth = 3 + (int) ((outer - Math.min(d, outer)) * 1.5);
        for (int i = 1; i <= depth; i++) {
            this.set(level, at.set(x, full - i, z), rock(x, halves / 2 - i, z, dx, false));
        }
        int above = full + 1;
        if (halves % 2 != 0) {
            this.set(level, at.set(x, above++, z), state(ice ? Blocks.SMOOTH_QUARTZ_SLAB : Blocks.POLISHED_BLACKSTONE_BRICK_SLAB));
        }
        for (int y = above; y < above + 6; y++) {
            this.set(level, at.set(x, y, z), state(Blocks.AIR));
        }
        // A lamp post every few paces along the drop
        if (edge && Math.floorMod((int) (turn * 2.0 * Math.PI * outer), 9) == 0) {
            this.set(level, at.set(x, above, z), paving);
            this.set(level, at.set(x, above + 1, z), paving);
            this.set(level, at.set(x, above + 2, z), state(ice ? Blocks.SEA_LANTERN : Blocks.SHROOMLIGHT));
        }
    }

    static double radius(int height) {
        double left = Math.max(0.0, (CalderaStructure.RISE - height) / (double) CalderaStructure.RISE);
        return SUMMIT + (FOOT - SUMMIT) * Math.pow(left, 1.4);
    }

    private void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (!level.isOutsideBuildHeight(pos)) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }

    private static BlockState state(Block block) {
        return block.defaultBlockState();
    }

    private static double random(int x, int z, int salt) {
        long n = (x * 374761393L + z * 668265263L + salt * 2246822519L) & 0xffffffffL;
        n = ((n ^ (n >>> 13)) * 1274126177L) & 0xffffffffL;
        return (n ^ (n >>> 16)) / (double) 0xffffffffL;
    }

    private static double noise(double x, double z, double size, int salt) {
        int gx = (int) Math.floor(x / size);
        int gz = (int) Math.floor(z / size);
        double fx = x / size - gx;
        double fz = z / size - gz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = random(gx, gz, salt) + (random(gx + 1, gz, salt) - random(gx, gz, salt)) * fx;
        double b = random(gx, gz + 1, salt) + (random(gx + 1, gz + 1, salt) - random(gx, gz + 1, salt)) * fx;
        return a + (b - a) * fz;
    }
}
