package com.example.marblefadegolem.shared.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** One limb of an exported Blockbench model: its quads and the joint they turn about. */
public final class QuadPart {
    private record Vertex(float x, float y, float z, float u, float v) {
    }

    private record Quad(float nx, float ny, float nz, Vertex[] vertices) {
    }

    public final Vector3f pivot;
    private final List<Quad> quads;
    /** A further turn about the joint, after the three angles. */
    public final Quaternionf aim = new Quaternionf();
    public float xRot;
    public float yRot;
    public float zRot;
    /** Pixels off the ground. */
    public float lift;
    /** Slides the limb across its own face, in pixels: right and down are positive in the model. */
    public float shiftX;
    public float shiftY;
    /** Stretches the limb along its own x axis from the joint, after it has turned. */
    public float spanX = 1.0F;

    private QuadPart(Vector3f pivot, List<Quad> quads) {
        this.pivot = pivot;
        this.quads = quads;
    }

    /** Positions in the file are in pixels, 16 to a block. */
    public static QuadPart read(JsonObject json) {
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
        return new QuadPart(new Vector3f(pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(),
                pivot.get(2).getAsFloat()).div(16), quads);
    }

    /** The same limb for her other side: flipped left to right, joint and all. */
    public QuadPart mirrored() {
        List<Quad> flipped = new ArrayList<>();
        for (Quad quad : this.quads) {
            Vertex[] vertices = new Vertex[4];
            for (int i = 0; i < 4; i++) {
                Vertex v = quad.vertices[3 - i];
                vertices[i] = new Vertex(-v.x, v.y, v.z, v.u, v.v);
            }
            flipped.add(new Quad(-quad.nx, quad.ny, quad.nz, vertices));
        }
        return new QuadPart(new Vector3f(-this.pivot.x, this.pivot.y, this.pivot.z), flipped);
    }

    /** The middle of the quads on one side of the model, in blocks: -1 for negative x, 1 for positive. */
    public Vector3f middle(int side) {
        Vector3f low = new Vector3f(Float.MAX_VALUE);
        Vector3f high = new Vector3f(-Float.MAX_VALUE);
        for (Quad quad : this.quads) {
            for (Vertex v : quad.vertices) {
                if (v.x * side > 0) {
                    low.min(new Vector3f(v.x, v.y, v.z));
                    high.max(new Vector3f(v.x, v.y, v.z));
                }
            }
        }
        return low.add(high).mul(0.5F);
    }

    private Quaternionf turn() {
        return new Quaternionf(this.aim).mul(new Quaternionf().rotationZYX(this.zRot, this.yRot, this.xRot));
    }

    /** Where a point of the limb ends up once the limb has turned, in blocks. */
    public Vector3f moved(Vector3f point) {
        return this.turn().transform(new Vector3f(point).sub(this.pivot)).add(this.pivot)
                .sub(0.0F, this.lift / 16.0F, 0.0F);
    }

    /** Moves the pose stack the way this limb is moved. */
    public void follow(PoseStack poseStack) {
        poseStack.translate(this.pivot.x, this.pivot.y - this.lift / 16.0F, this.pivot.z);
        poseStack.mulPose(this.turn());
        poseStack.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
        poseStack.translate(this.shiftX / 16.0F, this.shiftY / 16.0F, 0.0F);
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
        poseStack.pushPose();
        this.follow(poseStack);
        if (this.spanX != 1.0F) {
            poseStack.translate(this.pivot.x, this.pivot.y, this.pivot.z);
            poseStack.scale(this.spanX, 1.0F, 1.0F);
            poseStack.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
        }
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
