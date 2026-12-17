package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * The flames burning on the enraged Glacier's arms. They lie close around the forearms and move with them.
 */
public class RageFlames extends RenderLayer<GolemBoss, EntityModel<GolemBoss>> {
    private static final ResourceLocation FLAME =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "block/cinderblight");

    public RageFlames(RenderLayerParent<GolemBoss, EntityModel<GolemBoss>> parent) {
        super(parent);
    }

    /**
     * The golem's right is -x.
     */
    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, GolemBoss golem,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!golem.isEnraged() || golem.isInvisible() || !(this.getParentModel() instanceof GlacierModel model)) {
            return;
        }
        for (boolean right : new boolean[] {true, false}) {
            poseStack.pushPose();
            model.followArm(poseStack, right);
            sleeve(poseStack, buffer, right ? -1.0F : 1.0F);
            poseStack.popPose();
        }
    }

    /**
     * Fire lying flat on the four sides of a forearm and fist, licking upwards from the knuckles.
     * Measured in model pixels, where y points down.
     */
    private static void sleeve(PoseStack poseStack, MultiBufferSource buffer, float side) {
        float inner = side * 8.4F / 16;
        float outer = side * 17.2F / 16;
        float front = -7.2F / 16;
        float back = 4.2F / 16;
        float bottom = 17.2F / 16;
        float top = -1.0F / 16;
        VertexConsumer consumer = consumer(buffer);
        TextureAtlasSprite sprite = sprite();
        PoseStack.Pose pose = poseStack.last();
        float[][] corners = {{inner, front}, {outer, front}, {outer, back}, {inner, back}};
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i];
            float[] b = corners[(i + 1) % 4];
            quad(consumer, pose, sprite, a[0], a[1], b[0], b[1], bottom, top);
        }
    }

    /** An upright rectangle of flame between two points, from the bottom height to the top one. */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                             float x0, float z0, float x1, float z1, float bottom, float top) {
        float up = Math.signum(top - bottom);
        vertex(consumer, pose, x0, bottom, z0, sprite.getU0(), sprite.getV1(), up);
        vertex(consumer, pose, x1, bottom, z1, sprite.getU1(), sprite.getV1(), up);
        vertex(consumer, pose, x1, top, z1, sprite.getU1(), sprite.getV0(), up);
        vertex(consumer, pose, x0, top, z0, sprite.getU0(), sprite.getV0(), up);
    }

    private static TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FLAME);
    }

    private static VertexConsumer consumer(MultiBufferSource buffer) {
        return buffer.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    }

    /** Crossed, animated flame planes standing on the origin. */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, float width, float height) {
        VertexConsumer consumer = consumer(buffer);
        TextureAtlasSprite sprite = sprite();
        PoseStack.Pose pose = poseStack.last();
        float half = width / 2;
        for (int i = 0; i < 3; i++) {
            float x = (float) Math.cos(i * Math.PI / 3) * half;
            float z = (float) Math.sin(i * Math.PI / 3) * half;
            quad(consumer, pose, sprite, -x, -z, x, z, 0.0F, height);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, float up) {
        consumer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, Math.signum(up), 0.0F);
    }
}
