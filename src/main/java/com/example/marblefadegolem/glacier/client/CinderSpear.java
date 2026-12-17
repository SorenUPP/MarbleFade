package com.example.marblefadegolem.glacier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The flaming spear, built from stretched block models. Drawn both in Ember's hand while it charges
 * and in flight. It points along +Z and is centred on the origin.
 */
public class CinderSpear {
    /**
     * Shaft, then a head that narrows to a point.
     * Flames licking around it, more of them the further it has charged.
     * Lay it along the shaft, streaming back.
     */
    static void draw(PoseStack poseStack, MultiBufferSource buffer, float charge, float time) {
        float size = 0.35F + 0.65F * charge;
        poseStack.pushPose();
        poseStack.scale(size, size, size);

        box(poseStack, buffer, Blocks.NETHER_WART_BLOCK.defaultBlockState(), 0.13F, -1.4F, 2.4F);
        box(poseStack, buffer, Blocks.REDSTONE_BLOCK.defaultBlockState(), 0.34F, 1.0F, 0.25F);
        box(poseStack, buffer, Blocks.REDSTONE_BLOCK.defaultBlockState(), 0.23F, 1.25F, 0.22F);
        box(poseStack, buffer, Blocks.REDSTONE_BLOCK.defaultBlockState(), 0.11F, 1.47F, 0.2F);
        box(poseStack, buffer, Blocks.NETHER_WART_BLOCK.defaultBlockState(), 0.25F, -1.5F, 0.18F);

        float[] along = {1.25F, 0.55F, -0.15F, -0.85F};
        int flames = 1 + (int) (charge * 3.0F);
        for (int i = 0; i < flames; i++) {
            float width = i == 0 ? 0.6F : 0.4F;
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, along[i] + 0.3F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(time * 20.0F + i * 90.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            RageFlames.draw(poseStack, buffer, width, i == 0 ? 1.0F : 0.7F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** A slim spear without flames, for MarbleFade's formation of many: icy or crimson. */
    static void drawSmall(PoseStack poseStack, MultiBufferSource buffer, float size, boolean icy) {
        BlockState shaft = (icy ? Blocks.BLUE_ICE : Blocks.NETHER_WART_BLOCK).defaultBlockState();
        BlockState head = (icy ? Blocks.SEA_LANTERN : Blocks.REDSTONE_BLOCK).defaultBlockState();
        poseStack.pushPose();
        poseStack.scale(size, size, size);
        box(poseStack, buffer, shaft, 0.16F, -1.4F, 2.4F);
        box(poseStack, buffer, head, 0.42F, 1.0F, 0.35F);
        box(poseStack, buffer, head, 0.2F, 1.35F, 0.3F);
        poseStack.popPose();
    }

    private static void box(PoseStack poseStack, MultiBufferSource buffer, BlockState state,
                            float thickness, float start, float length) {
        poseStack.pushPose();
        poseStack.translate(-thickness / 2, -thickness / 2, start);
        poseStack.scale(thickness, thickness, length);
        block(poseStack, buffer, state);
        poseStack.popPose();
    }

    private static void block(PoseStack poseStack, MultiBufferSource buffer, BlockState state) {
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                state, poseStack, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }
}
