package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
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
 * Strings the dragon's segments along the line it has flown, each turned to follow it, with a ripple running down the
 * body. Must match tools/thuylei/make_thuy_lei_dragon.py.
 */
public class ThuyLeiDragonRenderer extends EntityRenderer<ThuyLeiDragon> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
            "textures/entity/thuylei/thuy_lei_dragon.png");
    private static final int SEGMENTS = 24;
    /** Blocks along the spine from the head to the first segment, and from each to the next, at a size of one. */
    private static final double NECK = 5.0 / 16.0;
    private static final double STEP = 10.0 / 16.0;
    /** Which segments carry the fore and hind legs. */
    private static final int FORE = 2;
    private static final int HIND = 15;

    private final QuadPart head;
    private final QuadPart eyes;
    private final QuadPart jaw;
    private final QuadPart[] segments = new QuadPart[SEGMENTS];
    private final QuadPart rightArm;
    private final QuadPart leftArm;
    private final QuadPart rightLeg;
    private final QuadPart leftLeg;

    public ThuyLeiDragonRenderer(EntityRendererProvider.Context context) {
        super(context);
        JsonObject json;
        try (Reader reader = context.getResourceManager().openAsReader(ResourceLocation.fromNamespaceAndPath(
                MarbleFadeGolem.MODID, "mesh/thuylei/thuy_lei_dragon.json"))) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Thuy Lei dragon geometry", e);
        }
        this.head = part(json, "head");
        this.eyes = part(json, "eyes");
        this.jaw = part(json, "jaw");
        for (int i = 0; i < SEGMENTS; i++) {
            this.segments[i] = part(json, "seg" + i);
        }
        this.rightArm = part(json, "right_arm");
        this.leftArm = part(json, "left_arm");
        this.rightLeg = part(json, "right_leg");
        this.leftLeg = part(json, "left_leg");
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiDragon dragon) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(ThuyLeiDragon dragon, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiDragon dragon, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light) {
        float age = dragon.age(partialTick);
        double headArc = dragon.headArc(age);
        Vec3 origin = dragon.getPosition(partialTick);
        VertexConsumer body = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = OverlayTexture.NO_OVERLAY;

        // Held wide about whoever it has in its mouth
        this.jaw.xRot = dragon.isVehicle() ? 0.45F : 0.22F + Mth.sin(age * 0.25F) * 0.14F;
        if (dragon.shows(headArc)) {
            this.place(dragon, headArc, age, 0.0, origin, this.head, poseStack);
            this.head.render(poseStack, body, light, overlay, -1);
            this.jaw.render(poseStack, body, light, overlay, -1);
            this.eyes.render(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)),
                    LightTexture.FULL_BRIGHT, overlay, -1);
            poseStack.popPose();
            body = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        }

        float paddle = Mth.sin(age * 0.45F) * 0.35F;
        for (int i = 0; i < SEGMENTS; i++) {
            double behind = (NECK + i * STEP) * dragon.size();
            double arc = headArc - behind;
            if (!dragon.shows(arc)) {
                continue;
            }
            this.place(dragon, arc, age, behind, origin, this.segments[i], poseStack);
            this.segments[i].render(poseStack, body, light, overlay, -1);
            if (i == FORE || i == HIND) {
                QuadPart right = i == FORE ? this.rightArm : this.rightLeg;
                QuadPart left = i == FORE ? this.leftArm : this.leftLeg;
                right.xRot = i == FORE ? paddle : -paddle;
                left.xRot = -right.xRot;
                right.render(poseStack, body, light, overlay, -1);
                left.render(poseStack, body, light, overlay, -1);
            }
            poseStack.popPose();
        }
        super.render(dragon, yaw, partialTick, poseStack, buffer, light);
    }

    /** Pushes a pose that puts a part's own point of the spine on the line, heading the way the line goes. */
    private void place(ThuyLeiDragon dragon, double arc, float age, double behind, Vec3 origin, QuadPart part,
                       PoseStack poseStack) {
        Vec3 at = dragon.along(arc);
        Vec3 ahead = dragon.along(arc + 0.4).subtract(dragon.along(arc - 0.4));
        ahead = ahead.lengthSqr() > 1.0E-6 ? ahead.normalize() : new Vec3(0.0, 1.0, 0.0);
        // The ripple: nothing at the head, widest toward the tail
        double wide = 0.55 * Math.min(1.0, behind / 5.0);
        Vec3 side = new Vec3(-ahead.z, 0.0, ahead.x);
        side = side.lengthSqr() > 1.0E-6 ? side.normalize() : new Vec3(1.0, 0.0, 0.0);
        at = at.add(side.scale(Math.sin(behind * 0.9 - age * 0.35) * wide))
                .add(0.0, Math.cos(behind * 0.7 - age * 0.3) * wide * 0.6, 0.0);

        poseStack.pushPose();
        poseStack.translate(at.x - origin.x, at.y - origin.y, at.z - origin.z);
        poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(-ahead.x, -ahead.z)));
        poseStack.mulPose(Axis.XP.rotation((float) Math.asin(Mth.clamp(ahead.y, -1.0, 1.0))));
        // The exported mesh is mirrored and upside down
        float size = dragon.size();
        poseStack.scale(-size, -size, size);
        poseStack.translate(-part.pivot.x, -part.pivot.y, -part.pivot.z);
    }
}
