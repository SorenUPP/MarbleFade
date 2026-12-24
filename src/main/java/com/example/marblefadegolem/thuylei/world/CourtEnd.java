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
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiIllusion;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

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
    /** How long with no one near before he gathers himself, whole again, back where he stands. */
    public static final int ALONE = 600;
    /** How near someone must be for him not to be alone. */
    public static final double NEAR = 128.0;
    /** How long after he is beaten before he is back in his court. */
    private static final int RETURN = 12000;
    /** How often the court is checked for him. */
    private static final int CHECK = 100;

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
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.END
                    && level.getGameTime() % CHECK == 0) {
                keep(level);
            }
        });
    }

    private static Record record(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> new Record(level.getSeed()), (tag, lookup) -> Record.load(tag)),
                "marblefadegolem_court");
    }

    /** Whether anyone is near enough to him that he is not alone. */
    public static boolean watched(Entity boss) {
        return boss.level().players().stream().anyMatch(player -> !player.isSpectator() && player.isAlive()
                && player.distanceToSqr(boss) < NEAR * NEAR);
    }

    /** Remembers where he is, in either shape, and where his place in the court is. */
    public static void track(ServerLevel level, Mob boss, BlockPos home) {
        if (level.dimension() != Level.END) {
            return;
        }
        Record record = record(level);
        record.boss = boss.getUUID();
        record.last = boss.blockPosition().asLong();
        record.home = home.asLong();
        record.placed = true;
        record.setDirty();
    }

    /**
     * He is always in his court: if he is gone from it without being beaten, fallen into the void or lost some other
     * way, or long enough after he was, he is back where he stood. Only judged where the court and where he was last
     * seen are both loaded, so he is never doubled while somewhere out of sight.
     */
    private static void keep(ServerLevel level) {
        if (!level.hasChunk(0, 0)) {
            return;
        }
        BlockPos centre = CrimsonCourt.centre(level);
        if (centre == null) {
            return;
        }
        Record record = record(level);
        if (record.boss != null && level.getEntity(record.boss) != null) {
            return;
        }
        BlockPos last = record.placed ? BlockPos.of(record.last) : centre;
        if (!level.areEntitiesLoaded(ChunkPos.asLong(centre)) || !level.areEntitiesLoaded(ChunkPos.asLong(last))) {
            return;
        }
        List<Mob> found = level.getEntitiesOfClass(Mob.class, new AABB(centre).inflate(140.0, 160.0, 140.0),
                CourtEnd::isHim);
        if (found.isEmpty()) {
            found = level.getEntitiesOfClass(Mob.class, new AABB(last).inflate(48.0), CourtEnd::isHim);
        }
        if (!found.isEmpty()) {
            Mob boss = found.get(0);
            record.boss = boss.getUUID();
            record.setDirty();
            return;
        }
        if (record.victory > 0 && level.getGameTime() - record.victory < RETURN) {
            return;
        }
        BlockPos home = record.placed ? BlockPos.of(record.home) : stand(level, centre);
        ThuyLei boss = ThuyLeiRegistry.THUY_LEI.get().create(level);
        if (boss == null) {
            return;
        }
        boss.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 90.0F, 0.0F);
        boss.setPersistenceRequired();
        level.addFreshEntity(boss);
        track(level, boss, home);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, boss.getX(), boss.getY(1.0), boss.getZ(), 80, 0.4, 1.0, 0.4,
                0.1);
        level.playSound(null, home, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2.0F, 0.6F);
    }

    private static boolean isHim(Mob mob) {
        return mob.isAlive() && (mob instanceof ThuyLeiWyrm || (mob instanceof ThuyLei && !(mob instanceof ThuyLeiIllusion)));
    }

    /** The first open place to stand on at the court's middle. */
    private static BlockPos stand(ServerLevel level, BlockPos centre) {
        BlockPos at = centre;
        for (int i = 0; i < 16; i++) {
            if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir()
                    && !level.getBlockState(at.below()).isAir()) {
                return at;
            }
            at = at.above();
        }
        return centre.above();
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
        Record record = record(level);
        record.victory = level.getGameTime();
        record.boss = null;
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

    /**
     * What the End remembers of him: the gateways not yet opened, whether his egg has been given, who he is, where he
     * was last seen and where his place is, and when he was last beaten.
     */
    private static class Record extends SavedData {
        private final IntArrayList gateways = new IntArrayList();
        private boolean eggSet;
        @Nullable
        private UUID boss;
        private boolean placed;
        private long last;
        private long home;
        private long victory;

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
            if (tag.hasUUID("Boss")) {
                record.boss = tag.getUUID("Boss");
            }
            record.placed = tag.getBoolean("Placed");
            record.last = tag.getLong("Last");
            record.home = tag.getLong("Home");
            record.victory = tag.getLong("Victory");
            return record;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putIntArray("Gateways", this.gateways.toIntArray());
            tag.putBoolean("EggSet", this.eggSet);
            if (this.boss != null) {
                tag.putUUID("Boss", this.boss);
            }
            tag.putBoolean("Placed", this.placed);
            tag.putLong("Last", this.last);
            tag.putLong("Home", this.home);
            tag.putLong("Victory", this.victory);
            return tag;
        }
    }
}
