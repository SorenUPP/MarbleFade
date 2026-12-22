package com.example.marblefadegolem.thuylei.world;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Takes the End's great island away from under the Crimson Court: every block of end stone in a chunk near the middle
 * of the End goes, after the court is built, so that the court floats over nothing but the void.
 */
public class CourtVoid extends Feature<NoneFeatureConfiguration> {
    /** How far out from the middle of the End the island is cleared, past the edge of it. */
    private static final int REACH = 320;

    public CourtVoid(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        int minX = context.origin().getX() & ~15;
        int minZ = context.origin().getZ() & ~15;
        double away = Math.hypot(minX + 8, minZ + 8);
        if (away > REACH) {
            return false;
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        var air = Blocks.AIR.defaultBlockState();
        boolean cleared = false;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                    at.set(x, y, z);
                    if (level.getBlockState(at).is(Blocks.END_STONE)) {
                        level.setBlock(at, air, 2);
                        cleared = true;
                    }
                }
            }
        }
        return cleared;
    }
}
