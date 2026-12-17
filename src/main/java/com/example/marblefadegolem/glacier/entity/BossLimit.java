package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.MarbleFadeGolem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Only one fight at a time: while a Glacier, Ember or MarbleFade is alive anywhere on the server (in any loaded
 * dimension), no other can be spawned. The Glacier's own twin is the one exception. Bosses loading back in from
 * disk are never blocked, and neither are ones that were already there.
 */
public final class BossLimit {
    /** Put on the Ember that a Glacier brings along, so it is let in. */
    public static final String TWIN_TAG = MarbleFadeGolem.MODID + ".twin";
    /** Players this close to the blocked spawn are told why. */
    private static final double TELL_RANGE = 48.0;

    private BossLimit() {
    }

    /** Turns a new boss away if another one lives. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof GolemBoss boss)
                || boss.getTags().contains(TWIN_TAG)) {
            return;
        }
        MinecraftServer server = event.getLevel().getServer();
        if (server == null || !anotherAlive(server, boss)) {
            return;
        }
        event.setCanceled(true);
        for (ServerPlayer player : ((ServerLevel) event.getLevel()).players()) {
            if (player.distanceToSqr(boss) <= TELL_RANGE * TELL_RANGE) {
                player.displayClientMessage(Component.translatable("message.marblefadegolem.boss_exists"), true);
            }
        }
    }

    /** Whether any boss other than this one is alive in a loaded chunk of any dimension. */
    private static boolean anotherAlive(MinecraftServer server, GolemBoss boss) {
        for (ServerLevel level : server.getAllLevels()) {
            if (!level.getEntities(EntityTypeTest.forClass(GolemBoss.class), other -> other != boss && other.isAlive())
                    .isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
