package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The Symphony of Ember as it is worn: the boss's own quads (tools/glacier/make_symphony.py) hung on the body and arms of
 * whatever wears it, its molten parts glowing. The same quads are the item in hand and in the bag.
 */
public class SymphonyModel extends HumanoidModel<LivingEntity> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/glacier/symphony.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/glacier/ember_rage.png");

    private record Quad(float[] normal, float[][] vertices, boolean glow) {
    }

    private record Mesh(List<Quad> body, List<Quad> rightArm, List<Quad> leftArm) {
    }

    private static SymphonyModel worn;
    private static BlockEntityWithoutLevelRenderer held;
    private final Mesh mesh;

    private SymphonyModel(ModelPart root, Mesh mesh) {
        super(root);
        this.mesh = mesh;
    }

    static SymphonyModel worn() {
        if (worn == null) {
            worn = new SymphonyModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR), load());
        }
        return worn;
    }

    static BlockEntityWithoutLevelRenderer held() {
        if (held == null) {
            held = new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                    Minecraft.getInstance().getEntityModels()) {
                @Override
                public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                        int light, int overlay) {
                    SymphonyModel model = worn();
                    VertexConsumer out = buffers.getBuffer(RenderType.armorCutoutNoCull(TEXTURE));
                    pose.pushPose();
                    // Upright, facing the viewer, and small enough for the wings to fit the slot
                    pose.translate(0.5F, 0.5F, 0.5F);
                    pose.scale(0.62F, -0.62F, -0.62F);
                    pose.translate(0.0F, -1.0F / 16.0F, -3.0F / 16.0F);
                    draw(model.mesh.body, pose, out, light, overlay, -1);
                    for (int side = 0; side < 2; side++) {
                        pose.pushPose();
                        pose.translate((side == 0 ? -5.0F : 5.0F) / 16.0F, 2.0F / 16.0F, 0.0F);
                        draw(side == 0 ? model.mesh.rightArm : model.mesh.leftArm, pose, out, light, overlay, -1);
                        pose.popPose();
                    }
                    pose.popPose();
                }
            };
        }
        return held;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
        this.part(this.body, this.mesh.body, pose, out, light, overlay, colour);
        this.part(this.rightArm, this.mesh.rightArm, pose, out, light, overlay, colour);
        this.part(this.leftArm, this.mesh.leftArm, pose, out, light, overlay, colour);
    }

    private void part(ModelPart part, List<Quad> quads, PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
        if (part.visible) {
            pose.pushPose();
            part.translateAndRotate(pose);
            draw(quads, pose, out, light, overlay, colour);
            pose.popPose();
        }
    }

    private static void draw(List<Quad> quads, PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
        PoseStack.Pose last = pose.last();
        for (Quad quad : quads) {
            for (float[] v : quad.vertices) {
                out.addVertex(last, v[0] / 16.0F, v[1] / 16.0F, v[2] / 16.0F)
                        .setColor(colour)
                        .setUv(v[3], v[4])
                        .setOverlay(overlay)
                        .setLight(quad.glow ? LightTexture.FULL_BRIGHT : light)
                        .setNormal(last, quad.normal[0], quad.normal[1], quad.normal[2]);
            }
        }
    }

    private static Mesh load() {
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(GEOMETRY)) {
            JsonObject json = GsonHelper.parse(reader);
            return new Mesh(quads(json.getAsJsonArray("body")), quads(json.getAsJsonArray("right_arm")),
                    quads(json.getAsJsonArray("left_arm")));
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Symphony of Ember geometry", e);
        }
    }

    private static List<Quad> quads(JsonArray array) {
        List<Quad> quads = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject data = element.getAsJsonObject();
            JsonArray corners = data.getAsJsonArray("vertices");
            float[][] vertices = new float[corners.size()][];
            for (int i = 0; i < corners.size(); i++) {
                vertices[i] = floats(corners.get(i).getAsJsonArray());
            }
            quads.add(new Quad(floats(data.getAsJsonArray("normal")), vertices, data.get("glow").getAsBoolean()));
        }
        return quads;
    }

    private static float[] floats(JsonArray array) {
        float[] values = new float[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsFloat();
        }
        return values;
    }
}
