package com.example.marblefadegolem.rodovia.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.rodovia.entity.SeraphDeath;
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
 * Draws the design exported from models/rodovia/seraphfallen.bbmodel: on her feet and hunched over, arms hanging, heaving with
 * every breath. She drops into the model head first from above and lands in a deep crouch.
 */
public class SeraphFallenModel extends EntityModel<Seraph> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/rodovia/seraphfallen.json");
    /** How far she stoops, in radians. */
    private static final float HUNCH = 0.65F;
    /** Ticks she takes to come up out of the landing. */
    private static final float RECOVER = 30.0F;
    /** Thigh and shin, in pixels. */
    private static final float THIGH = 11.2F;
    private static final float SHIN = 10.0F;

    private final QuadPart head;
    private final QuadPart body;
    private final QuadPart rightArm;
    private final QuadPart rightForearm;
    private final QuadPart leftArm;
    private final QuadPart leftForearm;
    private final QuadPart rightLeg;
    private final QuadPart rightShin;
    private final QuadPart leftLeg;
    private final QuadPart leftShin;
    private final QuadPart hair;
    private final QuadPart skirt;
    private final QuadPart ribbons;
    private final QuadPart locks;
    private final QuadPart rightWing;
    private final QuadPart leftWing;
    /** The stoop of her upper half, and how far her bent knees let her down, in pixels. */
    private float stoop;
    private float sink;

    public SeraphFallenModel(ResourceManager resources) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing fallen Seraph geometry", e);
        }
        this.head = part(json, "head");
        this.body = part(json, "body");
        this.rightArm = part(json, "right_arm");
        this.rightForearm = part(json, "right_forearm");
        this.leftArm = part(json, "left_arm");
        this.leftForearm = part(json, "left_forearm");
        this.rightLeg = part(json, "right_leg");
        this.rightShin = part(json, "right_shin");
        this.leftLeg = part(json, "left_leg");
        this.leftShin = part(json, "left_shin");
        this.hair = part(json, "hair");
        this.skirt = part(json, "skirt");
        this.ribbons = part(json, "ribbons");
        this.locks = part(json, "locks");
        this.rightWing = part(json, "right_wing");
        this.leftWing = part(json, "left_wing");
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    @Override
    public void setupAnim(Seraph seraph, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        float partialTick = ageInTicks - seraph.tickCount;
        boolean plunging = seraph.isPlunging();
        // 1 on impact, easing to nothing
        float landing = plunging ? 0.0F : Mth.clamp(1.0F - seraph.landedTicks(partialTick) / RECOVER, 0.0F, 1.0F);
        landing *= landing;
        float breath = Mth.sin(ageInTicks * 0.11F);

        this.stoop = plunging ? 0.25F : HUNCH + breath * 0.04F + landing * 0.55F;

        float thigh = plunging ? -0.7F : -0.25F - landing * 0.75F;
        float shin = plunging ? 1.3F : 0.45F + landing * 1.35F;
        // The punch: up straight with one hand high, then all of her down behind it
        float punch = seraph.punchAmount(partialTick);
        float ticks = seraph.punchTicks(partialTick);
        float raise = Mth.clamp(ticks / 9.0F, 0.0F, 1.0F);
        float strike = Mth.clamp((ticks - 11.0F) / 3.0F, 0.0F, 1.0F);
        this.stoop = Mth.lerp(punch, this.stoop, Mth.lerp(strike, Mth.lerp(raise, HUNCH, 0.15F), 1.25F));
        thigh = Mth.lerp(punch * strike, thigh, -1.35F);
        shin = Mth.lerp(punch * strike, shin, 2.5F);
        this.sink = plunging ? 0.0F
                : THIGH * (1.0F - Mth.cos(thigh)) + SHIN * (1.0F - Mth.cos(thigh + shin));

        // Short dragging steps, which break into a long low run when she moves fast (her copies circling)
        float dash = seraph.dashAmount(partialTick);
        float walk = Math.min(1.0F, limbSwingAmount * 2.5F) * (1.0F - punch) * (1.0F - dash);
        // The legs keep going under a raised fist, until the blow itself. Their pace is set by the clock, not by the
        // ground covered, or at this speed they would only flicker
        float run = Mth.clamp((limbSwingAmount - 0.5F) * 2.5F, 0.0F, 1.0F) * (1.0F - punch * strike) * (1.0F - dash)
                * (1.0F - seraph.soarAmount(partialTick));
        float beat = ageInTicks * 0.8F + seraph.getId();
        float stride = Mth.lerp(run, Mth.sin(limbSwing * 1.4F) * 0.35F * walk, Mth.sin(beat) * 0.8F);
        // The knee folds as its leg swings through to the front, and she rises between footfalls
        float fold = Mth.cos(beat) * 1.3F * run;
        this.stoop += run * 0.35F;
        this.sink -= Math.abs(Mth.cos(beat)) * 1.5F * run;
        this.leftLeg.xRot = thigh + stride;
        this.leftShin.xRot = shin + Math.max(0.0F, -stride) * (1.0F - run) + Math.max(0.0F, -fold);
        this.rightLeg.xRot = thigh - stride;
        this.rightShin.xRot = shin + Math.max(0.0F, stride) * (1.0F - run) + Math.max(0.0F, fold);
        this.leftLeg.zRot = 0.03F;
        this.rightLeg.zRot = -0.03F;

        // Head hung and cocked to one side, lifting just enough to watch from under her brow
        this.head.xRot = plunging ? 0.5F
                : 0.05F + landing * 0.45F + Mth.clamp(headPitch, -20.0F, 20.0F) * Mth.DEG_TO_RAD * 0.5F;
        this.head.yRot = Mth.clamp(netHeadYaw, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        this.head.zRot = 0.2F + Mth.sin(ageInTicks * 0.04F) * 0.05F;
        // Every few seconds it jerks
        float since = ageInTicks % 67.0F;
        if (since < 4.0F && !plunging) {
            this.head.zRot -= Mth.sin(since * Mth.PI / 4.0F) * 0.25F;
        }
        this.locks.xRot = -this.head.xRot - this.stoop;
        this.hair.xRot = Math.max(0.0F, -this.head.xRot) * 0.5F;

        // Her arms hang dead from the shoulders, whatever her back does; on the way down they trail above her
        float hang = plunging ? -2.6F : -this.stoop - 0.1F - landing * 0.35F;
        float sway = Mth.sin(ageInTicks * 0.07F) * 0.06F + limbSwingAmount * Mth.sin(limbSwing) * 0.2F;
        this.leftArm.xRot = hang + sway;
        this.rightArm.xRot = hang - sway * 0.7F;
        this.leftArm.zRot = plunging ? -0.5F : -0.07F - breath * 0.02F - landing * 0.35F;
        this.rightArm.zRot = -this.leftArm.zRot;
        this.leftForearm.xRot = -0.18F + Mth.sin(ageInTicks * 0.07F - 1.0F) * 0.05F;
        this.rightForearm.xRot = -0.12F - Mth.sin(ageInTicks * 0.07F - 1.4F) * 0.05F;

        // Running, her claws stream out behind her
        this.leftArm.xRot = Mth.lerp(run, this.leftArm.xRot, 0.9F - this.stoop - stride * 0.2F);
        this.rightArm.xRot = Mth.lerp(run, this.rightArm.xRot, 0.9F - this.stoop + stride * 0.2F);

        if (punch > 0.001F) {
            // Held as angles from straight down, whatever her back does
            float fist = Mth.lerp(strike, Mth.lerp(raise, 0.0F, -2.9F), -0.65F);
            this.leftArm.xRot = Mth.lerp(punch, this.leftArm.xRot, fist - this.stoop);
            this.leftArm.zRot = Mth.lerp(punch, this.leftArm.zRot, -0.12F);
            this.leftForearm.xRot = Mth.lerp(punch, this.leftForearm.xRot, -0.5F * (1.0F - strike));
            this.rightArm.xRot = Mth.lerp(punch * strike, this.rightArm.xRot, 1.3F - this.stoop);
            this.rightArm.zRot = Mth.lerp(punch, this.rightArm.zRot, 0.75F);
        }

        // Hung in the air, the fist high and shaking with what is gathering in it
        float soar = seraph.soarAmount(partialTick);
        if (soar > 0.001F) {
            float shake = Mth.sin(ageInTicks * 2.1F) * 0.06F;
            this.stoop = Mth.lerp(soar, this.stoop, 0.1F);
            this.leftArm.xRot = Mth.lerp(soar, this.leftArm.xRot, -2.9F + shake - this.stoop);
            this.leftForearm.xRot = Mth.lerp(soar, this.leftForearm.xRot, -0.8F);
            this.rightArm.zRot = Mth.lerp(soar, this.rightArm.zRot, 1.0F);
            this.head.xRot = Mth.lerp(soar, this.head.xRot, 0.4F);
            this.leftLeg.xRot = Mth.lerp(soar, this.leftLeg.xRot, -0.7F);
            this.leftShin.xRot = Mth.lerp(soar, this.leftShin.xRot, 1.3F);
            this.rightLeg.xRot = Mth.lerp(soar, this.rightLeg.xRot, -0.1F);
            this.rightShin.xRot = Mth.lerp(soar, this.rightShin.xRot, 0.9F);
            this.sink *= 1.0F - soar;
        }

        // The dash: the fist drawn back low, then thrown out level with a face, one leg trailing
        if (dash > 0.001F) {
            float out = Mth.clamp((seraph.dashTicks(partialTick) - 12.0F) / 2.0F, 0.0F, 1.0F);
            this.stoop = Mth.lerp(dash, this.stoop, Mth.lerp(out, 0.55F, 0.45F));
            this.leftArm.xRot = Mth.lerp(dash, this.leftArm.xRot, Mth.lerp(out, 0.9F, -1.7F) - this.stoop);
            this.leftForearm.xRot = Mth.lerp(dash, this.leftForearm.xRot, Mth.lerp(out, -1.6F, 0.0F));
            this.rightArm.xRot = Mth.lerp(dash, this.rightArm.xRot, Mth.lerp(out, -0.9F, 1.0F) - this.stoop);
            this.rightArm.zRot = Mth.lerp(dash, this.rightArm.zRot, 0.35F);
            this.leftLeg.xRot = Mth.lerp(dash, this.leftLeg.xRot, -0.8F);
            this.leftShin.xRot = Mth.lerp(dash, this.leftShin.xRot, 1.1F);
            this.rightLeg.xRot = Mth.lerp(dash, this.rightLeg.xRot, Mth.lerp(out, -0.5F, 0.7F));
            this.rightShin.xRot = Mth.lerp(dash, this.rightShin.xRot, Mth.lerp(out, 1.0F, 0.3F));
            this.sink = Mth.lerp(dash, this.sink,
                    THIGH * (1.0F - Mth.cos(0.8F)) + SHIN * (1.0F - Mth.cos(0.3F)));
        }

        // Her hands brought together before her to hold the cage
        float clasp = seraph.claspAmount(partialTick);
        if (clasp > 0.001F) {
            this.stoop = Mth.lerp(clasp, this.stoop, 0.35F);
            this.leftArm.xRot = Mth.lerp(clasp, this.leftArm.xRot, -1.1F - this.stoop);
            this.rightArm.xRot = Mth.lerp(clasp, this.rightArm.xRot, -1.1F - this.stoop);
            this.leftArm.zRot = Mth.lerp(clasp, this.leftArm.zRot, 0.0F);
            this.rightArm.zRot = Mth.lerp(clasp, this.rightArm.zRot, 0.0F);
            this.leftForearm.xRot = Mth.lerp(clasp, this.leftForearm.xRot, -0.35F);
            this.rightForearm.xRot = Mth.lerp(clasp, this.rightForearm.xRot, -0.35F);
        }
        // Turned in to meet, and let go of again when there is nothing to hold
        this.rightArm.yRot = -0.75F * clasp;

        // Aiming the beam: she straightens and levels one arm
        float cast = seraph.castAmount(partialTick);
        this.stoop = Mth.lerp(cast, this.stoop, 0.3F);
        this.leftArm.xRot = Mth.lerp(cast, this.leftArm.xRot,
                -Mth.HALF_PI + headPitch * Mth.DEG_TO_RAD - this.stoop);
        this.leftArm.yRot = 0.28F * cast + 0.75F * clasp + 0.25F * dash;
        this.leftForearm.xRot = Mth.lerp(cast, this.leftForearm.xRot, 0.1F);

        this.skirt.xRot = plunging ? 0.35F : -0.04F;
        this.ribbons.xRot = plunging ? 1.2F : Mth.lerp(soar, 0.2F + landing * 0.5F, 0.6F);
        // Her broken wings drag with her breathing, and now and then one jerks as if it still tried to fly
        float jerk = Math.max(0.0F, Mth.sin(ageInTicks * 0.045F) - 0.92F) / 0.08F;
        this.rightWing.zRot = breath * 0.035F + Mth.sin(ageInTicks * 1.7F) * 0.09F * jerk;
        this.leftWing.zRot = -breath * 0.025F;
        this.rightWing.yRot = limbSwingAmount * Mth.sin(limbSwing) * 0.12F;
        this.leftWing.yRot = this.rightWing.yRot - Mth.sin(ageInTicks * 2.0F + 1.0F) * 0.07F * jerk;
        // Trailing behind her as she comes down head first, and in the dash
        this.rightWing.xRot = this.leftWing.xRot = plunging ? 0.7F : dash * 0.35F;
        if (seraph.deathTime > 0) {
            this.dying(seraph, partialTick, ageInTicks);
            this.locks.xRot = -this.head.xRot - this.stoop;
        }
    }

    /** Lifted off her feet, thrown back with her arms wide, and shaking harder and harder until she bursts. */
    private void dying(Seraph seraph, float partialTick, float ageInTicks) {
        float death = Mth.clamp((seraph.deathTime + partialTick) / SeraphDeath.BURST, 0.0F, 1.0F);
        float thrown = Mth.clamp(death * 2.5F, 0.0F, 1.0F);
        float shake = Mth.sin(ageInTicks * 2.6F) * 0.12F * death;
        this.stoop = Mth.lerp(thrown, this.stoop, -0.35F) + shake * 0.5F;
        this.head.xRot = Mth.lerp(thrown, this.head.xRot, -0.8F) + shake;
        this.head.zRot += shake;
        this.leftArm.xRot = Mth.lerp(thrown, this.leftArm.xRot, -0.3F) + shake;
        this.rightArm.xRot = Mth.lerp(thrown, this.rightArm.xRot, -0.3F) - shake;
        this.leftArm.zRot = Mth.lerp(thrown, this.leftArm.zRot, -1.5F);
        this.rightArm.zRot = Mth.lerp(thrown, this.rightArm.zRot, 1.5F);
        this.leftLeg.xRot = Mth.lerp(thrown, this.leftLeg.xRot, 0.15F) + shake * 0.5F;
        this.rightLeg.xRot = Mth.lerp(thrown, this.rightLeg.xRot, -0.2F) - shake * 0.5F;
        this.leftShin.xRot = Mth.lerp(thrown, this.leftShin.xRot, 0.4F);
        this.rightShin.xRot = Mth.lerp(thrown, this.rightShin.xRot, 0.8F);
        this.ribbons.xRot = Mth.lerp(thrown, this.ribbons.xRot, 0.5F) + shake;
        this.rightWing.zRot += shake;
        this.leftWing.zRot -= shake;
        // Up off the ground, in pixels; the model's down is positive
        this.sink = Mth.lerp(thrown, this.sink, -14.0F * death);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        poseStack.pushPose();
        poseStack.translate(0.0F, this.sink / 16.0F, 0.0F);
        this.skirt.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.ribbons.render(poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.rightLeg, this.rightShin, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftLeg, this.leftShin, poseStack, consumer, packedLight, packedOverlay, color);

        // Everything above the hips stoops together
        float hips = this.body.pivot.y;
        poseStack.translate(0.0F, hips, this.body.pivot.z);
        poseStack.mulPose(Axis.XP.rotation(this.stoop));
        poseStack.translate(0.0F, -hips, -this.body.pivot.z);
        this.body.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.rightWing.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.leftWing.render(poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.head, this.hair, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.head, this.locks, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.rightArm, this.rightForearm, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftArm, this.leftForearm, poseStack, consumer, packedLight, packedOverlay, color);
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
