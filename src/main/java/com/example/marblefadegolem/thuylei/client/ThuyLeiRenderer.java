package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class ThuyLeiRenderer extends MobRenderer<ThuyLei, ThuyLeiModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/thuylei/thuy_lei.png");

    public ThuyLeiRenderer(EntityRendererProvider.Context context) {
        super(context, new ThuyLeiModel(context.getResourceManager()), 0.5F);
        this.addLayer(new EyeLight(this));
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLei boss) {
        return TEXTURE;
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
