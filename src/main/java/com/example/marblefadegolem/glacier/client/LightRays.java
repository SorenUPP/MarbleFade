package com.example.marblefadegolem.glacier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Beams of light bursting out of a golem, after the dying ender dragon's: more, longer and wider the further
 * along the show is. White at the heart, fading out to ice blue or crimson.
 */
public class LightRays {
    private static final int MAX_RAYS = 60;

    /**
     * The same rays every frame.
     * The last moment turns solid white.
     * A triangle written as a quad with its first corner doubled, in both windings.
     */
    static void render(PoseStack poseStack, MultiBufferSource buffer, float progress) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        RandomSource random = RandomSource.create(432L);
        int rays = 4 + (int) ((progress + progress * progress) / 2.0F * MAX_RAYS);
        float fade = Mth.clamp((progress - 0.9F) * 10.0F, 0.0F, 1.0F);

        poseStack.pushPose();
        for (int i = 0; i < rays; i++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(random.nextFloat() * 360.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(random.nextFloat() * 360.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(random.nextFloat() * 360.0F + progress * 90.0F));
            float length = 2.0F + random.nextFloat() * 5.0F * (0.4F + progress);
            float width = 0.2F + random.nextFloat() * 0.6F * progress + fade;
            boolean ice = i % 2 == 0;
            int red = ice ? 120 : 220;
            int green = ice ? 210 : 30;
            int blue = ice ? 255 : 60;

            float[][] end = {{-0.866F * width, length, -0.5F * width}, {0.866F * width, length, -0.5F * width},
                    {0.0F, length, width}};
            PoseStack.Pose pose = poseStack.last();
            for (int side = 0; side < 3; side++) {
                float[] a = end[side];
                float[] b = end[(side + 1) % 3];
                for (float[][] face : new float[][][] {{a, b}, {b, a}}) {
                    consumer.addVertex(pose, 0.0F, 0.0F, 0.0F).setColor(255, 255, 255, 110);
                    consumer.addVertex(pose, 0.0F, 0.0F, 0.0F).setColor(255, 255, 255, 110);
                    consumer.addVertex(pose, face[0][0], face[0][1], face[0][2]).setColor(red, green, blue, 0);
                    consumer.addVertex(pose, face[1][0], face[1][1], face[1][2]).setColor(red, green, blue, 0);
                }
            }
        }
        poseStack.popPose();
    }
}
