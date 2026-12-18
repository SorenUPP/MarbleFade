package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.SeraphSigil;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/**
 * Draws Seraph's circle: it opens out on the ground, its two parts turning against each other while a dome of light
 * swells over it, and when it goes off a pillar of light stands on it and thins away.
 */
public class SeraphSigilRenderer extends EntityRenderer<SeraphSigil> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraphsigil.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphsigil.png");
    private static final int LIGHT_COLOUR = 0xFFFFD84A;
    /** The model is built 3.5 blocks in radius; this stretches it to the blast's reach. */
    private static final float SCALE = (float) SeraphSigil.RADIUS / 3.5F;

    private final QuadPart outer;
    private final QuadPart inner;
    private final QuadPart orb;

    public SeraphSigilRenderer(EntityRendererProvider.Context context) {
        super(context);
        try (Reader reader = context.getResourceManager().openAsReader(GEOMETRY)) {
            JsonObject json = GsonHelper.parse(reader);
            this.outer = QuadPart.read(json.getAsJsonObject("outer"));
            this.inner = QuadPart.read(json.getAsJsonObject("inner"));
            this.orb = QuadPart.read(json.getAsJsonObject("orb"));
        } catch (IOException e) {
            throw new UncheckedIOException("Missing sigil geometry", e);
        }
    }

    @Override
    public void render(SeraphSigil sigil, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = sigil.tickCount + partialTick;
        float charge = Mth.clamp(age / sigil.charge(), 0.0F, 1.0F);
        float fade = Mth.clamp((age - sigil.charge()) / SeraphSigil.FADE, 0.0F, 1.0F);
        // Turns faster and faster as it fills
        float spin = age * 0.02F + charge * charge * 4.0F;
        int alpha = (int) ((1.0F - fade) * 255);
        int white = alpha << 24 | 0xFFFFFF;
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        this.outer.yRot = spin;
        this.inner.yRot = -spin * 1.4F;
        this.draw(this.outer, poseStack, consumer, Mth.clamp(age / 12.0F, 0.05F, 1.0F), 0.06F, white);
        this.draw(this.inner, poseStack, consumer, Mth.clamp(age / 18.0F, 0.05F, 1.0F), 0.08F, white);
        this.orb.yRot = spin * 0.8F;
        // The dome grows to the edge of the circle just as it goes off, then bursts outward
        this.draw(this.orb, poseStack, consumer, 0.1F + 0.9F * charge * charge + fade * 0.5F, 0.05F, white);

        if (age >= sigil.charge() && fade < 1.0F) {
            // One great pillar in the middle and a ring of lesser ones round it
            float left = 1.0F - fade;
            this.pillar(sigil, poseStack, buffer, partialTick, 0.0F, 0.0F, 3.5F * left);
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.TWO_PI / 8;
                float out = (float) SeraphSigil.RADIUS * 0.72F;
                this.pillar(sigil, poseStack, buffer, partialTick, Mth.cos(angle) * out, Mth.sin(angle) * out,
                        1.3F * left);
            }
        }
        super.render(sigil, yaw, partialTick, poseStack, buffer, packedLight);
    }

    private void pillar(SeraphSigil sigil, PoseStack poseStack, MultiBufferSource buffer, float partialTick,
                        float x, float z, float width) {
        poseStack.pushPose();
        // The beam is drawn about the middle of a block
        poseStack.translate(x - 0.5F, 0.0F, z - 0.5F);
        BeaconRenderer.renderBeaconBeam(poseStack, buffer, BeaconRenderer.BEAM_LOCATION, partialTick, 1.0F,
                sigil.level().getGameTime(), 0, 24, LIGHT_COLOUR, width * 0.6F, width);
        poseStack.popPose();
    }

    /** One part, sized about the middle of the circle and laid this high off the ground. */
    private void draw(QuadPart part, PoseStack poseStack, VertexConsumer consumer, float size, float height,
                      int color) {
        poseStack.pushPose();
        poseStack.translate(0.0F, height, 0.0F);
        poseStack.scale(size * SCALE, size * SCALE, size * SCALE);
        poseStack.translate(-part.pivot.x, -part.pivot.y, -part.pivot.z);
        part.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphSigil sigil) {
        return TEXTURE;
    }
}
