package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.shared.client.Darkness;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The dark while MarbleFade charges in the air and shoots (see Darkness). It lifts once the last spear is away.
 */
public class BarrageDarkness {
    public static void fog(ViewportEvent.RenderFog event) {
        GolemBoss golem = boss();
        if (golem != null) {
            Darkness.fog(event, golem, dark(golem, (float) event.getPartialTick()));
        }
    }

    public static void colour(ViewportEvent.ComputeFogColor event) {
        GolemBoss golem = boss();
        if (golem != null) {
            Darkness.colour(event, dark(golem, (float) event.getPartialTick()));
        }
    }

    /** The nearest golem in the middle of its barrage. */
    private static GolemBoss boss() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.player.isSpectator()) {
            return null;
        }
        GolemBoss nearest = null;
        double best = Darkness.RANGE;
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof GolemBoss golem && golem.isAlive()
                    && golem.getBarrageTick() >= GolemBoss.BARRAGE_CHARGE
                    && golem.distanceTo(minecraft.player) <= best) {
                nearest = golem;
                best = golem.distanceTo(minecraft.player);
            }
        }
        return nearest;
    }

    /** 0 to 1: rising through the charge, full while it shoots, gone just after the last spear. */
    private static float dark(GolemBoss golem, float partialTick) {
        float tick = golem.getBarrageTick() + partialTick;
        float last = GolemBoss.BARRAGE_THROW + GolemBoss.BARRAGE_SPEARS * GolemBoss.BARRAGE_INTERVAL;
        float rising = (tick - GolemBoss.BARRAGE_CHARGE) / (GolemBoss.BARRAGE_THROW - GolemBoss.BARRAGE_CHARGE);
        return Mth.clamp(Math.min(rising, 1.0F - (tick - last) / 10.0F), 0.0F, 1.0F);
    }
}
