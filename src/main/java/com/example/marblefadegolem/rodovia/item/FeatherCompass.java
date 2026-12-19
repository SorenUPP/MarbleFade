package com.example.marblefadegolem.rodovia.item;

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

/** A compass of her feathers. Using it turns the needle to the nearest of Rodovia's towers. */
public class FeatherCompass extends Item {
    private static final ResourceLocation ARENA = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "rodovia_arena");
    private static final TagKey<Structure> ARENAS = TagKey.create(Registries.STRUCTURE, ARENA);
    /** How many rings of the placement grid are searched, as explorer maps do. */
    private static final int SEARCH_RADIUS = 50;

    public FeatherCompass(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            BlockPos arena = nearestArena(server, player.blockPosition());
            if (arena == null) {
                stack.remove(DataComponents.LODESTONE_TRACKER);
                player.displayClientMessage(Component.translatable("message.marblefadegolem.no_arena"), true);
            } else {
                stack.set(DataComponents.LODESTONE_TRACKER,
                        new LodestoneTracker(Optional.of(GlobalPos.of(server.dimension(), arena)), false));
                int away = (int) Math.hypot(arena.getX() - player.getX(), arena.getZ() - player.getZ());
                player.displayClientMessage(Component.translatable("message.marblefadegolem.arena_found", away), true);
                server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            // The search is heavy work for the server, so it cannot be spammed
            player.getCooldowns().addCooldown(this, 100);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** The middle of the nearest tower, or null where there is none to be found. */
    private static BlockPos nearestArena(ServerLevel level, BlockPos from) {
        BlockPos found = level.findNearestMapStructure(ARENAS, from, SEARCH_RADIUS, false);
        return found == null ? null : middleOfTower(level, found);
    }

    private static BlockPos middleOfTower(ServerLevel level, BlockPos found) {
        // What is found is the corner the tower was laid out from; its start knows where it really stands
        ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(found.getX()),
                SectionPos.blockToSectionCoord(found.getZ()), ChunkStatus.STRUCTURE_STARTS);
        Structure arena = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ARENA);
        StructureStart start = level.structureManager().getStartForStructure(SectionPos.bottomOf(chunk), arena, chunk);
        return start == null || !start.isValid() ? found : start.getBoundingBox().getCenter();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.marblefadegolem.feather_compass.hint").withStyle(ChatFormatting.GRAY));
    }
}
