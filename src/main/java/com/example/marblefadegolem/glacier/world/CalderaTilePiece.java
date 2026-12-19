package com.example.marblefadegolem.glacier.world;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** One square of the arena on the summit. */
public class CalderaTilePiece extends TemplateStructurePiece {
    public CalderaTilePiece(StructureTemplateManager templates, int x, int z, BlockPos corner) {
        this(templates, ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "split_caldera/tile_" + x + "_" + z), corner);
    }

    private CalderaTilePiece(StructureTemplateManager templates, ResourceLocation template, BlockPos corner) {
        super(GlacierRegistry.CALDERA_TILE.get(), 0, templates, template, template.toString(), settings(), corner);
    }

    public CalderaTilePiece(StructureTemplateManager templates, CompoundTag tag) {
        super(GlacierRegistry.CALDERA_TILE.get(), tag, templates, id -> settings());
    }

    private static StructurePlaceSettings settings() {
        // The walls already say what they join, and the twins must learn that they were placed by a structure
        return new StructurePlaceSettings().setKnownShape(true).setFinalizeEntities(true);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
