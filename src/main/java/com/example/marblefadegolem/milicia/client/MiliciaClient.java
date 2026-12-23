package com.example.marblefadegolem.milicia.client;

import com.example.marblefadegolem.milicia.Homing;
import com.example.marblefadegolem.milicia.MiliciaRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * The holder's side of the Bow of Milicia: its draw, the view narrowing as the game's bow does, and the targeting
 * reticle that closes on whatever it has locked onto, seen through walls, cyan while drawing and red once fully drawn.
 */
public class MiliciaClient {
    private static final int CYAN = 0x00D6FF;
    private static final int RED = 0xFF3C46;
    /** Ticks the reticle takes to close in on a new lock. */
    private static final float CLOSE = 6.0F;

    @Nullable
    private static Entity locked;
    private static int lockedTicks;

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            var bow = MiliciaRegistry.BOW_OF_MILICIA.get();
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> entity == null || entity.getUseItem() != stack ? 0.0F
                            : (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks()) / 20.0F);
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                            ? 1.0F : 0.0F);
        }));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(MiliciaClient::reticle);
        NeoForge.EVENT_BUS.addListener((ComputeFovModifierEvent event) -> {
            float pull = pull(event.getPlayer());
            if (pull > 0.0F) {
                event.setNewFovModifier(event.getNewFovModifier() * (1.0F - Math.min(1.0F, pull * pull) * 0.15F));
            }
        });
    }

    /** How far the bow is drawn, from nothing to full, or 0 when it is not being drawn. */
    private static float pull(LivingEntity entity) {
        ItemStack using = entity.getUseItem();
        if (!entity.isUsingItem() || !using.is(MiliciaRegistry.BOW_OF_MILICIA.get())) {
            return 0.0F;
        }
        return BowItem.getPowerForTime(using.getUseDuration(entity) - entity.getUseItemRemainingTicks());
    }

    /** While drawing, keeps the lock on what is aimed at, with a beep each time it settles on something new. */
    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || pull(player) <= 0.0F && !drawing(player)) {
            locked = null;
            return;
        }
        Entity now = Homing.find(player);
        if (now != locked) {
            locked = now;
            lockedTicks = 0;
            if (now != null) {
                player.playSound(SoundEvents.NOTE_BLOCK_BIT.value(), 0.5F, 1.8F);
            }
        } else {
            lockedTicks++;
            if (now != null && pull(player) >= 1.0F && lockedTicks % 10 == 0) {
                player.playSound(SoundEvents.NOTE_BLOCK_BIT.value(), 0.3F, 2.0F);
            }
        }
    }

    private static boolean drawing(LivingEntity entity) {
        return entity.isUsingItem() && entity.getUseItem().is(MiliciaRegistry.BOW_OF_MILICIA.get());
    }

    /**
     * The reticle round the locked target, facing the eye: four brackets closing in and turning, a broken ring turning
     * the other way inside them, and a point at the heart of it.
     */
    private static void reticle(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        Entity target = locked;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || player == null || target == null
                || !drawing(player)) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float age = lockedTicks + partialTick;
        float close = Mth.clamp(age / CLOSE, 0.0F, 1.0F);
        boolean full = pull(player) >= 1.0F;
        int colour = full ? RED : CYAN;
        int alpha = (int) (255 * (full ? 0.75F + 0.25F * Mth.sin(age * 0.8F) : 0.85F) * close);
        int argb = alpha << 24 | colour;

        Vec3 camera = event.getCamera().getPosition();
        Vec3 at = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.5, 0.0);
        float size = Math.max(target.getBbWidth(), target.getBbHeight()) * 0.75F + 0.4F;
        // Never too small to see, however far off
        size = Math.max(size, (float) at.distanceTo(camera) * 0.045F);
        size *= 1.0F + 1.5F * (1.0F - close) * (1.0F - close);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        pose.mulPose(event.getCamera().rotation());
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.textBackgroundSeeThrough());
        Matrix4f matrix = pose.last().pose();

        float spin = age * 0.06F;
        float arm = size * 0.35F;
        float thick = Math.max(0.04F, size * 0.08F);
        for (int corner = 0; corner < 4; corner++) {
            float a = spin + corner * Mth.HALF_PI + Mth.PI / 4.0F;
            float cx = Mth.cos(a) * size;
            float cy = Mth.sin(a) * size;
            // Each bracket's two arms run back from its corner along the square round the target
            float ux = -Mth.cos(a - Mth.PI / 4.0F);
            float uy = -Mth.sin(a - Mth.PI / 4.0F);
            float vx = -Mth.cos(a + Mth.PI / 4.0F);
            float vy = -Mth.sin(a + Mth.PI / 4.0F);
            bar(consumer, matrix, cx, cy, cx + ux * arm, cy + uy * arm, thick, argb);
            bar(consumer, matrix, cx, cy, cx + vx * arm, cy + vy * arm, thick, argb);
        }
        float ring = size * 0.55F;
        int sides = 32;
        for (int i = 0; i < sides; i++) {
            if (i % 4 == 0) {
                continue;
            }
            float a0 = -spin * 2.0F + i * Mth.TWO_PI / sides;
            float a1 = -spin * 2.0F + (i + 1) * Mth.TWO_PI / sides;
            bar(consumer, matrix, Mth.cos(a0) * ring, Mth.sin(a0) * ring, Mth.cos(a1) * ring, Mth.sin(a1) * ring,
                    thick * 0.6F, argb);
        }
        float dot = size * 0.07F;
        quad(consumer, matrix, 0.0F, dot, dot, 0.0F, 0.0F, -dot, -dot, 0.0F, argb);
        buffers.endBatch(RenderType.textBackgroundSeeThrough());
        pose.popPose();
    }

    /** A straight bar of the given thickness from one point to another, flat to the eye. */
    private static void bar(VertexConsumer consumer, Matrix4f matrix, float x0, float y0, float x1, float y1,
                            float thick, int argb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = Mth.sqrt(dx * dx + dy * dy);
        if (length < 1.0E-5F) {
            return;
        }
        float nx = -dy / length * thick * 0.5F;
        float ny = dx / length * thick * 0.5F;
        quad(consumer, matrix, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny, argb);
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix, float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3, int argb) {
        float[][] points = {{x0, y0}, {x1, y1}, {x2, y2}, {x3, y3}};
        for (int k = 0; k < 4; k++) {
            consumer.addVertex(matrix, points[k][0], points[k][1], 0.0F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        }
        for (int k = 3; k >= 0; k--) {
            consumer.addVertex(matrix, points[k][0], points[k][1], 0.0F).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        }
    }
}
