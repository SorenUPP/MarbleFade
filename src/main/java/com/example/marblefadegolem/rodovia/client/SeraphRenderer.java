package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

public class SeraphRenderer extends MobRenderer<Seraph, EntityModel<Seraph>> {
    private static final ResourceLocation FALLEN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphfallen.png");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraph.png");
    private static final ResourceLocation SHIELD_GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraphshield.json");
    private static final ResourceLocation SHIELD_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphshield.png");
    /** Out past the thick of her wings. */
    private static final double SHIELD_RADIUS = 2.3;

    private final QuadPart shield;
    private final SeraphModel angel;
    private final SeraphFallenModel fallen;

    public SeraphRenderer(EntityRendererProvider.Context context) {
        super(context, new SeraphModel(context.getResourceManager()), 0.5F);
        this.angel = (SeraphModel) this.model;
        this.fallen = new SeraphFallenModel(context.getResourceManager());
        this.addLayer(new EyeLight(this));
        try (Reader reader = context.getResourceManager().openAsReader(SHIELD_GEOMETRY)) {
            this.shield = QuadPart.read(GsonHelper.parse(reader).getAsJsonObject("shield"));
        } catch (IOException e) {
            throw new UncheckedIOException("Missing shield geometry", e);
        }
    }

    @Override
    public void render(Seraph seraph, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight) {
        this.model = seraph.looksFallen() ? this.fallen : this.angel;
        super.render(seraph, yaw, partialTick, poseStack, buffer, packedLight);
        if (!seraph.isAlive() || seraph.isInvisible()) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            if (seraph.hasShield(i)) {
                this.drawShield(seraph, i, partialTick, poseStack, buffer);
            }
        }
    }

    /** One shield on its round, face outward, rising and falling gently. */
    private void drawShield(Seraph seraph, int index, float partialTick, PoseStack poseStack,
                            MultiBufferSource buffer) {
        double angle = seraph.shieldAngle(index, partialTick);
        float rise = 0.15F * Mth.sin((seraph.tickCount + partialTick) * 0.09F + index * 2.1F);
        poseStack.pushPose();
        poseStack.translate(Math.cos(angle) * SHIELD_RADIUS, 1.6F + rise, Math.sin(angle) * SHIELD_RADIUS);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(-Math.cos(angle), -Math.sin(angle))));
        // The model comes out upside down when drawn outside an entity model
        poseStack.mulPose(Axis.ZP.rotation(Mth.PI));
        poseStack.translate(-this.shield.pivot.x, -this.shield.pivot.y, -this.shield.pivot.z);
        this.shield.render(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(SHIELD_TEXTURE)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
    }

    /** Her eyes light up, at full brightness, while she attacks, and stay lit once she is serious. */
    private static class EyeLight extends RenderLayer<Seraph, EntityModel<Seraph>> {
        EyeLight(SeraphRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, Seraph seraph,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            float cast = Math.max(Math.max(seraph.markAmount(partialTick), seraph.claspAmount(partialTick)),
                    Math.max(seraph.castAmount(partialTick), seraph.callAmount(partialTick)));
            if (seraph.isSerious() && seraph.isAlive()) {
                cast = 1.0F;
            }
            if (cast < 0.02F || seraph.isInvisible() || !(this.getParentModel() instanceof SeraphModel angel)) {
                return;
            }
            angel.renderEyes(poseStack,
                    buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, FastColor.ARGB32.color((int) (Math.min(1.0F, cast) * 255), 255, 255,
                            255));
        }
    }

    /** Fallen, she stays on her feet to the end. */
    @Override
    protected float getFlipDegrees(Seraph seraph) {
        return seraph.looksFallen() ? 0.0F : super.getFlipDegrees(seraph);
    }

    @Override
    public ResourceLocation getTextureLocation(Seraph seraph) {
        return seraph.looksFallen() ? FALLEN_TEXTURE : TEXTURE;
    }
}
