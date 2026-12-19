package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.spiderqueen.entity.WebWrap;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** The web about whoever is caught: it snaps shut round them, sized to fit. */
public class WebWrapRenderer extends EntityRenderer<WebWrap> {
    private static final ResourceLocation TEXTURE = Mesh.texture("webwrap");
    private final QuadPart web;

    public WebWrapRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.web = new Mesh(context.getResourceManager(), "webwrap").part("web");
    }

    @Override
    public void render(WebWrap wrap, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight) {
        LivingEntity victim = wrap.victim();
        if (victim == null) {
            return;
        }
        float shut = Mth.clamp((wrap.tickCount + partialTick) / 5.0F, 0.0F, 1.0F);
        float wide = victim.getBbWidth() / 0.6F * (1.8F - 0.8F * shut);
        float tall = victim.getBbHeight() / 1.8F;
        poseStack.pushPose();
        // The model is stored upside down, as the game's own are, with the ground 1.5 blocks below its origin
        poseStack.scale(-wide, -tall, wide);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        this.web.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), packedLight,
                OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(WebWrap wrap) {
        return TEXTURE;
    }
}
