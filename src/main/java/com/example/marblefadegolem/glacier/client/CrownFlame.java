package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * A Cinderblight flame burning on top of Ember's head. Drawn only, from two stand-alone models (the floor and one
 * side, turned four times): there is no block for it.
 */
public class CrownFlame {
    /** Height of the top of the head, in blocks. */
    private static final float BASE = 2.9F;
    private static final float WIDTH = 0.8F;
    private static final float HEIGHT = 0.9F;
    private static final ModelResourceLocation FLOOR = model("block/cinderblight_floor");
    private static final ModelResourceLocation SIDE = model("block/cinderblight_side");

    private static ModelResourceLocation model(String path) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, path));
    }

    /** Has the game load the flame's models, which no block asks for. */
    static void register(ModelEvent.RegisterAdditional event) {
        event.register(FLOOR);
        event.register(SIDE);
    }

    static void render(PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        poseStack.pushPose();
        poseStack.translate(0.0F, BASE, 0.0F);
        poseStack.scale(WIDTH, HEIGHT, WIDTH);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        draw(poseStack, consumer, FLOOR);
        for (int i = 0; i < 4; i++) {
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.0F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0F * i));
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            draw(poseStack, consumer, SIDE);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private static void draw(PoseStack poseStack, VertexConsumer consumer, ModelResourceLocation location) {
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getModelManager().getModel(location);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), consumer, null, model,
                1.0F, 1.0F, 1.0F, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }
}
