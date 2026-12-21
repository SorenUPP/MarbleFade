package com.example.marblefadegolem.thuylei.world;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * The Crimson Court: Thuy Lei's arena high over the middle of the End island, laid in tiles round the world's middle so
 * that its centre is where the Ender Dragon's fountain would have stood. Its floor stands RISE over the island's top there,
 * on a root of rock that reaches down into it.
 */
public class CrimsonCourt extends Structure {
    public static final MapCodec<CrimsonCourt> CODEC = simpleCodec(CrimsonCourt::new);
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "crimson_court"));
    /** As in make_arena.py: how wide the court is, how wide its tiles, how high its floor is up them. */
    private static final int WIDTH = 235;
    private static final int TILE = 47;
    private static final int FLOOR = 60;
    private static final int HEIGHT = 144;
    /** How far over the island's top the floor stands. */
    private static final int RISE = 40;
    /** How far west of the middle the shrine with the way home stands. */
    public static final int SHRINE = 75;

    public CrimsonCourt(Structure.StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        int ground = context.chunkGenerator().getFirstOccupiedHeight(0, 0, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
        int bottom = context.heightAccessor().getMinBuildHeight() + 1;
        ground = Mth.clamp(ground, bottom + FLOOR - RISE, context.heightAccessor().getMaxBuildHeight() - HEIGHT + FLOOR - RISE - 1);
        BlockPos corner = new BlockPos(-WIDTH / 2, ground + 1 + RISE - FLOOR, -WIDTH / 2);
        return Optional.of(new Structure.GenerationStub(new BlockPos(0, ground, 0), builder -> {
            for (int tx = 0; tx < WIDTH / TILE; tx++) {
                for (int tz = 0; tz < WIDTH / TILE; tz++) {
                    builder.addPiece(new CourtTilePiece(context.structureTemplateManager(), tx, tz,
                            corner.offset(tx * TILE, 0, tz * TILE)));
                }
            }
        }));
    }

    /** The court's middle at the height of its floor, or null where the End has none. */
    public static BlockPos centre(ServerLevel level) {
        Structure court = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(KEY);
        if (court == null) {
            return null;
        }
        StructureStart start = level.getChunk(0, 0).getStartForStructure(court);
        if (start == null || !start.isValid()) {
            return null;
        }
        var box = start.getBoundingBox();
        return new BlockPos(box.minX() + WIDTH / 2, box.minY() + FLOOR, box.minZ() + WIDTH / 2);
    }

    @Override
    public StructureType<?> type() {
        return ThuyLeiRegistry.COURT_STRUCTURE.get();
    }
}
