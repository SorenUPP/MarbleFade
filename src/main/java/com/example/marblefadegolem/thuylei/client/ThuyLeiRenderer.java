package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.mojang.blaze3d.vertex.PoseStack;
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
