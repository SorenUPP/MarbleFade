package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.rodovia.entity.SeraphCage;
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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Draws the laser cage: hair-thin lines while it warns, then each beam a white-hot core in a yellow glow. */
public class SeraphCageRenderer extends EntityRenderer<SeraphCage> {
    public SeraphCageRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SeraphCage cage, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = cage.tickCount + partialTick;
        float fade = Mth.clamp((age - SeraphCage.WARNING - cage.burning()) / SeraphCage.FADE, 0.0F, 1.0F);
        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityTranslucentEmissive(BeaconRenderer.BEAM_LOCATION));
        PoseStack.Pose pose = poseStack.last();
        boolean red = cage.isRed();
        for (SeraphCage.Beam beam : cage.beams()) {
            if (age < SeraphCage.WARNING || cage.isShifting()) {
                // Flickering, and no thicker than a thread
                int alpha = (int) (60 + 60 * Mth.sin(age * 1.3F));
                draw(consumer, pose, beam, 0.012F, alpha << 24 | (red ? 0xFF2030 : 0xFFE680));
            } else {
                float pulse = 1.0F + 0.15F * Mth.sin(age * 0.9F);
                int alpha = (int) (255 * (1.0F - fade));
                draw(consumer, pose, beam, 0.028F * pulse, alpha << 24 | (red ? 0xFF6A6A : 0xFFFBE0));
                draw(consumer, pose, beam, 0.085F * pulse, (alpha / 3) << 24 | (red ? 0xB00010 : 0xFFC820));
            }
        }
        super.render(cage, yaw, partialTick, poseStack, buffer, packedLight);
    }

    /** Two flat strips crossing along the beam, so it shows from any side. */
    static void draw(VertexConsumer consumer, PoseStack.Pose pose, SeraphCage.Beam beam, float width,
                             int colour) {
        Vec3 along = beam.to().subtract(beam.from()).normalize();
        Vec3 first = along.cross(Math.abs(along.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0))
                .normalize().scale(width);
        Vec3 second = along.cross(first);
        for (Vec3 side : new Vec3[] {first, second}) {
            vertex(consumer, pose, beam.from().add(side), 0.0F, 0.0F, colour);
            vertex(consumer, pose, beam.from().subtract(side), 1.0F, 0.0F, colour);
            vertex(consumer, pose, beam.to().subtract(side), 1.0F, 1.0F, colour);
            vertex(consumer, pose, beam.to().add(side), 0.0F, 1.0F, colour);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, float u, float v, int colour) {
        consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
                .setColor(colour)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphCage cage) {
        return BeaconRenderer.BEAM_LOCATION;
    }
}
