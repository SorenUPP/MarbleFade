package com.example.marblefadegolem.thuylei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The ball of fire the wyrm gathers in its jaws as it dies: round from every side, shells of glowing fire nested one in
 * another, white hot at the heart and dark crimson at the rim, the colours of its lightning, their surfaces boiling, with tongues of flame licking out of
 * it all round. As it nears its end it whitens and blazes like the sun, a glow and rays round it always turned to
 * whoever watches. Drawn with additive light, so that where the shells overlap it burns brighter.
 */
final class Fireball {
    private static final int LAT = 14;
    private static final int LON = 24;
    private static final int TONGUES = 36;
    /** Each shell, heart first: how far out it reaches, how much it boils, how fast it turns, and its colour. */
    private static final float[][] SHELLS = {
            {0.36F, 0.05F, 0.9F, 1.0F, 0.86F, 0.86F, 0.95F},
            {0.6F, 0.1F, -0.6F, 1.0F, 0.32F, 0.32F, 0.65F},
            {0.84F, 0.16F, 0.4F, 0.92F, 0.07F, 0.12F, 0.5F},
            {1.12F, 0.22F, -0.25F, 0.55F, 0.02F, 0.06F, 0.3F},
    };

    private Fireball() {
    }

    /**
     * Draws it round where the pose is, at the given size, how far it has gathered from 0 to 1, how much of it is still
     * there from 0 to 1 as it fades, and the way the camera faces, for its glow.
     */
    static void render(PoseStack poseStack, VertexConsumer consumer, float radius, float charge, float age, float alpha,
                       Quaternionf camera) {
        float throb = 1.0F + (0.03F + 0.07F * charge) * Mth.sin(age * (0.5F + 1.3F * charge))
                + 0.04F * Mth.sin(age * 2.3F + 1.0F);
        float r = radius * throb;
        float bright = (0.55F + 0.45F * charge) * alpha;
        // White hot toward the end, the heart most of all
        float sun = charge * charge;
        for (int n = 0; n < SHELLS.length; n++) {
            float[] shell = SHELLS[n];
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(age * 0.05F * shell[2]));
            poseStack.mulPose(Axis.XP.rotation(age * 0.031F * shell[2]));
            shell(consumer, poseStack.last(), r * shell[0], shell[1], age,
                    colour(shell, bright, sun * (n < 2 ? 0.9F : 0.45F)));
            poseStack.popPose();
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(age * 0.07F));
        tongues(consumer, poseStack.last(), r, charge, age, alpha);
        poseStack.popPose();
        poseStack.pushPose();
        poseStack.mulPose(camera);
        glow(consumer, poseStack.last(), r, sun * alpha, age);
        poseStack.popPose();
    }

    private static int colour(float[] shell, float bright, float white) {
        return (int) (Mth.clamp(shell[6] * bright, 0.0F, 1.0F) * 255.0F) << 24
                | (int) (Mth.lerp(white, shell[3], 1.0F) * 255.0F) << 16
                | (int) (Mth.lerp(white, shell[4], 0.88F) * 255.0F) << 8
                | (int) (Mth.lerp(white, shell[5], 0.88F) * 255.0F);
    }

    /** The sun's glow round it, fading out to nothing, and long rays turning slowly through it, facing the camera. */
    private static void glow(VertexConsumer consumer, PoseStack.Pose pose, float r, float strength, float age) {
        if (strength <= 0.01F) {
            return;
        }
        int sides = 32;
        float[][] halos = {{1.7F, 0.55F, 0xFFD8D8}, {3.2F, 0.3F, 0xFF2A30}};
        for (float[] halo : halos) {
            int middle = (int) (Mth.clamp(halo[1] * strength, 0.0F, 1.0F) * 255.0F) << 24 | (int) halo[2];
            int rim = (int) halo[2];
            float reach = r * halo[0];
            for (int i = 0; i < sides; i++) {
                float a0 = Mth.TWO_PI * i / sides;
                float a1 = Mth.TWO_PI * (i + 1) / sides;
                Vector3f centre = new Vector3f();
                Vector3f p0 = new Vector3f(Mth.cos(a0) * reach, Mth.sin(a0) * reach, 0.0F);
                Vector3f p1 = new Vector3f(Mth.cos(a1) * reach, Mth.sin(a1) * reach, 0.0F);
                quad(consumer, pose, centre, centre, p1, p0, middle, rim);
                quad(consumer, pose, p0, p1, centre, centre, rim, middle);
            }
        }
        int rays = 14;
        int root = (int) (Mth.clamp(0.45F * strength, 0.0F, 1.0F) * 255.0F) << 24 | 0xFFE6E6;
        int end = 0xFF4048;
        for (int i = 0; i < rays; i++) {
            float a = Mth.TWO_PI * i / rays + age * 0.01F;
            float length = r * (3.0F + 1.4F * Mth.sin(age * 0.13F + i * 2.1F));
            float width = r * 0.09F;
            Vector3f out = new Vector3f(Mth.cos(a), Mth.sin(a), 0.0F);
            Vector3f across = new Vector3f(-out.y, out.x, 0.0F).mul(width);
            Vector3f base = new Vector3f(out).mul(r * 0.3F);
            Vector3f tip = new Vector3f(out).mul(length);
            Vector3f left = new Vector3f(base).add(across);
            Vector3f right = new Vector3f(base).sub(across);
            quad(consumer, pose, left, right, tip, tip, root, end);
            quad(consumer, pose, tip, tip, right, left, end, root);
        }
    }

    /** A sphere whose surface heaves in slow waves, drawn from both sides so that its far half glows through. */
    private static void shell(VertexConsumer consumer, PoseStack.Pose pose, float r, float boil, float age,
                              int colour) {
        Vector3f[][] grid = new Vector3f[LAT + 1][LON + 1];
        for (int i = 0; i <= LAT; i++) {
            float theta = Mth.PI * i / LAT;
            for (int j = 0; j <= LON; j++) {
                float phi = Mth.TWO_PI * j / LON;
                float heave = 1.0F + boil * (0.6F * Mth.sin(3.0F * theta + age * 0.35F) * Mth.sin(4.0F * phi - age * 0.3F)
                        + 0.4F * Mth.sin(5.0F * phi + 7.0F * theta + age * 0.6F));
                float s = Mth.sin(theta) * r * heave;
                grid[i][j] = new Vector3f(s * Mth.cos(phi), Mth.cos(theta) * r * heave, s * Mth.sin(phi));
            }
        }
        for (int i = 0; i < LAT; i++) {
            for (int j = 0; j < LON; j++) {
                Vector3f a = grid[i][j];
                Vector3f b = grid[i + 1][j];
                Vector3f c = grid[i + 1][j + 1];
                Vector3f d = grid[i][j + 1];
                quad(consumer, pose, a, b, c, d, colour, colour);
                quad(consumer, pose, d, c, b, a, colour, colour);
            }
        }
    }

    /** Flames licking out of the ball all round, each a pair of crossed blades flickering in length, fading at the tip. */
    private static void tongues(VertexConsumer consumer, PoseStack.Pose pose, float r, float charge, float age,
                                float alpha) {
        int base = (int) (0.75F * 255.0F * (0.4F + 0.6F * charge) * alpha) << 24 | 0xFF3A3E;
        int tip = 0x8C0510;
        for (int n = 0; n < TONGUES; n++) {
            // Spread evenly over the sphere
            float y = 1.0F - 2.0F * (n + 0.5F) / TONGUES;
            float ring = Mth.sqrt(1.0F - y * y);
            float phi = n * 2.39996F;
            Vector3f out = new Vector3f(ring * Mth.cos(phi), y, ring * Mth.sin(phi));
            float reach = r * (1.15F + (0.35F + 0.45F * charge) * (0.5F + 0.5F * Mth.sin(age * 0.45F + n * 1.7F)));
            float width = r * 0.22F;
            Vector3f across = new Vector3f(out).cross(Math.abs(out.y) < 0.9F ? new Vector3f(0, 1, 0)
                    : new Vector3f(1, 0, 0)).normalize();
            Vector3f other = new Vector3f(out).cross(across).normalize();
            Vector3f root = new Vector3f(out).mul(r * 0.55F);
            Vector3f end = new Vector3f(out).mul(reach);
            for (Vector3f blade : new Vector3f[]{across, other}) {
                Vector3f left = new Vector3f(root).add(new Vector3f(blade).mul(width));
                Vector3f right = new Vector3f(root).sub(new Vector3f(blade).mul(width));
                quad(consumer, pose, left, right, end, end, base, tip);
                quad(consumer, pose, end, end, right, left, tip, base);
            }
        }
    }

    /**
     * The shockwave of the blast: a ring of light rushing outward round the given radius, bright along its middle and
     * fading off at either edge, in the flat of the pose.
     */
    static void ring(VertexConsumer consumer, PoseStack.Pose pose, float radius, float width, int rgb, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        int sides = 64;
        int bright = (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | rgb;
        int clear = rgb;
        float inner = Math.max(0.0F, radius - width);
        float outer = radius + width;
        for (int i = 0; i < sides; i++) {
            float a0 = Mth.TWO_PI * i / sides;
            float a1 = Mth.TWO_PI * (i + 1) / sides;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            Vector3f in0 = new Vector3f(c0 * inner, s0 * inner, 0.0F);
            Vector3f in1 = new Vector3f(c1 * inner, s1 * inner, 0.0F);
            Vector3f mid0 = new Vector3f(c0 * radius, s0 * radius, 0.0F);
            Vector3f mid1 = new Vector3f(c1 * radius, s1 * radius, 0.0F);
            Vector3f out0 = new Vector3f(c0 * outer, s0 * outer, 0.0F);
            Vector3f out1 = new Vector3f(c1 * outer, s1 * outer, 0.0F);
            quad(consumer, pose, in0, in1, mid1, mid0, clear, bright);
            quad(consumer, pose, mid0, mid1, in1, in0, bright, clear);
            quad(consumer, pose, mid0, mid1, out1, out0, bright, clear);
            quad(consumer, pose, out0, out1, mid1, mid0, clear, bright);
        }
    }

    /**
     * Burning pieces thrown out of the blast in every way, each a streak of white running back to orange, flown the
     * given share of the way out from 0 to 1.
     */
    static void debris(VertexConsumer consumer, PoseStack.Pose pose, float radius, float flown, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        int count = 48;
        int hot = (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | 0xFFE0E0;
        int cool = 0xE01020;
        for (int n = 0; n < count; n++) {
            float y = 1.0F - 2.0F * (n + 0.5F) / count;
            float ring = Mth.sqrt(1.0F - y * y);
            float phi = n * 2.39996F;
            Vector3f out = new Vector3f(ring * Mth.cos(phi), y, ring * Mth.sin(phi));
            // Each flies its own speed
            float speed = 0.7F + 0.6F * (0.5F + 0.5F * Mth.sin(n * 5.3F));
            float head = radius * (0.6F + 6.0F * speed * flown);
            float length = radius * (0.5F + 0.6F * speed) * (1.0F - 0.5F * flown);
            float width = radius * 0.05F;
            Vector3f across = new Vector3f(out).cross(Math.abs(out.y) < 0.9F ? new Vector3f(0, 1, 0)
                    : new Vector3f(1, 0, 0)).normalize();
            Vector3f other = new Vector3f(out).cross(across).normalize();
            Vector3f tip = new Vector3f(out).mul(head);
            Vector3f tail = new Vector3f(out).mul(Math.max(0.0F, head - length));
            for (Vector3f blade : new Vector3f[]{across, other}) {
                Vector3f left = new Vector3f(tip).add(new Vector3f(blade).mul(width));
                Vector3f right = new Vector3f(tip).sub(new Vector3f(blade).mul(width));
                quad(consumer, pose, left, right, tail, tail, hot, cool);
                quad(consumer, pose, tail, tail, right, left, cool, hot);
            }
        }
    }

    /** Four corners, the first two in one colour and the last two in the other. */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c,
                             Vector3f d, int first, int last) {
        consumer.addVertex(pose, a.x, a.y, a.z).setColor(first);
        consumer.addVertex(pose, b.x, b.y, b.z).setColor(first);
        consumer.addVertex(pose, c.x, c.y, c.z).setColor(last);
        consumer.addVertex(pose, d.x, d.y, d.z).setColor(last);
    }
}
