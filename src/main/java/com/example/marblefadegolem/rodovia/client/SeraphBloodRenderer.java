package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.SeraphBlood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A splash lying flat on the ground: it spreads in a blink, lies a while and soaks away. */
public class SeraphBloodRenderer extends EntityRenderer<SeraphBlood> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphblood.png");
    private static final int SOAK = 60;

    public SeraphBloodRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SeraphBlood pool, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = pool.tickCount + partialTick;
        float half = pool.size() / 2.0F * Mth.clamp(0.3F + age / 6.0F, 0.0F, 1.0F);
        int alpha = (int) (235 * Mth.clamp((SeraphBlood.LIFETIME - age) / SOAK, 0.0F, 1.0F));
        if (alpha < 30) {
            return;
        }
        poseStack.pushPose();
        // Each lies its own way, at its own height a hair off the ground so that none flicker where they overlap
        poseStack.translate(0.0F, 0.015F + (pool.getId() % 7) * 0.002F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(pool.getId() * 137.5F % 360.0F));
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        float[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
        for (float[] corner : corners) {
            consumer.addVertex(pose, corner[0] * half, 0.0F, corner[1] * half)
                    .setColor(255, 255, 255, alpha)
                    .setUv((corner[0] + 1) / 2, (corner[1] + 1) / 2)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(packedLight)
                    .setNormal(pose, 0.0F, 1.0F, 0.0F);
        }
        poseStack.popPose();
        super.render(pool, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphBlood pool) {
        return TEXTURE;
    }
}
