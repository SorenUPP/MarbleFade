package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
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
 * Strings the great dragon's segments along the line it has flown, each turned to follow it, with a ripple running
 * down the body and the wings beating. Must match tools/thuylei/make_thuy_lei_wyrm.py.
 */
public class ThuyLeiWyrmRenderer extends EntityRenderer<ThuyLeiWyrm> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
            "textures/entity/thuylei/thuy_lei_wyrm.png");
    private static final int SEGMENTS = 38;
    /** Pixels along the spine from one segment to the next, and from the head to the middle of the first. */
    private static final double STEP = 10.0 / 16.0;
    private static final double NECK = 5.0 / 16.0;
    /** The scale it is drawn at, and how far ahead of the middle of its body the head is, in blocks. */
    private static final float SIZE = 1.125F;
    private static final double HEAD = 13.5;
    /** How much longer its wings reach than the first design. */
    private static final float SPAN = 1.7F;
    /** The segments that carry the wings and ribbons, the fore legs and the hind legs. */
    private static final int SHOULDER = 6;
    private static final int FORE = 7;
    private static final int HIND = 17;

    private final QuadPart head;
    private final QuadPart eyes;
    private final QuadPart jaw;
    private final QuadPart[] segments = new QuadPart[SEGMENTS];
    private final QuadPart rightWing;
    private final QuadPart leftWing;
    private final QuadPart rightRibbon;
    private final QuadPart leftRibbon;
    private final QuadPart rightArm;
    private final QuadPart leftArm;
    private final QuadPart rightLeg;
    private final QuadPart leftLeg;
    private float heave;
    private float cycle;

    public ThuyLeiWyrmRenderer(EntityRendererProvider.Context context) {
        super(context);
        JsonObject json;
        try (Reader reader = context.getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(
                MarbleFadeGolem.MODID, "mesh/thuylei/thuy_lei_wyrm.json"))) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Thuy Lei wyrm geometry", e);
        }
        this.head = part(json, "head");
        this.eyes = part(json, "eyes");
        this.jaw = part(json, "jaw");
        for (int i = 0; i < SEGMENTS; i++) {
            this.segments[i] = part(json, "seg" + i);
        }
        this.rightWing = part(json, "right_wing");
        this.leftWing = part(json, "left_wing");
        this.rightRibbon = part(json, "right_ribbon");
        this.leftRibbon = part(json, "left_ribbon");
        this.rightArm = part(json, "right_arm");
        this.leftArm = part(json, "left_arm");
        this.rightLeg = part(json, "right_leg");
        this.leftLeg = part(json, "left_leg");
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiWyrm dragon) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(ThuyLeiWyrm dragon, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiWyrm dragon, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light) {
        float age = dragon.tickCount + partialTick;
        Vec3 origin = dragon.getPosition(partialTick);
        VertexConsumer body = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = OverlayTexture.NO_OVERLAY;

        // Its own way of flying: a slow, heavy beat, a quick stroke down and a long lift, the whole serpent
        // heaving with it, rolling into its turns and trailing its ribbons behind
        float cycle = age * 0.105F;
        float stroke = Mth.sin(cycle - 0.7F * Mth.sin(cycle));
        float lift = Mth.cos(cycle - 0.7F * Mth.sin(cycle));
        Vec3 here = dragon.heading();
        Vec3 later = dragon.along(14.0, partialTick).subtract(dragon.along(2.0, partialTick));
        float bank = later.lengthSqr() > 1.0E-4
                ? (float) Mth.clamp(-(here.x * later.normalize().z - here.z * later.normalize().x) * 2.2, -0.5, 0.5)
                : 0.0F;
        this.heave = stroke * 0.45F;
        this.cycle = cycle;
        this.rightWing.spanX = SPAN;
        this.leftWing.spanX = SPAN;
        this.rightWing.zRot = -0.1F - stroke * 0.62F + bank;
        this.leftWing.zRot = -this.rightWing.zRot + 2.0F * bank;
        // The tips sweep forward as they come down and trail as they rise
        this.rightWing.xRot = -lift * 0.2F;
        this.leftWing.xRot = -lift * 0.2F;
        this.rightWing.yRot = -stroke * 0.12F;
        this.leftWing.yRot = stroke * 0.12F;
        this.rightRibbon.zRot = Mth.sin(cycle * 1.5F) * 0.08F + 0.1F;
        this.leftRibbon.zRot = -this.rightRibbon.zRot;
        this.rightRibbon.xRot = 0.15F - stroke * 0.12F;
        this.leftRibbon.xRot = this.rightRibbon.xRot;
        this.jaw.xRot = 0.1F + (Mth.sin(age * 0.09F) + 1.0F) * 0.06F + Math.max(0.0F, -stroke) * 0.1F;
        // Legs tucked on the lift, thrown out on the stroke
        float paddle = 0.35F + stroke * 0.3F;
        this.rightArm.xRot = paddle;
        this.leftArm.xRot = paddle;
        this.rightLeg.xRot = -0.25F - lift * 0.15F;
        this.leftLeg.xRot = this.rightLeg.xRot;

        this.place(dragon, -HEAD, partialTick, age, origin, this.head, poseStack);
        this.head.render(poseStack, body, light, overlay, -1);
        this.jaw.render(poseStack, body, light, overlay, -1);
        this.eyes.render(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)),
                LightTexture.FULL_BRIGHT, overlay, -1);
        poseStack.popPose();
        body = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));

        for (int i = 0; i < SEGMENTS; i++) {
            this.place(dragon, -HEAD + (NECK + i * STEP) * SIZE, partialTick, age, origin, this.segments[i], poseStack);
            this.segments[i].render(poseStack, body, light, overlay, -1);
            if (i == SHOULDER) {
                this.rightWing.render(poseStack, body, light, overlay, -1);
                this.leftWing.render(poseStack, body, light, overlay, -1);
                this.rightRibbon.render(poseStack, body, light, overlay, -1);
                this.leftRibbon.render(poseStack, body, light, overlay, -1);
            }
            if (i == FORE) {
                this.rightArm.render(poseStack, body, light, overlay, -1);
                this.leftArm.render(poseStack, body, light, overlay, -1);
            }
            if (i == HIND) {
                this.rightLeg.render(poseStack, body, light, overlay, -1);
                this.leftLeg.render(poseStack, body, light, overlay, -1);
            }
            poseStack.popPose();
        }
        super.render(dragon, yaw, partialTick, poseStack, buffer, light);
    }

    /** Pushes a pose that puts a part's own point of the spine on the line, heading the way the line goes. */
    private void place(ThuyLeiWyrm dragon, double arc, float partialTick, float age, Vec3 origin, QuadPart part,
                       PoseStack poseStack) {
        Vec3 at = dragon.along(arc, partialTick);
        Vec3 ahead = dragon.along(arc - 0.5, partialTick).subtract(dragon.along(arc + 0.5, partialTick));
        ahead = ahead.lengthSqr() > 1.0E-6 ? ahead.normalize() : dragon.heading();
        // The ripple: nothing at the head, widest toward the tail
        double behind = Math.max(0.0, arc + HEAD);
        double wide = 0.75 * Math.min(1.0, behind / 5.0);
        Vec3 side = new Vec3(-ahead.z, 0.0, ahead.x);
        side = side.lengthSqr() > 1.0E-6 ? side.normalize() : new Vec3(1.0, 0.0, 0.0);
        // Waves run down the length of it in time with the wings, and the front of it rides up on every stroke
        double front = Math.max(0.0, 1.0 - behind / 14.0);
        at = at.add(side.scale(Math.sin(behind * 0.45 - this.cycle * 1.3) * wide * 1.4))
                .add(0.0, Math.cos(behind * 0.3 - this.cycle * 2.0) * wide * 1.6 + this.heave * (0.4 + front * 0.9), 0.0);

        poseStack.pushPose();
        poseStack.translate(at.x - origin.x, at.y - origin.y, at.z - origin.z);
        poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(-ahead.x, -ahead.z)));
        poseStack.mulPose(Axis.XP.rotation((float) Math.asin(Mth.clamp(ahead.y, -1.0, 1.0))));
        // The exported mesh is mirrored and upside down
        poseStack.scale(-SIZE, -SIZE, SIZE);
        poseStack.translate(-part.pivot.x, -part.pivot.y, -part.pivot.z);
    }
}
