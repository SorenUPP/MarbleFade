package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.SeraphHalo;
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

/**
 * Draws the thrown halo: facing the way it flies, opening out as it leaves her hand, and self-lit. The ring spins one
 * way and its runes the other.
 */
public class SeraphHaloRenderer extends EntityRenderer<SeraphHalo> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraphhalo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/rodovia/seraphhalo.png");

    /** How big it is drawn, against the model. */
    private static final float SIZE = 1.1F;

    private final QuadPart ring;
    private final QuadPart runes;

    public SeraphHaloRenderer(EntityRendererProvider.Context context) {
        super(context);
        try (Reader reader = context.getResourceManager().openAsReader(GEOMETRY)) {
            JsonObject json = GsonHelper.parse(reader);
            this.ring = QuadPart.read(json.getAsJsonObject("halo"));
            this.runes = QuadPart.read(json.getAsJsonObject("runes"));
        } catch (IOException e) {
            throw new UncheckedIOException("Missing halo geometry", e);
        }
    }

    @Override
    public void render(SeraphHalo halo, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Vec3 flight = halo.getDeltaMovement().normalize();
        float age = halo.tickCount + partialTick;
        float size = SIZE * Mth.clamp(0.4F + age * 0.12F, 0.4F, 1.0F);
        poseStack.pushPose();
        poseStack.translate(0.0F, halo.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(flight.x, flight.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(flight.y)));
        poseStack.scale(size, size, size);
        // The ring turns about its own middle
        poseStack.translate(-this.ring.pivot.x, -this.ring.pivot.y, -this.ring.pivot.z);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.ring.zRot = age * 0.4F;
        this.runes.zRot = -age * 0.25F;
        this.ring.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        this.runes.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
        super.render(halo, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SeraphHalo halo) {
        return TEXTURE;
    }
}
