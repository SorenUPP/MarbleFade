package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.ThuyLeiBlight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The corrupted half of the arena: a flickering outline while it is only marked, then a glitching crimson ground,
 * cell by cell flaring and fading, with a burning rim round its edge.
 */
public class ThuyLeiBlightRenderer extends EntityRenderer<ThuyLeiBlight> {
    private static final int SECTORS = 56;
    private static final float RING = 2.5F;
    private static final float UP = 0.08F;

    public ThuyLeiBlightRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ThuyLeiBlight blight, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiBlight blight, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light) {
        float age = blight.tickCount + partialTick;
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        Matrix4f matrix = poseStack.last().pose();
        float radius = blight.radius();
        float angle = blight.angle();
        float strength = blight.strength(partialTick);
        if (age < ThuyLeiBlight.WARN) {
            // Only marked: the outline of the half flickering, faster as the breath comes
            float alpha = 0.35F + 0.35F * Mth.sin(age * (0.6F + age * 0.04F));
            outline(consumer, matrix, angle, radius, 0.9F, alpha, blight.whole());
            return;
        }
        float reach = radius * blight.spread(partialTick);
        boolean whole = blight.whole();
        int sectors = whole ? SECTORS * 2 : SECTORS;
        float span = whole ? Mth.TWO_PI : Mth.PI;
        int frame = (int) (age / 3.0F);
        int rings = Mth.ceil(reach / RING);
        for (int ring = 0; ring < rings; ring++) {
            float r0 = ring * RING;
            float r1 = Math.min(reach, r0 + RING);
            for (int s = 0; s < sectors; s++) {
                float a0 = angle - Mth.HALF_PI + span * s / sectors;
                float a1 = angle - Mth.HALF_PI + span * (s + 1) / sectors;
                // Each cell flickers on its own, a few flaring bright now and then like a glitch
                int hash = (ring * 73856093) ^ (s * 19349663) ^ (frame * 83492791);
                float noise = ((hash >>> 8) & 255) / 255.0F;
                boolean flare = noise > 0.93F;
                float alpha = (flare ? 0.55F : 0.12F + 0.22F * noise) * strength;
                float red = flare ? 1.0F : 0.7F;
                float green = flare ? 0.25F : 0.03F;
                float blue = flare ? 0.3F : 0.08F;
                cell(consumer, matrix, r0, r1, a0, a1, red, green, blue, alpha);
            }
        }
        outline(consumer, matrix, angle, reach, 1.2F, (0.45F + 0.2F * Mth.sin(age * 0.5F)) * strength, whole);
        super.render(blight, yaw, partialTick, poseStack, buffer, light);
    }

    /** The rim of the half: its arc and the straight line across the middle of the arena. */
    private static void outline(VertexConsumer consumer, Matrix4f matrix, float angle, float radius, float width,
                                float alpha, boolean whole) {
        int sectors = whole ? SECTORS * 2 : SECTORS;
        float span = whole ? Mth.TWO_PI : Mth.PI;
        for (int s = 0; s < sectors; s++) {
            float a0 = angle - Mth.HALF_PI + span * s / sectors;
            float a1 = angle - Mth.HALF_PI + span * (s + 1) / sectors;
            cell(consumer, matrix, Math.max(0.0F, radius - width), radius, a0, a1, 1.0F, 0.15F, 0.2F, alpha);
        }
        if (whole) {
            return;
        }
        float cx = Mth.cos(angle + Mth.HALF_PI);
        float cz = Mth.sin(angle + Mth.HALF_PI);
        float ox = Mth.cos(angle) * width;
        float oz = Mth.sin(angle) * width;
        quad(consumer, matrix, -cx * radius, -cz * radius, cx * radius, cz * radius,
                cx * radius + ox, cz * radius + oz, -cx * radius + ox, -cz * radius + oz, 1.0F, 0.15F, 0.2F, alpha);
    }

    private static void cell(VertexConsumer consumer, Matrix4f matrix, float r0, float r1, float a0, float a1,
                             float red, float green, float blue, float alpha) {
        quad(consumer, matrix, Mth.cos(a0) * r0, Mth.sin(a0) * r0, Mth.cos(a0) * r1, Mth.sin(a0) * r1,
                Mth.cos(a1) * r1, Mth.sin(a1) * r1, Mth.cos(a1) * r0, Mth.sin(a1) * r0, red, green, blue, alpha);
    }

    /** A flat quad on the ground, seen from above or below. */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1,
                             float x2, float z2, float x3, float z3, float red, float green, float blue, float alpha) {
        float[][] points = {{x0, z0}, {x1, z1}, {x2, z2}, {x3, z3}};
        for (int k = 0; k < 4; k++) {
            consumer.addVertex(matrix, points[k][0], UP, points[k][1]).setColor(red, green, blue, alpha);
        }
        for (int k = 3; k >= 0; k--) {
            consumer.addVertex(matrix, points[k][0], UP, points[k][1]).setColor(red, green, blue, alpha);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiBlight blight) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
