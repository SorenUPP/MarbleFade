package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.rodovia.entity.SeraphSway;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/**
 * Draws the design exported from models/rodovia/seraph.bbmodel, always in the air: she bobs gently, tips into her glide and banks
 * through turns, while her limbs, wings, hair, skirt and ribbons swing on springs behind the movement.
 */
public class SeraphModel extends EntityModel<Seraph> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraph.json");

    private final QuadPart head;
    private final QuadPart body;
    private final QuadPart rightArm;
    private final QuadPart rightForearm;
    private final QuadPart leftArm;
    private final QuadPart leftForearm;
    private final QuadPart rightWing;
    private final QuadPart leftWing;
    private final QuadPart rightLowWing;
    private final QuadPart leftLowWing;
    private final QuadPart rightLeg;
    private final QuadPart rightShin;
    private final QuadPart leftLeg;
    private final QuadPart leftShin;
    private final QuadPart hair;
    private final QuadPart skirt;
    private final QuadPart ribbons;
    private final QuadPart eyes;
    private final QuadPart locks;
    /** Her right arm once it is out from behind her back: the left one mirrored. */
    private final QuadPart freeArm;
    private final QuadPart freeForearm;
    private boolean freed;
    /** The whole of her: how far she rises and falls in pixels, tips forward and banks sideways. */
    private float bob;
    private float lean;
    private float bank;

    public SeraphModel(ResourceManager resources) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Seraph geometry", e);
        }
        this.head = part(json, "head");
        this.body = part(json, "body");
        this.rightArm = part(json, "right_arm");
        this.rightForearm = part(json, "right_forearm");
        this.leftArm = part(json, "left_arm");
        this.leftForearm = part(json, "left_forearm");
        this.rightWing = part(json, "right_wing");
        this.leftWing = part(json, "left_wing");
        this.rightLowWing = part(json, "right_lowwing");
        this.leftLowWing = part(json, "left_lowwing");
        this.rightLeg = part(json, "right_leg");
        this.rightShin = part(json, "right_shin");
        this.leftLeg = part(json, "left_leg");
        this.leftShin = part(json, "left_shin");
        this.hair = part(json, "hair");
        this.skirt = part(json, "skirt");
        this.ribbons = part(json, "ribbons");
        this.eyes = part(json, "eyes");
        this.locks = part(json, "locks");
        this.freeArm = this.leftArm.mirrored();
        this.freeForearm = this.leftForearm.mirrored();
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    /**
     * A negative xRot swings a hanging limb forward, a positive one back. The pose she was built in (arm behind
     * her back, leg folded) is the rest position, so everything here is a small change to it.
     */
    @Override
    public void setupAnim(Seraph seraph, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        float partialTick = ageInTicks - seraph.tickCount;
        SeraphSway sway = seraph.sway;
        float drive = sway.body.at(partialTick);
        float trail = sway.limbs.at(partialTick);
        float drape = sway.cloth.at(partialTick);
        float side = sway.side.at(partialTick);
        float turn = sway.turn.at(partialTick);
        float rise = sway.rise.at(partialTick);

        float move = Mth.clamp(limbSwingAmount * 2.5F, 0.0F, 1.0F);
        float slow = ageInTicks * 0.07F;
        // The beat quickens with the distance covered, and never jumps
        float beat = ageInTicks * 0.11F + limbSwing * 0.3F;
        // Loose ends shiver in the wind of her own passing
        float flutter = Mth.sin(ageInTicks * 0.55F) * Math.min(1.0F, Math.abs(drape) + Math.abs(turn));
        // Everything that hangs swings out, away from a turn or a sideways slide
        float swing = -(turn * 0.22F + side * 0.2F);

        this.bob = Mth.sin(slow) * (1.4F - 0.9F * move);
        this.lean = 0.3F * drive;
        this.bank = -(turn * 0.16F + side * 0.18F);

        // Her hair is long: don't turn far enough to drag it through her shoulders
        this.head.yRot = Mth.clamp(netHeadYaw, -35.0F, 35.0F) * Mth.DEG_TO_RAD;
        this.head.xRot = Mth.clamp(headPitch, -20.0F, 20.0F) * Mth.DEG_TO_RAD - this.lean * 0.7F;
        this.head.zRot = -this.bank * 0.5F;
        // Only ever backwards, or it would sink into her
        this.hair.xRot = Mth.clamp(drape * 0.5F - this.head.xRot * 0.5F + flutter * 0.05F, 0.0F, 0.8F);
        this.hair.zRot = swing * 0.6F;

        this.skirt.xRot = drape * 0.3F + flutter * 0.03F;
        this.skirt.zRot = swing * 0.6F + Mth.sin(slow - 0.8F) * 0.02F;
        this.ribbons.xRot = Mth.clamp(drape * 0.85F + flutter * 0.15F, -0.1F, 1.3F);
        this.ribbons.zRot = swing * 1.3F + Mth.sin(slow * 1.3F) * 0.05F;

        // Wings: a slow breath at rest and a fuller sweep on the move, blown back by speed, their tips dragged
        // down as she climbs and lifted as she sinks
        float spread = (3.0F + 8.0F * move) * Mth.DEG_TO_RAD;
        float upper = Mth.sin(beat) * spread + drive * 0.16F;
        float lower = Mth.sin(beat - 0.8F) * spread * 0.75F + trail * 0.2F;
        this.rightWing.yRot = upper - turn * 0.1F;
        this.leftWing.yRot = -upper - turn * 0.1F;
        this.rightLowWing.yRot = lower - turn * 0.14F;
        this.leftLowWing.yRot = -lower - turn * 0.14F;
        this.rightWing.zRot = Mth.sin(beat) * spread * 0.25F - rise * 0.13F;
        this.leftWing.zRot = -this.rightWing.zRot;
        this.rightLowWing.zRot = -rise * 0.09F;
        this.leftLowWing.zRot = rise * 0.09F;

        // The free left arm floats and trails; the forearm is looser still
        this.leftArm.xRot = Mth.sin(slow - 0.5F) * 0.07F + trail * 0.5F;
        this.leftArm.zRot = -(0.04F + 0.05F * Mth.sin(slow * 0.8F)) - Math.abs(trail) * 0.12F
                + Math.min(0.0F, swing);
        this.leftForearm.xRot = -0.1F + Mth.sin(slow - 1.4F) * 0.11F + (drape - trail) * 0.6F - trail * 0.15F;
        this.leftForearm.zRot = Mth.sin(slow - 1.7F) * 0.04F + swing * 0.5F;
        // The right stays behind her back and only stirs
        this.rightArm.xRot = Mth.sin(slow - 0.9F) * 0.025F + trail * 0.05F;
        this.rightArm.zRot = 0.015F + Mth.sin(slow * 0.8F) * 0.02F + Math.max(0.0F, swing) * 0.2F;
        this.rightForearm.xRot = Mth.sin(slow - 1.8F) * 0.03F;

        // Legs drift back as she gathers speed and swing through when she stops, knees giving after the hips
        this.leftLeg.xRot = Mth.sin(slow - 1.0F) * 0.05F + trail * 0.34F;
        this.leftLeg.zRot = swing * 0.7F;
        this.leftShin.xRot = 0.04F + Mth.sin(slow - 2.0F) * 0.08F + drape * 0.4F;
        this.rightLeg.xRot = Mth.sin(slow + 0.6F) * 0.06F + trail * 0.22F;
        this.rightLeg.zRot = swing * 0.5F;
        this.rightShin.xRot = Mth.sin(slow - 0.4F) * 0.13F + drape * 0.26F;

        // Throwing: the free arm comes up straight at the target, turned in from her side
        float cast = seraph.castAmount(partialTick);
        float aim = -Mth.HALF_PI + headPitch * Mth.DEG_TO_RAD - this.lean;
        this.leftArm.xRot = Mth.lerp(cast, this.leftArm.xRot, aim);
        this.leftArm.yRot = 0.28F * cast;
        this.leftArm.zRot = Mth.lerp(cast, this.leftArm.zRot, 0.0F);
        this.leftForearm.xRot = Mth.lerp(cast, this.leftForearm.xRot, 0.2F);
        this.leftForearm.zRot = Mth.lerp(cast, this.leftForearm.zRot, 0.0F);

        // Calling the spears: face to the sky, the free arm drawn back low and then swept out and up over her
        float call = seraph.callAmount(partialTick);
        if (call > 0.001F) {
            float sweep = Mth.clamp((seraph.callTicks(partialTick) - 14.0F) / 10.0F, 0.0F, 1.0F);
            sweep = sweep * sweep * (3.0F - 2.0F * sweep);
            this.lean = Mth.lerp(call, this.lean, -0.16F);
            this.head.xRot = Mth.lerp(call, this.head.xRot, -0.75F);
            this.hair.xRot = Mth.lerp(call, this.hair.xRot, 0.45F);
            this.leftArm.xRot = Mth.lerp(call, this.leftArm.xRot, Mth.lerp(sweep, 0.7F, -2.75F));
            this.leftArm.zRot = Mth.lerp(call, this.leftArm.zRot, -0.45F - Mth.sin(sweep * Mth.PI) * 0.9F);
            this.leftForearm.xRot = Mth.lerp(call, this.leftForearm.xRot, Mth.lerp(sweep, 0.1F, -0.3F));
            // Her wings open and lift with the sweep
            float open = call * sweep * 0.22F;
            this.rightWing.zRot -= open;
            this.leftWing.zRot += open;
            this.rightLowWing.zRot += open * 0.5F;
            this.leftLowWing.zRot -= open * 0.5F;
        }

        // Charging the circle: the free arm held high toward it, then brought down hard as it goes off
        float mark = seraph.markAmount(partialTick);
        if (mark > 0.001F) {
            int charge = seraph.sigilCharge();
            float strike = Mth.clamp((seraph.markTicks(partialTick) - charge + 2.0F) / 3.0F, 0.0F, 1.0F);
            // The arm trembles with the power as it builds
            float shake = Mth.sin(ageInTicks * 1.9F) * 0.04F * (1.0F - strike)
                    * Mth.clamp(seraph.markTicks(partialTick) / charge, 0.0F, 1.0F);
            this.leftArm.xRot = Mth.lerp(mark, this.leftArm.xRot, Mth.lerp(strike, -2.25F, -0.65F) + shake);
            this.leftArm.yRot = 0.2F * mark;
            this.leftArm.zRot = Mth.lerp(mark, this.leftArm.zRot, -0.3F);
            this.leftForearm.xRot = Mth.lerp(mark, this.leftForearm.xRot, Mth.lerp(strike, -0.25F, 0.15F));
            float open = mark * 0.18F;
            this.rightWing.zRot -= open;
            this.leftWing.zRot += open;
        }

        // Clasping her hands before her for the cage: the right arm follows the left, so both come to the middle
        float clasp = seraph.claspAmount(partialTick);
        this.leftArm.xRot = Mth.lerp(clasp, this.leftArm.xRot, -1.0F - this.lean);
        this.leftArm.yRot = Mth.lerp(clasp, this.leftArm.yRot, 0.75F);
        this.leftArm.zRot = Mth.lerp(clasp, this.leftArm.zRot, 0.0F);
        this.leftForearm.xRot = Mth.lerp(clasp, this.leftForearm.xRot, -0.35F);
        this.leftForearm.zRot = Mth.lerp(clasp, this.leftForearm.zRot, 0.0F);
        this.head.xRot = Mth.lerp(clasp, this.head.xRot, 0.2F);

        // Past half health the right arm swings out from behind her and does all the left one does
        float freedom = seraph.freedAmount(partialTick);
        this.freed = freedom > 0.02F;
        this.freeArm.xRot = Mth.lerp(freedom, 1.1F, this.leftArm.xRot);
        this.freeArm.yRot = -this.leftArm.yRot * freedom;
        this.freeArm.zRot = -this.leftArm.zRot * freedom;
        this.freeForearm.xRot = this.leftForearm.xRot * freedom;
        this.freeForearm.zRot = -this.leftForearm.zRot * freedom;

        // The long locks by her face keep hanging however far she tips her head
        this.locks.xRot = -this.head.xRot;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        poseStack.pushPose();
        this.ride(poseStack);

        for (QuadPart part : new QuadPart[] {this.body, this.skirt, this.ribbons, this.rightWing,
                this.leftWing, this.rightLowWing, this.leftLowWing}) {
            part.render(poseStack, consumer, packedLight, packedOverlay, color);
        }
        limb(this.head, this.hair, poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.pushPose();
        this.head.follow(poseStack);
        this.locks.render(poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.popPose();
        limb(this.freed ? this.freeArm : this.rightArm, this.freed ? this.freeForearm : this.rightForearm,
                poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftArm, this.leftForearm, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.rightLeg, this.rightShin, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftLeg, this.leftShin, poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.popPose();
    }

    /** Tips the whole of her about the hips, then rides the bob. */
    private void ride(PoseStack poseStack) {
        float hips = this.body.pivot.y;
        poseStack.translate(0.0F, hips - this.bob / 16.0F, this.body.pivot.z);
        poseStack.mulPose(Axis.ZP.rotation(this.bank));
        poseStack.mulPose(Axis.XP.rotation(this.lean));
        poseStack.translate(0.0F, -hips, -this.body.pivot.z);
    }

    /** The glints of her eyes, carried by her head. */
    void renderEyes(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
        poseStack.pushPose();
        this.ride(poseStack);
        this.head.follow(poseStack);
        this.eyes.render(poseStack, consumer, light, overlay, color);
        poseStack.popPose();
    }

    /** The lower half turns about its own joint, carried by the upper half. */
    private static void limb(QuadPart upper, QuadPart lower, PoseStack poseStack, VertexConsumer consumer,
                             int light, int overlay, int color) {
        upper.render(poseStack, consumer, light, overlay, color);
        poseStack.pushPose();
        upper.follow(poseStack);
        lower.render(poseStack, consumer, light, overlay, color);
        poseStack.popPose();
    }
}
