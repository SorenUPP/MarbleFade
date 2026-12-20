package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The two rays from his eyes: flickering threads that thicken while they gather, then broad beams that strike together
 * and thin away.
 */
public class ThuyLeiSnareRenderer extends EntityRenderer<ThuyLeiSnare> {
    public ThuyLeiSnareRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ThuyLeiSnare snare, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiSnare snare, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light) {
        float age = snare.tickCount + partialTick;
        if (!(snare.owner() instanceof ThuyLei boss) || age < ThuyLeiSnare.RISE || age > ThuyLeiSnare.END) {
            return;
        }
        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityTranslucentEmissive(BeaconRenderer.BEAM_LOCATION));
        Vec3 origin = snare.getPosition(partialTick);
        Vec3 ahead = Vec3.directionFromRotation(0.0F, Mth.rotLerp(partialTick, boss.yHeadRotO, boss.yHeadRot));
        Vec3 side = new Vec3(-ahead.z, 0.0, ahead.x);
        Vec3 face = boss.getPosition(partialTick).add(0.0, boss.getEyeHeight(), 0.0).add(ahead.scale(0.35))
                .subtract(origin);
        Vec3 chest = new Vec3(0.0, 1.0, 0.0);
        for (int eye = -1; eye <= 1; eye += 2) {
            Vec3 from = face.add(side.scale(eye * 0.12));
            if (age < ThuyLeiSnare.FIRE) {
                float charge = (age - ThuyLeiSnare.RISE) / (ThuyLeiSnare.FIRE - ThuyLeiSnare.RISE);
                int alpha = (int) (110 + 80 * charge + 50 * Mth.sin(age * (1.0F + charge * 2.0F)));
                ray(consumer, poseStack.last(), from, chest, 0.012F + 0.035F * charge,
                        Mth.clamp(alpha, 0, 255) << 24 | 0xFF2028);
            } else {
                float left = 1.0F - Mth.clamp((age - ThuyLeiSnare.BURST) / (ThuyLeiSnare.END - ThuyLeiSnare.BURST),
                        0.0F, 1.0F);
                ray(consumer, poseStack.last(), from, chest, 0.11F * left, 0xFFFFD0C0);
                ray(consumer, poseStack.last(), from, chest, 0.34F * left, 0x99D00810);
            }
        }
        super.render(snare, yaw, partialTick, poseStack, buffer, light);
    }

    /** A square rod of light from one point to another. */
    private static void ray(VertexConsumer consumer, PoseStack.Pose pose, Vec3 from, Vec3 to, float radius,
                            int argb) {
        Vec3 along = to.subtract(from).normalize();
        Vec3 one = along.cross(Math.abs(along.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0))
                .normalize().scale(radius);
        Vec3 two = along.cross(one);
        Vec3[] corners = {one, two, one.scale(-1.0), two.scale(-1.0)};
        for (int i = 0; i < 4; i++) {
            Vec3 a = corners[i];
            Vec3 b = corners[(i + 1) % 4];
            vertex(consumer, pose, from.add(a), argb, 0.0F, 0.0F);
            vertex(consumer, pose, to.add(a), argb, 0.0F, 1.0F);
            vertex(consumer, pose, to.add(b), argb, 1.0F, 1.0F);
            vertex(consumer, pose, from.add(b), argb, 1.0F, 0.0F);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, int argb, float u, float v) {
        consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(argb).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiSnare snare) {
        return BeaconRenderer.BEAM_LOCATION;
    }
}
