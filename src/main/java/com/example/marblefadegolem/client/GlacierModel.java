package com.example.marblefadegolem.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.entity.GolemBoss;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import java.util.List;

/**
 * Draws the Blockbench design exported by tools/convert_bbmodel.py. Vanilla model parts can't
 * do per-face UVs, so the quads are emitted directly and each limb is rotated about its joint.
 */
public class GlacierModel extends EntityModel<GolemBoss> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "geo/glacier.json");
    private static final ResourceLocation RAGE_GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "geo/glacier_rage.json");

    private final Part body;
    private final Part head;
    private final Part rightArm;
    private final Part leftArm;
    private final Part rightLeg;
    private final Part leftLeg;
    private float lean;
    private float roll;
    /** Pixels, positive is down. */
    private float bob;

    public GlacierModel(ResourceManager resources, boolean enraged) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(enraged ? RAGE_GEOMETRY : GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Glacier geometry", e);
        }
        this.body = Part.read(json.getAsJsonObject("body"));
        this.head = Part.read(json.getAsJsonObject("head"));
        this.rightArm = Part.read(json.getAsJsonObject("right_arm"));
        this.leftArm = Part.read(json.getAsJsonObject("left_arm"));
        this.rightLeg = Part.read(json.getAsJsonObject("right_leg"));
        this.leftLeg = Part.read(json.getAsJsonObject("left_leg"));
    }

    /**
     * 0 standing, 1 walking, eased so the two poses melt into each other.
     * Standing: a broad, proud stance with the arms held wide and the right fist a little forward.
     * Walking: rounded sine swings, a bounce on each step and a roll of the shoulders.
     * The arms trail the legs slightly.
     */
    @Override
    public void setupAnim(GolemBoss golem, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;

        float walk = Mth.clamp(limbSwingAmount * 2.5F, 0.0F, 1.0F);
        walk = walk * walk * (3.0F - 2.0F * walk);
        float stand = 1.0F - walk;
        float phase = limbSwing * Mth.TWO_PI / 13.0F;
        float step = Mth.sin(phase);
        float breath = Mth.sin(ageInTicks * 0.07F);

        this.lean = stand * (0.07F + 0.015F * breath) + walk * 0.1F;
        this.roll = walk * 0.06F * step;
        this.bob = stand * 0.35F * breath + walk * (0.5F - 1.2F * Math.abs(Mth.cos(phase)));
        this.head.xRot += stand * (0.05F - 0.02F * breath) - this.lean * 0.6F;
        this.head.zRot = -this.roll * 0.7F;

        this.rightLeg.xRot = walk * -0.55F * step;
        this.leftLeg.xRot = walk * 0.55F * step;
        this.rightLeg.zRot = stand * 0.08F;
        this.leftLeg.zRot = stand * -0.08F;
        this.rightLeg.lift = walk * 2.0F * Math.max(0.0F, Mth.cos(phase));
        this.leftLeg.lift = walk * 2.0F * Math.max(0.0F, -Mth.cos(phase));

        float armSwing = 0.45F * Mth.sin(phase - 0.35F);
        this.rightArm.xRot = stand * -0.3F + walk * armSwing - this.lean * 0.5F;
        this.leftArm.xRot = stand * 0.05F - walk * armSwing - this.lean * 0.5F;
        this.rightArm.zRot = stand * (0.2F + 0.025F * breath) + walk * 0.07F;
        this.leftArm.zRot = -this.rightArm.zRot;
        this.rightArm.yRot = 0.0F;
        this.leftArm.yRot = 0.0F;

        if (golem.isDashing()) {
            this.animateDash();
        } else if (golem.getStompTick() > 0) {
            this.animateStomp(golem.getStompTick() + ageInTicks - golem.tickCount);
        } else if (golem.getBarrageTick() > 0) {
            this.animateBarrage(golem.getBarrageTick() + ageInTicks - golem.tickCount);
        } else if (golem.getLeapPhase() == GolemBoss.LEAP_SPRINT || golem.isRunning() && golem.getSlamTick() == 0) {
            this.animateSprint(limbSwing);
        } else if (golem.getLeapPhase() == GolemBoss.LEAP_AIR) {
            this.animateLeap();
        } else if (golem.getSlamTick() > 0) {
            this.roll = 0.0F;
            this.bob = 0.0F;
            this.rightArm.zRot = 0.0F;
            this.leftArm.zRot = 0.0F;
            float time = golem.getSlamTick() + ageInTicks - golem.tickCount;
            if (golem.isLeapSlam()) {
                this.animateLeapSlam(time);
            } else {
                this.animateSlam(time);
            }
        } else if (golem.getCastTick() > 0) {
            this.animateCast(golem.getCastTick() + ageInTicks - golem.tickCount);
        } else if (golem.getSwipeTick() > 0) {
            this.animateSwipe(golem.getSwipeTick() + ageInTicks - golem.tickCount, golem.isSwipeLeft());
        }
    }

    /** One arm lifts out to its side, sweeps level across the front, then drops back. */
    private void animateSwipe(float time, boolean left) {
        Part arm = left ? this.leftArm : this.rightArm;
        float out = left ? -1.3F : 1.3F;
        float across = left ? 0.8F : -0.8F;
        float lift;
        float turn;
        if (time < GolemBoss.SWIPE_RAISE_TICKS) {
            lift = Mth.sin(time / GolemBoss.SWIPE_RAISE_TICKS * Mth.HALF_PI);
            turn = out * lift;
        } else if (time < GolemBoss.SWIPE_END_TICK) {
            float p = (time - GolemBoss.SWIPE_RAISE_TICKS) / (GolemBoss.SWIPE_END_TICK - GolemBoss.SWIPE_RAISE_TICKS);
            lift = 1.0F;
            turn = Mth.lerp(p, out, across);
        } else {
            float p = Mth.clamp((time - GolemBoss.SWIPE_END_TICK)
                    / (GolemBoss.SWIPE_LENGTH - GolemBoss.SWIPE_END_TICK), 0.0F, 1.0F);
            lift = 1.0F - p;
            turn = across * lift;
        }
        arm.xRot = Mth.lerp(lift, arm.xRot, -1.45F);
        arm.yRot = turn;
        arm.zRot = Mth.lerp(lift, arm.zRot, 0.0F);
    }

    /**
     * Raise both arms overhead, bring them down while bending forward, hold, then stand up again
     * Head down and charging: long pounding strides, arms pumping hard, a bound on every step.
     *
     * Eyes stay up.
     */
    private void animateSprint(float limbSwing) {
        float phase = limbSwing * Mth.TWO_PI / 11.0F;
        float step = Mth.sin(phase);
        this.lean = 0.55F;
        this.roll = 0.1F * step;
        this.bob = 1.0F - 3.0F * Math.abs(Mth.cos(phase));
        this.head.xRot = -0.45F;
        this.rightLeg.xRot = -1.1F * step;
        this.leftLeg.xRot = 1.1F * step;
        this.rightLeg.zRot = 0.0F;
        this.leftLeg.zRot = 0.0F;
        this.rightLeg.lift = 4.0F * Math.max(0.0F, Mth.cos(phase));
        this.leftLeg.lift = 4.0F * Math.max(0.0F, -Mth.cos(phase));
        this.rightArm.xRot = 1.2F * step - this.lean * 0.5F;
        this.leftArm.xRot = -1.2F * step - this.lean * 0.5F;
        this.rightArm.zRot = 0.3F;
        this.leftArm.zRot = -0.3F;
    }

    /** In the air: fists raised high over the head, knees drawn up. */
    private void animateLeap() {
        this.lean = -0.2F;
        this.roll = 0.0F;
        this.bob = 0.0F;
        this.rightArm.xRot = -2.6F;
        this.leftArm.xRot = -2.6F;
        this.rightArm.zRot = 0.0F;
        this.leftArm.zRot = 0.0F;
        this.rightLeg.xRot = -0.7F;
        this.leftLeg.xRot = -0.35F;
        this.rightLeg.lift = 3.0F;
        this.leftLeg.lift = 2.0F;
    }

    /**
     * Coming down from the leap: both fists sweep from overhead into the ground while the body folds into
     * a crouch, stay buried for a moment, then it straightens up.
     *
     * Gathers speed all the way down.
     */
    private void animateLeapSlam(float time) {
        float start = GolemBoss.SLAM_IMPACT_TICK - GolemBoss.LEAP_SWING_TICKS;
        float swing = Mth.clamp((time - start) / GolemBoss.LEAP_SWING_TICKS, 0.0F, 1.0F);
        swing *= swing;
        float recoverFrom = GolemBoss.SLAM_IMPACT_TICK + 8;
        float up = Mth.clamp((time - recoverFrom) / (GolemBoss.SLAM_LENGTH - recoverFrom), 0.0F, 1.0F);
        float crouch = swing * (1.0F - up);

        this.lean = Mth.lerp(swing, -0.25F, 0.95F) * (1.0F - up);
        this.bob = 7.0F * crouch;
        this.head.xRot = -0.3F * crouch;
        float arms = Mth.lerp(swing, -3.0F, -0.35F) * (1.0F - up);
        this.rightArm.xRot = arms - this.lean;
        this.leftArm.xRot = arms - this.lean;
        this.rightArm.zRot = 0.12F * crouch;
        this.leftArm.zRot = -0.12F * crouch;
        this.rightLeg.xRot = -0.45F * crouch;
        this.leftLeg.xRot = 0.35F * crouch;
        this.rightLeg.lift = 0.0F;
        this.leftLeg.lift = 0.0F;
    }

    /**
     * MarbleFade winding up a spear: throwing arm drawn back over the head, the other aiming at the sky,
     * then the whole body whips forward.
     */
    private void animateCast(float tick) {
        float reach = Mth.clamp(Math.min(tick / 15.0F, (GolemBoss.CAST_LENGTH - tick) / 6.0F), 0.0F, 1.0F);
        float release = Mth.clamp((tick - GolemBoss.CAST_THROW_TICK + 2) / 4.0F, 0.0F, 1.0F);
        this.lean = Mth.lerp(reach, this.lean, Mth.lerp(release, -0.15F, 0.35F));
        this.rightArm.xRot = Mth.lerp(reach, this.rightArm.xRot, Mth.lerp(release, -3.3F, -1.2F));
        this.leftArm.xRot = Mth.lerp(reach, this.leftArm.xRot, Mth.lerp(release, -2.0F, -0.2F));
        this.rightArm.zRot = Mth.lerp(reach, this.rightArm.zRot, 0.25F);
        this.leftArm.zRot = Mth.lerp(reach, this.leftArm.zRot, -0.1F);
    }

    /**
     * The barrage: a shuddering, stamping stutter on the ground, then hanging in the air with the arms
     * opened wide to the sides, flicking one forward after the other as the spears leave.
     *
     * Sinks into a crouch.
     * Arms opened out to the sides, palms to the field, and held there.
     * Chin lifted.
     * Legs hanging together.
     */
    private void animateBarrage(float tick) {
        if (tick < GolemBoss.BARRAGE_JUMP) {
            float build = tick / GolemBoss.BARRAGE_JUMP;
            float shake = Mth.sin(tick * 2.6F);
            this.lean = 0.15F + 0.35F * build + 0.08F * Mth.sin(tick * 3.7F);
            this.roll = shake * 0.12F;
            this.bob = 2.0F + 4.0F * build + 1.5F * Math.abs(shake);
            this.head.zRot = -shake * 0.2F;
            this.rightLeg.lift = 4.0F * Math.max(0.0F, shake);
            this.leftLeg.lift = 4.0F * Math.max(0.0F, -shake);
            this.rightArm.xRot = 0.5F * build + 0.25F * shake;
            this.leftArm.xRot = 0.5F * build - 0.25F * shake;
            this.rightArm.zRot = 0.35F;
            this.leftArm.zRot = -0.35F;
            return;
        }
        float spread = Mth.clamp((tick - GolemBoss.BARRAGE_JUMP) / 16.0F, 0.0F, 1.0F);
        float charging = tick < GolemBoss.BARRAGE_THROW ? 1.0F : 0.0F;
        float heat = Mth.clamp((tick - GolemBoss.BARRAGE_CHARGE) / (GolemBoss.BARRAGE_THROW - GolemBoss.BARRAGE_CHARGE),
                0.0F, 1.0F);
        float breath = Mth.sin(tick * 0.15F) * charging;
        float shudder = Mth.sin(tick * 2.8F) * heat * charging;
        this.lean = -0.15F * spread;
        this.roll = 0.0F;
        this.bob = 1.0F * breath;
        this.head.xRot = -0.35F * spread;
        this.head.zRot = 0.04F * shudder;
        float right = 0.0F;
        float left = 0.0F;
        if (tick >= GolemBoss.BARRAGE_THROW) {
            float fling = Mth.sin((tick - GolemBoss.BARRAGE_THROW) / 4.0F * Mth.PI);
            right -= 0.9F * Math.max(0.0F, fling);
            left -= 0.9F * Math.max(0.0F, -fling);
        }
        this.rightArm.xRot = right - this.lean;
        this.leftArm.xRot = left - this.lean;
        this.rightArm.zRot = (1.5F + 0.07F * breath + 0.03F * shudder) * spread;
        this.leftArm.zRot = (-1.5F - 0.07F * breath - 0.03F * shudder) * spread;
        this.rightLeg.xRot = 0.1F * spread;
        this.leftLeg.xRot = 0.18F * spread;
        this.rightLeg.lift = 0.0F;
        this.leftLeg.lift = 0.0F;
    }

    /**
     * The dash: pitched forward, arms flung open wide and swept a little back, legs trailing.
     *
     * Eyes stay up.
     */
    private void animateDash() {
        this.lean = 0.6F;
        this.roll = 0.0F;
        this.bob = 1.0F;
        this.head.xRot = -0.45F;
        this.head.zRot = 0.0F;
        this.rightArm.xRot = 0.4F - this.lean;
        this.leftArm.xRot = 0.4F - this.lean;
        this.rightArm.zRot = 1.45F;
        this.leftArm.zRot = -1.45F;
        this.rightLeg.xRot = 0.55F;
        this.leftLeg.xRot = 0.8F;
        this.rightLeg.lift = 2.0F;
        this.leftLeg.lift = 0.0F;
    }

    /** The stomp: the right leg drawn up high and held trembling, then driven into the ground. */
    private void animateStomp(float time) {
        float impact = GolemBoss.STOMP_IMPACT;
        float raise = Mth.clamp(time / 10.0F, 0.0F, 1.0F);
        float fall = Mth.clamp((time - (impact - 3.0F)) / 3.0F, 0.0F, 1.0F);
        float up = raise * (1.0F - fall);
        float landed = fall * (1.0F - Mth.clamp((time - impact - 4.0F) / 4.0F, 0.0F, 1.0F));
        float shake = Mth.sin(time * 2.6F) * up;
        this.lean = -0.18F * up + 0.3F * landed;
        this.roll = -0.12F * up + 0.02F * shake;
        this.bob = 3.0F * landed;
        this.head.xRot = 0.15F * up - 0.2F * landed;
        this.rightLeg.xRot = -1.0F * up + 0.06F * shake;
        this.rightLeg.lift = 9.0F * up;
        this.leftLeg.xRot = 0.0F;
        this.leftLeg.lift = 0.0F;
        this.rightArm.xRot = -0.3F * up + 0.3F * landed - this.lean * 0.5F;
        this.leftArm.xRot = -0.3F * up + 0.3F * landed - this.lean * 0.5F;
        this.rightArm.zRot = 0.2F + 0.6F * up + 0.3F * landed;
        this.leftArm.zRot = -this.rightArm.zRot;
    }

    /**
     * Speeds up into the hit.
     * Arms are not children of the body, so take the lean out of their own angle.
     */
    private void animateSlam(float time) {
        float arms;
        if (time < GolemBoss.SLAM_RAISE_TICKS) {
            float p = Mth.sin(time / GolemBoss.SLAM_RAISE_TICKS * Mth.HALF_PI);
            arms = -2.8F * p;
            this.lean = -0.2F * p;
        } else if (time < GolemBoss.SLAM_IMPACT_TICK) {
            float p = (time - GolemBoss.SLAM_RAISE_TICKS) / (GolemBoss.SLAM_IMPACT_TICK - GolemBoss.SLAM_RAISE_TICKS);
            p *= p;
            arms = Mth.lerp(p, -2.8F, -0.45F);
            this.lean = Mth.lerp(p, -0.2F, 0.8F);
        } else {
            float recoverFrom = GolemBoss.SLAM_IMPACT_TICK + 7;
            float p = Mth.clamp((time - recoverFrom) / (GolemBoss.SLAM_LENGTH - recoverFrom), 0.0F, 1.0F);
            arms = Mth.lerp(p, -0.45F, 0.0F);
            this.lean = Mth.lerp(p, 0.8F, 0.0F);
        }
        this.rightArm.xRot = arms - this.lean;
        this.leftArm.xRot = arms - this.lean;
    }

    /**
     * Everything above the legs bobs, and bends and rolls at the hips.
     */
    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        this.rightLeg.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.leftLeg.render(poseStack, consumer, packedLight, packedOverlay, color);

        poseStack.pushPose();
        Vector3f hips = this.body.pivot;
        poseStack.translate(hips.x, hips.y + this.bob / 16.0F, hips.z);
        poseStack.mulPose(new Quaternionf().rotationZYX(this.roll, 0.0F, this.lean));
        poseStack.translate(-hips.x, -hips.y, -hips.z);
        for (Part part : List.of(this.body, this.head, this.rightArm, this.leftArm)) {
            part.render(poseStack, consumer, packedLight, packedOverlay, color);
        }
        poseStack.popPose();
    }

    /** Moves the pose stack the way an arm is moved, so things drawn on it stay on it. */
    void followArm(PoseStack poseStack, boolean right) {
        Part part = right ? this.rightArm : this.leftArm;
        Vector3f hips = this.body.pivot;
        poseStack.translate(hips.x, hips.y + this.bob / 16.0F, hips.z);
        poseStack.mulPose(new Quaternionf().rotationZYX(this.roll, 0.0F, this.lean));
        poseStack.translate(-hips.x, -hips.y, -hips.z);
        poseStack.translate(part.pivot.x, part.pivot.y - part.lift / 16.0F, part.pivot.z);
        poseStack.mulPose(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot));
        poseStack.translate(-part.pivot.x, -part.pivot.y, -part.pivot.z);
    }

    private record Vertex(float x, float y, float z, float u, float v) {
    }

    private record Quad(float nx, float ny, float nz, Vertex[] vertices) {
    }

    private static final class Part {
        private final Vector3f pivot;
        private final List<Quad> quads;
        float xRot;
        float yRot;
        float zRot;
        /** Pixels off the ground. */
        float lift;

        private Part(Vector3f pivot, List<Quad> quads) {
            this.pivot = pivot;
            this.quads = quads;
        }

        /** Positions in the file are in pixels, 16 to a block. */
        static Part read(JsonObject json) {
            List<Quad> quads = new ArrayList<>();
            for (var element : json.getAsJsonArray("quads")) {
                JsonObject quad = element.getAsJsonObject();
                JsonArray normal = quad.getAsJsonArray("normal");
                JsonArray list = quad.getAsJsonArray("vertices");
                Vertex[] vertices = new Vertex[4];
                for (int i = 0; i < 4; i++) {
                    JsonArray v = list.get(i).getAsJsonArray();
                    vertices[i] = new Vertex(v.get(0).getAsFloat() / 16, v.get(1).getAsFloat() / 16,
                            v.get(2).getAsFloat() / 16, v.get(3).getAsFloat(), v.get(4).getAsFloat());
                }
                quads.add(new Quad(normal.get(0).getAsFloat(), normal.get(1).getAsFloat(),
                        normal.get(2).getAsFloat(), vertices));
            }
            JsonArray pivot = json.getAsJsonArray("pivot");
            return new Part(new Vector3f(pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(),
                    pivot.get(2).getAsFloat()).div(16), quads);
        }

        void render(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
            poseStack.pushPose();
            poseStack.translate(this.pivot.x, this.pivot.y - this.lift / 16.0F, this.pivot.z);
            poseStack.mulPose(new Quaternionf().rotationZYX(this.zRot, this.yRot, this.xRot));
            poseStack.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
            PoseStack.Pose pose = poseStack.last();
            Vector3f normal = new Vector3f();
            Vector3f position = new Vector3f();
            for (Quad quad : this.quads) {
                pose.transformNormal(quad.nx, quad.ny, quad.nz, normal);
                for (Vertex v : quad.vertices) {
                    pose.pose().transformPosition(v.x, v.y, v.z, position);
                    consumer.addVertex(position.x, position.y, position.z, color, v.u, v.v, overlay, light,
                            normal.x, normal.y, normal.z);
                }
            }
            poseStack.popPose();
        }
    }
}
