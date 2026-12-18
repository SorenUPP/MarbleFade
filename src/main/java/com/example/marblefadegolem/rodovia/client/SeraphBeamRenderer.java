package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.entity.SeraphBeam;
import com.example.marblefadegolem.rodovia.entity.SeraphCage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Draws the ray: a flickering thread while it takes aim, then a broad beam that thins away. */
public class SeraphBeamRenderer extends EntityRenderer<SeraphBeam> {
    public SeraphBeamRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SeraphBeam ray, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = ray.tickCount + partialTick;
        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityTranslucentEmissive(BeaconRenderer.BEAM_LOCATION));
        SeraphCage.Beam line = new SeraphCage.Beam(Vec3.ZERO, ray.end());
        // A pillar out of the ground is twice as broad
        float broad = ray.isPillar() ? 2.0F : 1.0F;
        if (age < SeraphBeam.FIRE) {
            // Steady once it has locked: the sign to move
            int alpha = age < SeraphBeam.LOCK ? (int) (90 + 60 * Mth.sin(age * 1.8F)) : 220;
            SeraphCageRenderer.draw(consumer, poseStack.last(), line, 0.015F, alpha << 24 | (ray.isRed() ? 0xFF2030 : 0xFFE680));
        } else {
            float left = 1.0F - Mth.clamp((age - SeraphBeam.FIRE) / SeraphBeam.FADE, 0.0F, 1.0F);
            SeraphCageRenderer.draw(consumer, poseStack.last(), line, 0.13F * broad * left, ray.isRed() ? 0xFFFF6A6A : 0xFFFFFBE0);
            SeraphCageRenderer.draw(consumer, poseStack.last(), line, 0.38F * broad * left, ray.isRed() ? 0x88B00010 : 0x66FFC820);
        }
        super.render(ray, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphBeam ray) {
        return BeaconRenderer.BEAM_LOCATION;
    }
}
