package com.example.marblefadegolem.shared.item;

import com.example.marblefadegolem.MarbleFadeGolem;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** A boss's compass. Using it turns the needle to the nearest of that boss's arenas. */
public class ArenaCompass extends Item {
    private final ResourceLocation arena;
    /** What is said when one is found (given the distance) and when none is, and the line under its name. */
    private final String found;
    private final String none;
    private final String hint;

    /** How many rings of the placement grid are searched, as /locate does: large biomes put arenas far apart. */
    private static final int SEARCH_RADIUS = 100;

    public ArenaCompass(Properties properties, String structure, String found, String none, String hint) {
        super(properties);
        this.arena = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, structure);
        this.found = found;
        this.none = none;
        this.hint = hint;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            BlockPos nearest = this.nearestArena(server, player.blockPosition());
            if (nearest == null) {
                stack.remove(DataComponents.LODESTONE_TRACKER);
                player.displayClientMessage(Component.translatable(this.none), true);
            } else {
                stack.set(DataComponents.LODESTONE_TRACKER,
                        new LodestoneTracker(Optional.of(GlobalPos.of(server.dimension(), nearest)), false));
                int away = (int) Math.hypot(nearest.getX() - player.getX(), nearest.getZ() - player.getZ());
                player.displayClientMessage(Component.translatable(this.found, away), true);
                server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            // The search is heavy work for the server, so it cannot be spammed
            player.getCooldowns().addCooldown(this, 100);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** The middle of the nearest arena, or null where there is none to be found. */
    private BlockPos nearestArena(ServerLevel level, BlockPos from) {
        BlockPos corner = level.findNearestMapStructure(TagKey.create(Registries.STRUCTURE, this.arena), from, SEARCH_RADIUS, false);
        return corner == null ? null : middleOf(level, corner, this.arena);
    }

    private static BlockPos middleOf(ServerLevel level, BlockPos corner, ResourceLocation id) {
        // What is found is the corner the arena was laid out from; its start knows where it really stands
        ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(corner.getX()),
                SectionPos.blockToSectionCoord(corner.getZ()), ChunkStatus.STRUCTURE_STARTS);
        Structure arena = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id);
        StructureStart start = level.structureManager().getStartForStructure(SectionPos.bottomOf(chunk), arena, chunk);
        return start == null || !start.isValid() ? corner : start.getBoundingBox().getCenter();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.hint).withStyle(ChatFormatting.GRAY));
    }
}
