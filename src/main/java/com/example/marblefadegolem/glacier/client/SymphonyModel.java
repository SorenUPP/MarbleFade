package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The Symphony of Ember as it is worn: the black dragon quads (tools/glacier/make_symphony.py) hung on the body and arms of
 * whatever wears it, its molten parts glowing. The same quads are the item in hand and in the bag.
 */
public class SymphonyModel extends HumanoidModel<LivingEntity> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/glacier/symphony.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/glacier/symphony.png");

    private record Quad(float[] normal, float[][] vertices, boolean glow) {
    }

    /** A hanging piece that swings about its pivot: sash ends, skirt panels, fringes. */
    private record Hanger(String group, float[] pivot, float weight, float phase, List<Quad> quads) {
    }

    private record Mesh(List<Quad> body, List<Quad> rightArm, List<Quad> leftArm, List<Hanger> hangers) {
    }

    /** How each wearer's hanging pieces are swinging: forward/back and sideways, with their speeds. */
    private static final Map<Integer, float[]> SWING = new HashMap<>();
    private float swingX;
    private float swingZ;
    private float time;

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
                    pose.scale(0.55F, -0.55F, -0.55F);
                    pose.translate(0.0F, -1.0F / 16.0F, -3.0F / 16.0F);
                    draw(model.mesh.body, pose, out, light, overlay, -1);
                    for (Hanger hanger : model.mesh.hangers) {
                        if (hanger.group.equals("body")) {
                            draw(hanger.quads, pose, out, light, overlay, -1);
                        }
                    }
                    for (int side = 0; side < 2; side++) {
                        pose.pushPose();
                        pose.translate((side == 0 ? -5.0F : 5.0F) / 16.0F, 2.0F / 16.0F, 0.0F);
                        draw(side == 0 ? model.mesh.rightArm : model.mesh.leftArm, pose, out, light, overlay, -1);
                        for (Hanger hanger : model.mesh.hangers) {
                            if (hanger.group.equals(side == 0 ? "right_arm" : "left_arm")) {
                                draw(hanger.quads, pose, out, light, overlay, -1);
                            }
                        }
                        pose.popPose();
                    }
                    pose.popPose();
                }
            };
        }
        return held;
    }

    /** Armour models are not animated by the game, so the wearer is read here every time it is drawn. */
    void track(LivingEntity entity) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float age = entity.tickCount + partial;
        float limbSwing = entity.walkAnimation.position(partial);
        float limbAmount = entity.walkAnimation.speed(partial);
        // The wearer's motion relative to the way the body faces
        float yaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 velocity = entity.getDeltaMovement();
        float forward = (float) (-velocity.x * Mth.sin(yaw) + velocity.z * Mth.cos(yaw));
        float sideways = (float) (velocity.x * Mth.cos(yaw) + velocity.z * Mth.sin(yaw));
        float targetX = Mth.clamp(forward * 120.0F, -10.0F, 45.0F) + (float) Mth.clamp(-velocity.y * 30.0F, -10.0F, 14.0F);
        float targetZ = Mth.clamp(sideways * 120.0F, -30.0F, 30.0F);
        // A spring with some give, so the pieces lag behind, overshoot and settle
        float[] state = SWING.computeIfAbsent(entity.getId(), id -> new float[] {0, 0, 0, 0, age});
        float dt = Mth.clamp(age - state[4], 0.0F, 1.5F);
        if (dt > 0.0F) {
            state[2] += ((targetX - state[0]) * 0.3F - state[2] * 0.16F) * dt;
            state[3] += ((targetZ - state[1]) * 0.3F - state[3] * 0.16F) * dt;
            state[0] += state[2] * dt;
            state[1] += state[3] * dt;
            state[4] = age;
        } else if (dt < 0.0F || age < state[4]) {
            state[4] = age;
        }
        if (SWING.size() > 64) {
            SWING.clear();
        }
        this.swingX = state[0] + limbAmount * 12.0F * Mth.sin(limbSwing * 0.6662F + 1.0F);
        this.swingZ = state[1];
        this.time = age;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
        this.part(this.body, this.mesh.body, "body", pose, out, light, overlay, colour);
        this.part(this.rightArm, this.mesh.rightArm, "right_arm", pose, out, light, overlay, colour);
        this.part(this.leftArm, this.mesh.leftArm, "left_arm", pose, out, light, overlay, colour);
    }

    private void part(ModelPart part, List<Quad> quads, String group, PoseStack pose, VertexConsumer out, int light,
            int overlay, int colour) {
        if (part.visible) {
            pose.pushPose();
            part.translateAndRotate(pose);
            draw(quads, pose, out, light, overlay, colour);
            for (Hanger hanger : this.mesh.hangers) {
                if (hanger.group.equals(group)) {
                    this.swing(hanger, pose, out, light, overlay, colour);
                }
            }
            pose.popPose();
        }
    }

    /** Draws one hanging piece swung about its pivot by the wearer's motion, with a slow idle sway of its own. */
    private void swing(Hanger hanger, PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
        float idle = Mth.sin(this.time * 0.13F + hanger.phase) * 4.0F + Mth.sin(this.time * 0.07F + hanger.phase * 2.3F) * 2.5F;
        float x = Mth.clamp((this.swingX + idle) * hanger.weight, -14.0F, 55.0F);
        float z = Mth.clamp((this.swingZ + idle * 0.6F) * hanger.weight, -35.0F, 35.0F);
        pose.pushPose();
        pose.translate(hanger.pivot[0] / 16.0F, hanger.pivot[1] / 16.0F, hanger.pivot[2] / 16.0F);
        pose.mulPose(Axis.XP.rotationDegrees(x));
        pose.mulPose(Axis.ZP.rotationDegrees(z));
        pose.translate(-hanger.pivot[0] / 16.0F, -hanger.pivot[1] / 16.0F, -hanger.pivot[2] / 16.0F);
        draw(hanger.quads, pose, out, light, overlay, colour);
        pose.popPose();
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
            List<Hanger> hangers = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray("hangers")) {
                JsonObject data = element.getAsJsonObject();
                hangers.add(new Hanger(data.get("group").getAsString(), floats(data.getAsJsonArray("pivot")),
                        data.get("weight").getAsFloat(), data.get("phase").getAsFloat(),
                        quads(data.getAsJsonArray("quads"))));
            }
            return new Mesh(quads(json.getAsJsonArray("body")), quads(json.getAsJsonArray("right_arm")),
                    quads(json.getAsJsonArray("left_arm")), hangers);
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
