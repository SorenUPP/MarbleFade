package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.ThuyLeiBolt;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The game's lightning, drawn the way it draws its own, a jagged line of glowing square tubes in layers, each wider
 * and fainter, but crimson, along any line at all, and flickering to a new shape every other tick.
 */
public class ThuyLeiBoltRenderer extends EntityRenderer<ThuyLeiBolt> {
    /** The layers from the white-hot core out to the dark red glow: half widths and colours. */
    private static final float[] WIDTHS = {0.06F, 0.13F, 0.24F, 0.4F};
    private static final float[][] COLOURS = {
            {1.0F, 0.86F, 0.86F}, {1.0F, 0.32F, 0.32F}, {0.92F, 0.07F, 0.12F}, {0.55F, 0.02F, 0.06F}};

    public ThuyLeiBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ThuyLeiBolt bolt, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiBolt bolt, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light) {
        float age = bolt.tickCount + partialTick;
        if (age > ThuyLeiBolt.LIFE) {
            return;
        }
        Vec3 reach = bolt.reach();
        double length = reach.length();
        if (length < 0.5) {
            return;
        }
        // Full at once, then fading as it goes
        float fade = age < 2.0F ? 1.0F : Mth.clamp(1.0F - (age - 2.0F) / (ThuyLeiBolt.LIFE - 2.0F), 0.0F, 1.0F);
        RandomSource random = RandomSource.create(bolt.getId() * 341873128712L + (bolt.tickCount / 2) * 132897987541L);
        Vec3 axis = reach.scale(1.0 / length);
        Vec3 u = Math.abs(axis.y) < 0.9 ? axis.cross(new Vec3(0.0, 1.0, 0.0)).normalize()
                : axis.cross(new Vec3(1.0, 0.0, 0.0)).normalize();
        Vec3 v = axis.cross(u).normalize();
        int count = Mth.clamp((int) (length / 2.2), 4, 40);
        double jag = Mth.clamp(length * 0.045, 0.35, 2.2);
        Vec3[] points = new Vec3[count + 1];
        for (int i = 0; i <= count; i++) {
            double along = length * i / count;
            // Pinned at both ends, wildest in the middle
            double free = i == 0 || i == count ? 0.0 : jag * (0.4 + 0.6 * Math.sin(Math.PI * i / count));
            points[i] = axis.scale(along).add(u.scale((random.nextDouble() * 2.0 - 1.0) * free))
                    .add(v.scale((random.nextDouble() * 2.0 - 1.0) * free));
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        Matrix4f matrix = poseStack.last().pose();
        float width = bolt.width();
        line(consumer, matrix, points, width, fade);
        // A few forks breaking off the main stroke
        int forks = 1 + (int) (length / 18.0);
        for (int f = 0; f < forks && count > 3; f++) {
            int from = 1 + random.nextInt(count - 2);
            int steps = 2 + random.nextInt(4);
            Vec3[] fork = new Vec3[steps + 1];
            fork[0] = points[from];
            Vec3 drift = axis.add(u.scale(random.nextDouble() * 2.4 - 1.2)).add(v.scale(random.nextDouble() * 2.4 - 1.2))
                    .normalize();
            for (int s = 1; s <= steps; s++) {
                fork[s] = fork[s - 1].add(drift.scale(length / count * 0.9))
                        .add(u.scale((random.nextDouble() * 2.0 - 1.0) * jag * 0.5))
                        .add(v.scale((random.nextDouble() * 2.0 - 1.0) * jag * 0.5));
            }
            line(consumer, matrix, fork, width * 0.5F, fade * 0.8F);
        }
        super.render(bolt, yaw, partialTick, poseStack, buffer, light);
    }

    private static void line(VertexConsumer consumer, Matrix4f matrix, Vec3[] points, float width, float fade) {
        for (int layer = 0; layer < WIDTHS.length; layer++) {
            float[] colour = COLOURS[layer];
            float alpha = 0.38F * fade;
            for (int i = 0; i + 1 < points.length; i++) {
                // Thinning toward the far end
                float near = WIDTHS[layer] * width * (1.0F - 0.5F * i / points.length);
                float far = WIDTHS[layer] * width * (1.0F - 0.5F * (i + 1) / points.length);
                tube(consumer, matrix, points[i], points[i + 1], near, far, colour, alpha);
            }
        }
    }

    /** A square tube from one point to the next, seen from either side. */
    private static void tube(VertexConsumer consumer, Matrix4f matrix, Vec3 a, Vec3 b, float wa, float wb,
                             float[] colour, float alpha) {
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1.0E-6) {
            return;
        }
        axis = axis.normalize();
        Vec3 u = Math.abs(axis.y) < 0.9 ? axis.cross(new Vec3(0.0, 1.0, 0.0)).normalize()
                : axis.cross(new Vec3(1.0, 0.0, 0.0)).normalize();
        Vec3 v = axis.cross(u).normalize();
        Vec3[] corners = {u.add(v), u.subtract(v), u.scale(-1.0).subtract(v), v.subtract(u)};
        for (int k = 0; k < 4; k++) {
            Vec3 c0 = corners[k];
            Vec3 c1 = corners[(k + 1) % 4];
            Vec3 p0 = a.add(c0.scale(wa));
            Vec3 p1 = b.add(c0.scale(wb));
            Vec3 p2 = b.add(c1.scale(wb));
            Vec3 p3 = a.add(c1.scale(wa));
            vertex(consumer, matrix, p0, colour, alpha);
            vertex(consumer, matrix, p1, colour, alpha);
            vertex(consumer, matrix, p2, colour, alpha);
            vertex(consumer, matrix, p3, colour, alpha);
            vertex(consumer, matrix, p3, colour, alpha);
            vertex(consumer, matrix, p2, colour, alpha);
            vertex(consumer, matrix, p1, colour, alpha);
            vertex(consumer, matrix, p0, colour, alpha);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 p, float[] colour, float alpha) {
        consumer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z).setColor(colour[0], colour[1], colour[2], alpha);
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiBolt bolt) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
