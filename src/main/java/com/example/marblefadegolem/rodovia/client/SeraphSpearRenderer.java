package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.SeraphSpear;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/** Draws a halo spear: point first, growing as it takes shape, its halos turning round the shaft, and self-lit. */
public class SeraphSpearRenderer extends EntityRenderer<SeraphSpear> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraphspear.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphspear.png");

    private final QuadPart spear;
    private final QuadPart halos;

    public SeraphSpearRenderer(EntityRendererProvider.Context context) {
        super(context);
        try (Reader reader = context.getResourceManager().openAsReader(GEOMETRY)) {
            JsonObject json = GsonHelper.parse(reader);
            this.spear = QuadPart.read(json.getAsJsonObject("spear"));
            this.halos = QuadPart.read(json.getAsJsonObject("halos"));
        } catch (IOException e) {
            throw new UncheckedIOException("Missing spear geometry", e);
        }
    }

    @Override
    public void render(SeraphSpear entity, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Vec3 way = entity.facing();
        float age = entity.tickCount + partialTick;
        float size = 0.15F + 0.85F * entity.formed(partialTick);
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(way.x, way.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(Mth.clamp(way.y, -1.0, 1.0))));
        poseStack.scale(size, size, size);
        poseStack.translate(-this.spear.pivot.x, -this.spear.pivot.y, -this.spear.pivot.z);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.spear.zRot = age * 0.05F;
        this.halos.zRot = age * 0.3F;
        this.spear.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        this.halos.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
        super.render(entity, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphSpear entity) {
        return TEXTURE;
    }
}
