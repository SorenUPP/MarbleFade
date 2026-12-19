package com.example.marblefadegolem.glacier.world;

import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * The Split Caldera: a mountain with a stair road winding up it, a dragon wound about it and the arena on its summit.
 * Far too wide for one template, so the mountain and dragon are raised by code and the arena is laid on it in tiles, all centred on the starting chunk.
 */
public class CalderaStructure extends Structure {
    public static final MapCodec<CalderaStructure> CODEC = simpleCodec(CalderaStructure::new);
    /** How far the arena's floor stands above the mountain's foot. */
    public static final int RISE = 100;
    /** The arena is this wide, cut into tiles this wide, with its floor this far up each. As in make_arena.py. */
    private static final int WIDTH = 141;
    private static final int TILE = 47;
    private static final int FLOOR = 3;
    /** The highest a foot may stand and still leave room under the sky for all that goes on it. */
    private static final int HIGHEST_FOOT = 130;

    public CalderaStructure(Structure.StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        int ground = context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
        BlockPos foot = new BlockPos(x, Mth.clamp(ground - 3, context.heightAccessor().getMinBuildHeight() + 1, HIGHEST_FOOT), z);
        return Optional.of(new Structure.GenerationStub(new BlockPos(x, ground, z), builder -> {
            builder.addPiece(new MountainPiece(foot));
            BlockPos corner = foot.offset(-WIDTH / 2, RISE - FLOOR, -WIDTH / 2);
            for (int tx = 0; tx < WIDTH / TILE; tx++) {
                for (int tz = 0; tz < WIDTH / TILE; tz++) {
                    builder.addPiece(new CalderaTilePiece(context.structureTemplateManager(), tx, tz,
                            corner.offset(tx * TILE, 0, tz * TILE)));
                }
            }
            // After the tiles, whose open air would otherwise cut off its head
            builder.addPiece(new DragonPiece(foot));
        }));
    }

    @Override
    public StructureType<?> type() {
        return GlacierRegistry.CALDERA_STRUCTURE.get();
    }
}
