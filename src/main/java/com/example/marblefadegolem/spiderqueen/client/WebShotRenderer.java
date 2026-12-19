package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.spiderqueen.entity.WebShot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** The clot of web, tumbling as it flies. */
public class WebShotRenderer extends EntityRenderer<WebShot> {
    private static final ResourceLocation TEXTURE = Mesh.texture("webshot");
    private final QuadPart web;

    public WebShotRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.web = new Mesh(context.getResourceManager(), "webshot").part("web");
    }

    @Override
    public void render(WebShot shot, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight) {
        float age = shot.tickCount + partialTick;
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.25F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 23.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(age * 31.0F));
        poseStack.translate(-this.web.pivot.x, -this.web.pivot.y, -this.web.pivot.z);
        this.web.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), packedLight,
                OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
        super.render(shot, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(WebShot shot) {
        return TEXTURE;
    }
}
