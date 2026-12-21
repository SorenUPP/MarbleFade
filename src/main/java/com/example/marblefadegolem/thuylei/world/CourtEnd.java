package com.example.marblefadegolem.thuylei.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.stream.IntStream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.EndFeatures;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * The End belongs to Thuy Lei: no Ender Dragon, no towers of obsidian, no fountain. Beating him does what beating the
 * dragon did, in his court: the basin in the shrine opens as the way home, a gateway to the outer islands appears, and
 * the first time his egg is set on the shrine's pillar.
 */
public class CourtEnd {
    /** The vanilla fight sets twenty gateways round the island, this far out and this high. */
    private static final int GATEWAYS = 20;
    private static final double GATEWAY_RING = 96.0;
    private static final int GATEWAY_Y = 75;

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.END) {
                level.setDragonFight(null);
            }
        });
        // A dragon left over from a save made before the court was here
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getEntity().getType() == EntityType.ENDER_DRAGON && event.getLevel().dimension() == Level.END) {
                event.setCanceled(true);
            }
        });
    }

    /** Called as he finally falls. Only in the End, and only where the court stands. */
    public static void victory(ServerLevel level) {
        if (level.dimension() != Level.END) {
            return;
        }
        BlockPos centre = CrimsonCourt.centre(level);
        if (centre == null) {
            return;
        }
        Record record = level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> new Record(level.getSeed()), (tag, lookup) -> Record.load(tag)), "marblefadegolem_court");
        // The basin, as make_arena.py lays it: flush with its lip, round a pillar
        BlockPos shrine = centre.offset(-CrimsonCourt.SHRINE, 3, 0);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if ((dx != 0 || dz != 0) && dx * dx + dz * dz <= 6.25) {
                    level.setBlockAndUpdate(shrine.offset(dx, 0, dz), Blocks.END_PORTAL.defaultBlockState());
                }
            }
        }
        level.playSound(null, shrine, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 4.0F, 0.8F);
        if (!record.eggSet) {
            level.setBlockAndUpdate(shrine.above(4), Blocks.DRAGON_EGG.defaultBlockState());
            record.eggSet = true;
        }
        if (!record.gateways.isEmpty()) {
            int index = record.gateways.removeInt(record.gateways.size() - 1);
            double angle = 2.0 * (-Math.PI + Math.PI / GATEWAYS * index);
            BlockPos at = new BlockPos(Mth.floor(GATEWAY_RING * Math.cos(angle)), GATEWAY_Y, Mth.floor(GATEWAY_RING * Math.sin(angle)));
            level.levelEvent(3000, at, 0);
            level.registryAccess().registry(Registries.CONFIGURED_FEATURE)
                    .flatMap(features -> features.getHolder(EndFeatures.END_GATEWAY_DELAYED))
                    .ifPresent(gateway -> gateway.value().place(level, level.getChunkSource().getGenerator(), RandomSource.create(), at));
        }
        record.setDirty();
    }

    /** What the End remembers of his defeats: the gateways not yet opened, and whether his egg has been given. */
    private static class Record extends SavedData {
        private final IntArrayList gateways = new IntArrayList();
        private boolean eggSet;

        Record(long seed) {
            IntStream.range(0, GATEWAYS).forEach(this.gateways::add);
            Util.shuffle(this.gateways, RandomSource.create(seed));
        }

        private Record() {
        }

        static Record load(CompoundTag tag) {
            Record record = new Record();
            record.gateways.addAll(IntArrayList.wrap(tag.getIntArray("Gateways")));
            record.eggSet = tag.getBoolean("EggSet");
            return record;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putIntArray("Gateways", this.gateways.toIntArray());
            tag.putBoolean("EggSet", this.eggSet);
            return tag;
        }
    }
}
