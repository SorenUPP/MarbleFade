package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The dark closing in while MarbleFade charges in the air and shoots: black fog drawn in from afar until it
 * starts just behind the boss, so it and its spears always stand out against black. It lifts once the last
 * spear is away. Blindness and the like still close in further, on top of this.
 */
public class BarrageDarkness {
    private static final double RANGE = 200.0;
    /** Room past the boss for its formation of spears. */
    private static final float CLEAR_BEHIND = 8.0F;
    /** Blocks from there to solid black. */
    private static final float FADE = 8.0F;

    /**
     * Closing steadily from as far as can be seen, down to just behind the boss.
     * The sky is all behind the boss.
     * Backing out past the render distance mustn't get rid of the dark.
     * Never opening up what blindness or water already hides.
     * Or the new distances are ignored.
     */
    public static void fog(ViewportEvent.RenderFog event) {
        GolemBoss golem = boss();
        if (golem == null) {
            return;
        }
        float dark = dark(golem, (float) event.getPartialTick());
        if (dark <= 0.0F) {
            return;
        }
        float open = event.getFarPlaneDistance();
        float near;
        float far;
        if (event.getMode() == FogRenderer.FogMode.FOG_SKY) {
            near = 0.0F;
            far = Mth.lerp(dark, open, 1.0F);
        } else {
            float behind = (float) event.getCamera().getPosition()
                    .distanceTo(golem.getPosition((float) event.getPartialTick())) + CLEAR_BEHIND;
            behind = Math.min(behind, open * 0.85F);
            near = Mth.lerp(dark, open, behind);
            far = Mth.lerp(dark, open + FADE, behind + FADE);
        }
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), near));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), far));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    public static void colour(ViewportEvent.ComputeFogColor event) {
        GolemBoss golem = boss();
        if (golem == null) {
            return;
        }
        float light = 1.0F - dark(golem, (float) event.getPartialTick());
        event.setRed(event.getRed() * light);
        event.setGreen(event.getGreen() * light);
        event.setBlue(event.getBlue() * light);
    }

    /** The nearest golem in the middle of its barrage. */
    private static GolemBoss boss() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.player.isSpectator()) {
            return null;
        }
        GolemBoss nearest = null;
        double best = RANGE;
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
