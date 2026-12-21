package com.example.marblefadegolem.thuylei.world;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** One square of the Crimson Court. */
public class CourtTilePiece extends TemplateStructurePiece {
    public CourtTilePiece(StructureTemplateManager templates, int x, int z, BlockPos corner) {
        this(templates, ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "crimson_court/tile_" + x + "_" + z), corner);
    }

    private CourtTilePiece(StructureTemplateManager templates, ResourceLocation template, BlockPos corner) {
        super(ThuyLeiRegistry.COURT_TILE.get(), 0, templates, template, template.toString(), settings(), corner);
    }

    public CourtTilePiece(StructureTemplateManager templates, CompoundTag tag) {
        super(ThuyLeiRegistry.COURT_TILE.get(), tag, templates, id -> settings());
    }

    private static StructurePlaceSettings settings() {
        // The walls already say what they join
        return new StructurePlaceSettings().setKnownShape(true).setFinalizeEntities(true);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
