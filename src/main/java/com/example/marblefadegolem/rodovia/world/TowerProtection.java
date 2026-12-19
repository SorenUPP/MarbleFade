package com.example.marblefadegolem.rodovia.world;

import com.example.marblefadegolem.MarbleFadeGolem;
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
 * Keeps Rodovia's towers whole: what they are built of cannot be mined, blown up, chewed through or pushed about.
 * Only those blocks, so that what players set down there themselves can still be taken back. Creative builds freely.
 */
public class TowerProtection {
    private static final ResourceLocation ARENA = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "rodovia_arena");
    private static final TagKey<Structure> TOWERS = TagKey.create(Registries.STRUCTURE, ARENA);
    private static final TagKey<Block> TOWER_BLOCKS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "tower_blocks"));
    /** From the middle of a tower to the edge of its clouds. The corners of its plot are only desert. */
    private static final double RADIUS = 40.5;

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
        // A piston anywhere in a tower stays still, or it could carry its walls off
        NeoForge.EVENT_BUS.addListener((PistonEvent.Pre event) -> {
            if (inTower(event.getLevel(), event.getPos())) {
                event.setCanceled(true);
            }
        });
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return level.getBlockState(pos).is(TOWER_BLOCKS) && inTower(level, pos);
    }

    private static boolean inTower(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        StructureStart tower = server.structureManager().getStructureWithPieceAt(pos, TOWERS);
        if (!tower.isValid()) {
            return false;
        }
        BlockPos middle = tower.getBoundingBox().getCenter();
        return Math.hypot(pos.getX() - middle.getX(), pos.getZ() - middle.getZ()) <= RADIUS;
    }
}
