package com.example.marblefadegolem.shared.world;

import com.example.marblefadegolem.MarbleFadeGolem;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/**
 * Keeps the arenas whole: what they are built of cannot be mined, blown up, chewed through or pushed about. Only
 * those blocks, so that what players set down there themselves can still be taken back. Creative builds freely.
 */
public class ArenaProtection {
    /** An arena, the blocks it is built of, and how far from its middle it reaches. */
    private record Arena(TagKey<Structure> structure, TagKey<Block> blocks, double radius) {
        static Arena of(String structure, String blocks, double radius) {
            return new Arena(TagKey.create(Registries.STRUCTURE, id(structure)), TagKey.create(Registries.BLOCK, id(blocks)), radius);
        }

        private static ResourceLocation id(String path) {
            return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, path);
        }
    }

    private static final List<Arena> ARENAS = List.of(
            Arena.of("rodovia_arena", "tower_blocks", 40.5), Arena.of("split_caldera", "caldera_blocks", 117.0),
            Arena.of("crimson_court", "court_blocks", 125.0));

    public static void register() {
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (!event.getPlayer().isCreative() && isProtected(event.getLevel(), event.getPos())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate event) ->
                event.getAffectedBlocks().removeIf(pos -> isProtected(event.getLevel(), pos)));
        NeoForge.EVENT_BUS.addListener((LivingDestroyBlockEvent event) -> {
            if (isProtected(event.getEntity().level(), event.getPos())) {
                event.setCanceled(true);
            }
        });
        // A piston anywhere in an arena stays still, or it could carry its walls off
        NeoForge.EVENT_BUS.addListener((PistonEvent.Pre event) -> {
            if (ARENAS.stream().anyMatch(arena -> inside(event.getLevel(), event.getPos(), arena))) {
                event.setCanceled(true);
            }
        });
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return ARENAS.stream().anyMatch(arena -> level.getBlockState(pos).is(arena.blocks()) && inside(level, pos, arena));
    }

    private static boolean inside(LevelAccessor level, BlockPos pos, Arena arena) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        StructureStart start = server.structureManager().getStructureWithPieceAt(pos, arena.structure());
        if (!start.isValid()) {
            return false;
        }
        BlockPos middle = start.getBoundingBox().getCenter();
        return Math.hypot(pos.getX() - middle.getX(), pos.getZ() - middle.getZ()) <= arena.radius();
    }
}
