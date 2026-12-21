package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class ThuyLeiRenderer extends MobRenderer<ThuyLei, ThuyLeiModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/thuylei/thuy_lei.png");

    public ThuyLeiRenderer(EntityRendererProvider.Context context) {
        super(context, new ThuyLeiModel(context.getResourceManager()), 0.5F);
        this.addLayer(new EyeLight(this));
        this.addLayer(new Glow(this));
    }

    /** As the dragon there is no man to draw. */
    @Override
    public boolean shouldRender(ThuyLei boss, Frustum frustum, double x, double y, double z) {
        return !boss.isDragon() && super.shouldRender(boss, frustum, x, y, z);
    }

    @Override
    public void render(ThuyLei boss, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light) {
        super.render(boss, yaw, partialTick, poseStack, buffer, light);
        if (boss.isFast() && !boss.isDragon() && !boss.isInvisible()) {
            this.glitch(boss, partialTick, poseStack, buffer);
        }
    }

    private static final int RED = 0xFF2034;
    private static final int GOLD = 0xE6A82E;

    /**
     * His speed, drawn: his outline split into crimson and gold and flickering, and a broken trail of afterimages behind
     * him that jump about and drop out like a signal breaking up.
     */
    private void glitch(ThuyLei boss, float partialTick, PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer glow = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        double x = Mth.lerp(partialTick, boss.xo, boss.getX());
        double y = Mth.lerp(partialTick, boss.yo, boss.getY());
        double z = Mth.lerp(partialTick, boss.zo, boss.getZ());
        float body = Mth.rotLerp(partialTick, boss.yBodyRotO, boss.yBodyRot);
        double sideX = Math.cos(body * Mth.DEG_TO_RAD);
        double sideZ = Math.sin(body * Mth.DEG_TO_RAD);
        int frame = boss.tickCount;
        double[] back = boss.ghost(4);
        float moving = back == null ? 0.0F
                : (float) Mth.clamp((Math.sqrt(Mth.square(back[0] - x) + Mth.square(back[2] - z)) - 0.3) / 1.2,
                0.0, 1.0);
        // The split: wider and brighter the faster he goes, gone for a frame now and then
        if (noise(frame, 1) > 0.12F) {
            double split = 0.04 + 0.08 * moving + (noise(frame, 2) > 0.85F ? 0.12 : 0.0);
            int alpha = (int) (70 + 80 * moving);
            this.ghostAt(poseStack, glow, sideX * split, 0.0, sideZ * split, body, RED, alpha);
            this.ghostAt(poseStack, glow, -sideX * split, 0.0, -sideZ * split, body, GOLD, alpha);
        }
        if (moving <= 0.0F) {
            return;
        }
        // The trail: a few of where he was, slipped sideways at random, some missing
        for (int i = 1; i <= 6; i++) {
            double[] ghost = boss.ghost(i * 2);
            if (ghost == null) {
                break;
            }
            if (noise(frame / 2 + i * 13, 3) < 0.2F) {
                continue;
            }
            double slip = (noise(frame / 2 + i * 7, 4) - 0.5F) * 0.5;
            float fade = 1.0F - i / 7.0F;
            this.ghostAt(poseStack, glow, ghost[0] - x + sideX * slip, ghost[1] - y, ghost[2] - z + sideZ * slip,
                    (float) ghost[3], i % 2 == 0 ? RED : GOLD, (int) (170 * fade * moving));
        }
    }

    /** The model as it is posed now, somewhere else, in one flat colour. */
    private void ghostAt(PoseStack poseStack, VertexConsumer consumer, double dx, double dy, double dz, float body,
                         int rgb, int alpha) {
        if (alpha <= 4) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(dx, dy, dz);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - body));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        this.model.renderToBuffer(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                Math.min(alpha, 255) << 24 | rgb);
        poseStack.popPose();
    }

    /** The same number from zero to one for the same frame and channel. */
    private static float noise(int frame, int channel) {
        int h = frame * 374761393 + channel * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLei boss) {
        return TEXTURE;
    }

    /** As he changes, the whole of him lights up crimson and gold, pulsing faster as it builds. */
    private static class Glow extends RenderLayer<ThuyLei, ThuyLeiModel> {
        Glow(ThuyLeiRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ThuyLei boss,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            float glow = boss.glow(partialTick);
            if (glow <= 0.0F || boss.isInvisible()) {
                return;
            }
            float pulse = 0.65F + 0.35F * Mth.sin(ageInTicks * (0.5F + glow * 1.6F));
            int alpha = (int) (Mth.clamp(glow * pulse, 0.0F, 1.0F) * 230.0F);
            // Gold at the heart of it as it nears the burst
            int green = 70 + (int) (glow * 140.0F);
            int blue = 50 + (int) (glow * 40.0F);
            this.getParentModel().renderToBuffer(poseStack,
                    buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, alpha << 24 | 255 << 16 | green << 8 | blue);
        }
    }

    /** His red eyes burn at full brightness, even in the dark. */
    private static class EyeLight extends RenderLayer<ThuyLei, ThuyLeiModel> {
        EyeLight(ThuyLeiRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ThuyLei boss,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (boss.isInvisible()) {
                return;
            }
            this.getParentModel().renderEyes(poseStack,
                    buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
        }
    }
}
