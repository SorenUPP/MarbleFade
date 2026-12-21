package com.example.marblefadegolem.thuylei.world;

import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/** Only ever the chunk at the middle of the world: the Crimson Court stands where the Ender Dragon's fight once was. */
public class CourtPlacement extends StructurePlacement {
    public static final MapCodec<CourtPlacement> CODEC = RecordCodecBuilder.mapCodec(
            instance -> placementCodec(instance).apply(instance, CourtPlacement::new));

    private CourtPlacement(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt,
                           Optional<ExclusionZone> exclusionZone) {
        super(locateOffset, reduction, frequency, salt, exclusionZone);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        return x == 0 && z == 0;
    }

    @Override
    public StructurePlacementType<?> type() {
        return ThuyLeiRegistry.COURT_PLACEMENT.get();
    }
}
