package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The twin: a bone skeleton exported by tools/glacier/convert_skeleton.py, playing the walk animation
 * made in Blockbench. Everything here is in Blockbench units (pixels, y up). Also draws its MarbleFade form
 * (tools/glacier/make_ember_rage.py), which is bigger and has MarbleFade's moves posed on this skeleton.
 */
public class EmberModel extends EntityModel<GolemBoss> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/glacier/ember.json");
    private static final ResourceLocation RAGE_GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/glacier/ember_rage.json");
    private static final float RAGE_SCALE = 1.12F;
    /** Animation seconds per unit of limb swing. */
    private static final float WALK_SPEED = 4.0F / 13.0F;

    /** Parents come before their children. */
    private final List<Bone> bones = new ArrayList<>();
    private final Map<String, Bone> byName = new HashMap<>();
    private final Animation walk;
    private final float floor;
    private final float facing;
    private final float size;

    public EmberModel(ResourceManager resources, boolean rage) {
        this.size = rage ? RAGE_SCALE : 1.0F;
        JsonObject json;
        try (Reader reader = resources.openAsReader(rage ? RAGE_GEOMETRY : GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Ember geometry", e);
        }
        this.floor = json.get("floor").getAsFloat();
        this.facing = json.get("facing").getAsFloat();
        for (JsonElement element : json.getAsJsonArray("bones")) {
            JsonObject data = element.getAsJsonObject();
            int parent = data.get("parent").getAsInt();
            Bone bone = new Bone(data, parent < 0 ? null : this.bones.get(parent));
            this.bones.add(bone);
            this.byName.put(data.get("name").getAsString(), bone);
        }
        JsonObject animations = json.getAsJsonObject("animations");
        this.walk = Animation.read(animations.getAsJsonObject("walk"));
    }

    /**
     * Ease between standing and walking.
     * Into the throwing pose over the first 15 ticks, out of it over the last 6.
     * MarbleFade's moves, which take over the whole body.
     * While lobbing spears its eyes are on the sky, not on the target.
     */
    @Override
    public void setupAnim(GolemBoss golem, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        this.bones.forEach(Bone::reset);

        float walking = Mth.clamp(limbSwingAmount * 2.5F, 0.0F, 1.0F);
        walking = walking * walking * (3.0F - 2.0F * walking);
        float cast = golem.getCastTick() > 0 ? golem.getCastTick() + ageInTicks - golem.tickCount : 0.0F;
        float reach = cast > 0.0F
                ? Mth.clamp(Math.min(cast / 15.0F, (GolemBoss.CAST_LENGTH - cast) / 6.0F), 0.0F, 1.0F) : 0.0F;
        float partial = ageInTicks - golem.tickCount;
        if (golem.isDashing()) {
            this.dash();
        } else if (golem.getBarrageTick() > 0) {
            this.barrage(golem.getBarrageTick() + partial);
        } else if (golem.getLeapPhase() == GolemBoss.LEAP_SPRINT || golem.isRunning() && golem.getSlamTick() == 0) {
            this.sprint(limbSwing);
        } else if (golem.getLeapPhase() == GolemBoss.LEAP_AIR) {
            this.leap();
        } else if (golem.getSlamTick() > 0) {
            this.slam(golem.getSlamTick() + partial, golem.isLeapSlam(), ageInTicks);
        } else {
            this.stand((1.0F - walking) * (1.0F - reach), ageInTicks);
            this.apply(this.walk, (limbSwing * WALK_SPEED) % this.walk.length, walking * (1.0F - reach), true);
            if (reach > 0.0F) {
                if (golem.isMortar()) {
                    this.kneel(cast, reach);
                } else {
                    this.cast(cast, reach);
                }
            }
        }

        Bone head = this.byName.get("head");
        if (head != null) {
            head.rotation.y -= netHeadYaw;
            head.rotation.z += golem.isMortar() ? headPitch * (1.0F - reach) : headPitch;
        }
    }

    /**
     * Standing: hunched and breathing hard, elbows bent and arms out from the body, feet planted wide.
     *
     * -1 right, +1 left.
     */
    private void stand(float weight, float ageInTicks) {
        float breath = Mth.sin(ageInTicks * 0.09F);
        this.turn("bodytop", 0, 0, weight * (9.0F + 2.5F * breath));
        this.shift("bodytop", 0, weight * 0.45F * breath, 0);
        this.shift("head", weight * -2.2F, weight * (-0.8F + 0.4F * breath), 0);
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "right" : "left";
            this.turn("arm" + name, weight * -side * (12.0F + 1.5F * breath), 0, weight * -7.0F);
            this.turn("armbot" + name, 0, 0, weight * (-24.0F - 3.0F * breath));
            this.turn("leg" + name, weight * -side * 6.0F, 0, 0);
            this.turn("feet" + name, weight * side * 6.0F, 0, 0);
        }
    }

    /**
     * A javelin throw: the spear hand drawn up beside the head and the other arm aiming, then the
     * whole body whips forward.
     *
     * Trembles harder as the charge builds.
     */
    private void cast(float tick, float reach) {
        float release = Mth.clamp((tick - GolemBoss.CAST_THROW_TICK + 2) / 4.0F, 0.0F, 1.0F);
        float strain = Mth.sin(tick * 2.3F) * 2.5F * Math.min(1.0F, tick / GolemBoss.CAST_THROW_TICK) * (1.0F - release);
        this.turn("armright", reach * Mth.lerp(release, 35.0F, 10.0F), 0,
                reach * (Mth.lerp(release, -60.0F, -85.0F) + strain));
        this.turn("armbotright", 0, 0, reach * Mth.lerp(release, -100.0F, -5.0F));
        this.turn("armleft", reach * Mth.lerp(release, -10.0F, 0.0F), 0, reach * Mth.lerp(release, -60.0F, 10.0F));
        this.turn("bodytop", 0, reach * Mth.lerp(release, 18.0F, -18.0F), reach * Mth.lerp(release, -6.0F, 12.0F));
    }

    /**
     * Degrees on each bone. x: arms and legs out to the side (right +, left -). z: pitching the body and head
     * forward is +, swinging an arm or leg forward is -.
     */
    private void arms(float out, float pitch) {
        this.turn("armright", out, 0, pitch);
        this.turn("armleft", -out, 0, pitch);
    }

    private void legs(float right, float left, float knees) {
        this.turn("legright", 0, 0, right);
        this.turn("legleft", 0, 0, left);
        this.turn("legbotright", 0, 0, knees);
        this.turn("legbotleft", 0, 0, knees);
    }

    private void sprint(float limbSwing) {
        float step = Mth.sin(limbSwing * 0.6F);
        this.turn("bodytop", 0, 0, 30.0F);
        this.turn("head", 0, 0, -22.0F);
        this.shift("full", 0, Math.abs(step) * 2.0F - 1.0F, 0);
        this.turn("armright", 12.0F, 0, 48.0F * step);
        this.turn("armleft", -12.0F, 0, -48.0F * step);
        this.turn("armbotright", 0, 0, -55.0F);
        this.turn("armbotleft", 0, 0, -55.0F);
        this.legs(-42.0F * step, 42.0F * step, 15.0F);
    }

    /**
     * Both fists raised overhead.
     */
    private void leap() {
        this.turn("bodytop", 0, 0, -8.0F);
        this.arms(20.0F, -160.0F);
        this.legs(-35.0F, -15.0F, 40.0F);
    }

    /** Arms up, then brought down hard as it lands, held, and eased back. */
    private void slam(float time, boolean fromLeap, float ageInTicks) {
        float impact = GolemBoss.SLAM_IMPACT_TICK;
        float raise = fromLeap ? 1.0F : Mth.clamp(time / (impact - 6.0F), 0.0F, 1.0F);
        float swing = Mth.clamp((time - (impact - 5.0F)) / 5.0F, 0.0F, 1.0F);
        float back = Mth.clamp((time - impact - 8.0F) / 10.0F, 0.0F, 1.0F);
        float up = raise * (1.0F - swing);
        float down = swing * (1.0F - back);
        this.stand(back, ageInTicks);
        this.turn("bodytop", 0, 0, -18.0F * up + 48.0F * down);
        this.turn("head", 0, 0, -20.0F * down);
        this.shift("full", 0, -4.0F * down, 0);
        this.arms(15.0F * up, -170.0F * up - 55.0F * down);
        this.legs(-28.0F * down, 18.0F * down, 20.0F * down);
    }

    /**
     * Stutter on the ground, then in the air with the arms opened wide while the spears charge and leave.
     */
    private void barrage(float tick) {
        if (tick < GolemBoss.BARRAGE_JUMP) {
            float build = tick / GolemBoss.BARRAGE_JUMP;
            float shake = Mth.sin(tick * 2.6F);
            this.turn("bodytop", shake * 6.0F, 0, 10.0F + 18.0F * build);
            this.turn("head", -shake * 10.0F, 0, 0);
            this.shift("full", 0, -2.0F * build - Math.abs(shake), 0);
            this.shift("legright", 0, 3.0F * Math.max(0.0F, shake), 0);
            this.shift("legleft", 0, 3.0F * Math.max(0.0F, -shake), 0);
            this.arms(22.0F, 30.0F * build + 14.0F * shake);
            return;
        }
        float spread = Mth.clamp((tick - GolemBoss.BARRAGE_JUMP) / 16.0F, 0.0F, 1.0F);
        float charging = tick < GolemBoss.BARRAGE_THROW ? 1.0F : 0.0F;
        float heat = Mth.clamp((tick - GolemBoss.BARRAGE_CHARGE) / (GolemBoss.BARRAGE_THROW - GolemBoss.BARRAGE_CHARGE),
                0.0F, 1.0F);
        float breath = Mth.sin(tick * 0.15F) * charging;
        float shudder = Mth.sin(tick * 2.8F) * heat * charging;
        this.turn("bodytop", 0, 0, -9.0F * spread);
        this.turn("head", 2.0F * shudder, 0, -20.0F * spread);
        this.shift("full", 0, breath, 0);
        this.arms((86.0F + 4.0F * breath + 2.0F * shudder) * spread, 0.0F);
        if (tick >= GolemBoss.BARRAGE_THROW) {
            float fling = Mth.sin((tick - GolemBoss.BARRAGE_THROW) / 4.0F * Mth.PI);
            this.turn("armright", 0, 0, -50.0F * Math.max(0.0F, fling));
            this.turn("armleft", 0, 0, -50.0F * Math.max(0.0F, -fling));
        }
        this.legs(6.0F * spread, 10.0F * spread, 0.0F);
    }

    /**
     * Pitched forward, arms flung open and swept back, legs trailing.
     *
     * Swept a little behind the shoulders.
     */
    private void dash() {
        this.turn("bodytop", 0, 0, 35.0F);
        this.turn("head", 0, 0, -28.0F);
        this.arms(83.0F, 0.0F);
        this.turn("armright", 0, 18.0F, 0);
        this.turn("armleft", 0, -18.0F, 0);
        this.legs(32.0F, 46.0F, 10.0F);
    }

    /**
     * Down on one knee, the other foot planted ahead, a fist thrust at the sky while the spears gather.
     *
     * Front leg: thigh level, shin upright. Back leg: thigh down to the knee, shin along the ground.
     * Face turned up to the sky.
     * Resting on the raised knee.
     */
    private void kneel(float tick, float reach) {
        float release = Mth.clamp((tick - GolemBoss.CAST_THROW_TICK + 2) / 4.0F, 0.0F, 1.0F);
        float strain = Mth.sin(tick * 2.3F) * 2.5F * Math.min(1.0F, tick / GolemBoss.CAST_THROW_TICK) * (1.0F - release);
        this.shift("full", 0, -8.0F * reach, 0);
        this.turn("legleft", 0, 0, -80.0F * reach);
        this.turn("legbotleft", 0, 0, 80.0F * reach);
        this.turn("legright", 0, 0, 8.0F * reach);
        this.turn("legbotright", 0, 0, 82.0F * reach);
        this.turn("bodytop", 0, 0, reach * Mth.lerp(release, -14.0F, 6.0F));
        this.turn("head", 0, 0, reach * Mth.lerp(release, -62.0F, -70.0F));
        this.turn("armright", reach * 8.0F, 0, reach * (Mth.lerp(release, -150.0F, -178.0F) + strain));
        this.turn("armbotright", 0, 0, reach * Mth.lerp(release, -20.0F, 0.0F));
        this.turn("armleft", -6.0F * reach, 0, -35.0F * reach);
        this.turn("armbotleft", 0, 0, -30.0F * reach);
    }

    private void turn(String name, float x, float y, float z) {
        Bone bone = this.byName.get(name);
        if (bone != null) {
            bone.rotation.add(x, y, z);
        }
    }

    private void shift(String name, float x, float y, float z) {
        Bone bone = this.byName.get(name);
        if (bone != null) {
            bone.offset.add(x, y, z);
        }
    }

    private void apply(Animation animation, float time, float weight, boolean smooth) {
        animation.tracks.forEach((name, track) -> {
            Bone bone = this.byName.get(name);
            if (bone == null) {
                return;
            }
            if (track.rotation != null) {
                bone.rotation.add(sample(track.rotation, time, smooth).mul(weight));
            }
            if (track.position != null) {
                bone.offset.add(sample(track.position, time, smooth).mul(weight));
            }
            if (track.scale != null) {
                bone.scale.mul(new Vector3f(1.0F).lerp(sample(track.scale, time, smooth), weight));
            }
        });
    }

    /**
     * Between keyframes of {time, x, y, z}. Smooth follows a curve through them (for the looping walk),
     * otherwise it goes in straight lines.
     *
     * Hermite curve. The loop's first and last keyframes match, so neighbours wrap around it.
     */
    private static Vector3f sample(float[][] frames, float time, boolean smooth) {
        int count = frames.length;
        int next = 0;
        while (next < count && frames[next][0] < time) {
            next++;
        }
        int to = Math.min(next, count - 1);
        int from = Math.max(next - 1, 0);
        float[] a = frames[from];
        float[] b = frames[to];
        float span = b[0] - a[0];
        float p = span > 0 ? Mth.clamp((time - a[0]) / span, 0.0F, 1.0F) : 0.0F;
        Vector3f result = new Vector3f(a[1], a[2], a[3]);
        if (!smooth || span <= 0 || count < 3) {
            return result.lerp(new Vector3f(b[1], b[2], b[3]), p);
        }
        float length = frames[count - 1][0] - frames[0][0];
        float[] before = from > 0 ? frames[from - 1] : frames[count - 2];
        float[] after = to < count - 1 ? frames[to + 1] : frames[1];
        float beforeTime = from > 0 ? before[0] : before[0] - length;
        float afterTime = to < count - 1 ? after[0] : after[0] + length;
        float p2 = p * p;
        float p3 = p2 * p;
        for (int axis = 0; axis < 3; axis++) {
            float slopeA = (b[axis + 1] - before[axis + 1]) / (b[0] - beforeTime);
            float slopeB = (after[axis + 1] - a[axis + 1]) / (afterTime - a[0]);
            result.setComponent(axis, (2 * p3 - 3 * p2 + 1) * a[axis + 1] + (p3 - 2 * p2 + p) * span * slopeA
                    + (-2 * p3 + 3 * p2) * b[axis + 1] + (p3 - p2) * span * slopeB);
        }
        return result;
    }

    /**
     * Grown about the feet, which are 24 pixels below the model's origin.
     * Blockbench space to Minecraft model space: feet on the ground, y down, facing front.
     */
    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 1.5F * (1.0F - this.size), 0.0F);
        poseStack.scale(this.size, this.size, this.size);
        poseStack.translate(0.0F, (24.0F + this.floor) / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(this.facing));
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);

        PoseStack.Pose[] poses = new PoseStack.Pose[this.bones.size()];
        Vector3f normal = new Vector3f();
        Vector3f position = new Vector3f();
        for (int i = 0; i < this.bones.size(); i++) {
            Bone bone = this.bones.get(i);
            poseStack.pushPose();
            if (bone.parent != null) {
                poseStack.last().pose().set(poses[bone.parent.index].pose());
                poseStack.last().normal().set(poses[bone.parent.index].normal());
            }
            bone.index = i;
            bone.transform(poseStack);
            PoseStack.Pose pose = poseStack.last().copy();
            poses[i] = pose;
            poseStack.popPose();

            for (Quad quad : bone.quads) {
                pose.transformNormal(quad.normal.x, quad.normal.y, quad.normal.z, normal).normalize();
                for (float[] v : quad.vertices) {
                    pose.pose().transformPosition(v[0], v[1], v[2], position);
                    consumer.addVertex(position.x, position.y, position.z, color, v[3], v[4],
                            packedOverlay, packedLight, normal.x, normal.y, normal.z);
                }
            }
        }
        poseStack.popPose();
    }

    private static Vector3f vector(JsonArray array) {
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private static float[] floats(JsonArray array) {
        float[] values = new float[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsFloat();
        }
        return values;
    }

    private record Quad(Vector3f normal, float[][] vertices) {
    }

    private static final class Bone {
        final Bone parent;
        final Vector3f pivot;
        final Vector3f rest;
        final List<Quad> quads = new ArrayList<>();
        /** Degrees. */
        final Vector3f rotation = new Vector3f();
        final Vector3f offset = new Vector3f();
        final Vector3f scale = new Vector3f();
        int index;

        Bone(JsonObject json, Bone parent) {
            this.parent = parent;
            this.pivot = vector(json.getAsJsonArray("pivot"));
            this.rest = vector(json.getAsJsonArray("rotation"));
            for (JsonElement element : json.getAsJsonArray("quads")) {
                JsonObject quad = element.getAsJsonObject();
                JsonArray list = quad.getAsJsonArray("vertices");
                float[][] vertices = new float[4][];
                for (int i = 0; i < 4; i++) {
                    vertices[i] = floats(list.get(i).getAsJsonArray());
                }
                this.quads.add(new Quad(vector(quad.getAsJsonArray("normal")), vertices));
            }
        }

        void reset() {
            this.rotation.set(this.rest);
            this.offset.zero();
            this.scale.set(1.0F);
        }

        void transform(PoseStack poseStack) {
            poseStack.translate(this.pivot.x + this.offset.x, this.pivot.y + this.offset.y, this.pivot.z + this.offset.z);
            poseStack.mulPose(new Quaternionf().rotationZYX(this.rotation.z * Mth.DEG_TO_RAD,
                    this.rotation.y * Mth.DEG_TO_RAD, this.rotation.x * Mth.DEG_TO_RAD));
            poseStack.scale(this.scale.x, this.scale.y, this.scale.z);
            poseStack.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
        }
    }

    private record Track(float[][] rotation, float[][] position, float[][] scale) {
    }

    private record Animation(float length, Map<String, Track> tracks) {
        static Animation read(JsonObject json) {
            Map<String, Track> tracks = new HashMap<>();
            for (var entry : json.getAsJsonObject("bones").entrySet()) {
                JsonObject channels = entry.getValue().getAsJsonObject();
                tracks.put(entry.getKey(), new Track(frames(channels, "rotation"),
                        frames(channels, "position"), frames(channels, "scale")));
            }
            return new Animation(json.get("length").getAsFloat(), tracks);
        }

        private static float[][] frames(JsonObject channels, String name) {
            if (!channels.has(name)) {
                return null;
            }
            JsonArray list = channels.getAsJsonArray(name);
            float[][] frames = new float[list.size()][];
            for (int i = 0; i < frames.length; i++) {
                frames[i] = floats(list.get(i).getAsJsonArray());
            }
            return frames;
        }
    }
}
