package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * While Thuy Lei has you in the air the camera steps out behind you and a dark red glow closes in from the edges. Your own
 * view comes back once you are down. When a dragon has you, or his eyes are on you, it
 * draws further off so that both can be seen, and in the second case your gaze is turned down toward him.
 */
public class SkyCinema {
    /** Ticks the view lingers on the landing. */
    private static final int LINGER = 28;
    /** How far in from the edge the red reaches, as a share of the height, and how strong it is at the edge. */
    private static final float EDGE_SHARE = 0.45F;
    private static final int EDGE_ALPHA = 170;
    /** Blocks the camera stands off while a dragon has you. */
    private static final float FAR = 10.0F;

    private static boolean seized;
    private static float far;
    private static float lastFar;

    private static CameraType before;
    private static int left;
    private static float bars;
    private static float lastBars;

    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean caught = minecraft.player != null && (minecraft.player.hasEffect(ThuyLeiRegistry.LAUNCHED)
                || minecraft.player.hasEffect(ThuyLeiRegistry.CRUSHED));
        if (caught) {
            if (left == 0) {
                before = minecraft.options.getCameraType();
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            left = LINGER;
        } else if (left > 0 && --left == 0) {
            minecraft.options.setCameraType(before);
        }
        boolean held = minecraft.player != null && (minecraft.player.getVehicle() instanceof ThuyLeiDragon
                || minecraft.player.getVehicle() instanceof ThuyLeiSnare);
        if (minecraft.player != null && minecraft.player.getVehicle() instanceof ThuyLeiSnare snare
                && snare.owner() != null) {
            watch(minecraft.player, snare.owner());
        }
        if (held && !seized) {
            // No telling them how to get off a mount they cannot get off
            minecraft.gui.setOverlayMessage(Component.empty(), false);
        }
        seized = left > 0 && (seized || held);
        lastFar = far;
        far = Mth.clamp(far + (seized ? 0.1F : -0.1F), 0.0F, 1.0F);
        lastBars = bars;
        bars = Mth.clamp(bars + (left > 0 ? 0.2F : -0.2F), 0.0F, 1.0F);
    }

    /** Turns the gaze a step toward him, off to one side so that the rays do not hide behind your own back. */
    private static void watch(Player player, Entity boss) {
        Vec3 to = boss.getEyePosition().subtract(player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) + 38.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())) * 0.6F;
        player.setYRot(player.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - player.getYRot()), -9.0F, 9.0F));
        player.setXRot(player.getXRot() + Mth.clamp(pitch - player.getXRot(), -5.0F, 5.0F));
    }

    public static void distance(CalculateDetachedCameraDistanceEvent event) {
        float share = Mth.lerp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), lastFar, far);
        if (share > 0.0F) {
            event.setDistance(Mth.lerp(share, event.getDistance(), FAR));
        }
    }

    public static void draw(RenderGuiEvent.Post event) {
        float shown = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(true), lastBars, bars);
        if (shown <= 0.0F) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // Dark red closing in from every edge, throbbing slowly, with the middle left clear
        float time = Minecraft.getInstance().level == null ? 0.0F : Minecraft.getInstance().level.getGameTime();
        float throb = 0.85F + 0.15F * Mth.sin(time * 0.25F);
        // One pixel a ring, so that no rings show
        int steps = (int) (EDGE_SHARE * height);
        for (int i = 0; i < steps; i++) {
            float fade = 1.0F - (float) i / steps;
            int alpha = (int) (EDGE_ALPHA * shown * throb * fade * fade * fade);
            int colour = alpha << 24 | 0x2A0206;
            int inset = i;
            int step = 1;
            graphics.fill(inset, inset, width - inset, inset + step, colour);
            graphics.fill(inset, height - inset - step, width - inset, height - inset, colour);
            graphics.fill(inset, inset + step, inset + step, height - inset - step, colour);
            graphics.fill(width - inset - step, inset + step, width - inset, height - inset - step, colour);
        }
    }
}
