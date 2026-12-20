package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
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

/** Draws the design exported from models/thuylei/thuy_lei.bbmodel: he walks with his hands held behind him. */
public class ThuyLeiModel extends EntityModel<ThuyLei> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/thuylei/thuy_lei.json");

    private final QuadPart head;
    private final QuadPart eyes;
    private final QuadPart hair;
    private final QuadPart body;
    private final QuadPart sash;
    private final QuadPart skirt;
    private final QuadPart rightArm;
    private final QuadPart rightForearm;
    private final QuadPart leftArm;
    private final QuadPart leftForearm;
    private final QuadPart rightLeg;
    private final QuadPart rightShin;
    private final QuadPart leftLeg;
    private final QuadPart leftShin;
    /** The whole of him: how far he has turned and leans back, in radians, and how low he has sunk, in blocks. */
    private float spin;
    private float lean;
    private float drop;
    /** Tipped over sideways: positive takes his head to his left. */
    private float roll;

    public ThuyLeiModel(ResourceManager resources) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Thuy Lei geometry", e);
        }
        this.head = part(json, "head");
        this.eyes = part(json, "eyes");
        this.hair = part(json, "hair");
        this.body = part(json, "body");
        this.sash = part(json, "sash");
        this.skirt = part(json, "skirt");
        this.rightArm = part(json, "right_arm");
        this.rightForearm = part(json, "right_forearm");
        this.leftArm = part(json, "left_arm");
        this.leftForearm = part(json, "left_forearm");
        this.rightLeg = part(json, "right_leg");
        this.rightShin = part(json, "right_shin");
        this.leftLeg = part(json, "left_leg");
        this.leftShin = part(json, "left_shin");
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    /** A negative xRot swings a hanging limb forward, a positive one back. */
    @Override
    public void setupAnim(ThuyLei boss, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        float partialTick = ageInTicks - boss.tickCount;
        float move = Math.min(1.0F, limbSwingAmount);
        float stride = limbSwing * 0.6662F;
        float breath = Mth.sin(ageInTicks * 0.08F);

        this.spin = 0.0F;
        this.drop = 0.0F;
        this.roll = 0.0F;
        this.lean = -0.08F * move;

        this.head.yRot = Mth.clamp(netHeadYaw, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
        this.head.xRot = Mth.clamp(headPitch, -25.0F, 25.0F) * Mth.DEG_TO_RAD;
        this.hair.xRot = 0.03F + breath * 0.02F + move * 0.35F;

        this.rightLeg.xRot = Mth.cos(stride) * 0.75F * move;
        this.leftLeg.xRot = Mth.cos(stride + Mth.PI) * 0.75F * move;
        this.rightShin.xRot = Math.max(0.0F, Mth.sin(stride)) * 0.9F * move;
        this.leftShin.xRot = Math.max(0.0F, Mth.sin(stride + Mth.PI)) * 0.9F * move;
        this.rightLeg.zRot = 0.0F;
        this.leftLeg.zRot = 0.0F;

        // Clasped behind him, the arms only stir
        this.rightArm.xRot = breath * 0.015F;
        this.leftArm.xRot = breath * 0.015F;
        this.skirt.xRot = move * 0.12F + Mth.sin(stride * 2.0F) * 0.04F * move;
        this.sash.xRot = 0.0F;

        float ticks = boss.kickTicks(partialTick);
        switch (boss.kick()) {
            case ThuyLei.SLIDE_KICK -> {
                this.crouch(pulse(ticks, 0.0F, 4.0F, 4.0F, 6.0F));
                this.slide(pulse(ticks, 4.0F, 7.0F, 12.0F, 19.0F));
            }
            case ThuyLei.FLYING_KICK -> {
                this.crouch(pulse(ticks, 0.0F, 4.0F, 4.0F, 6.0F));
                float fly = pulse(ticks, 4.0F, 8.0F, 17.0F, 21.0F);
                // Laid back behind the one straight leg, the other tucked right up
                this.lean = Mth.lerp(fly, this.lean, 0.75F);
                this.spin = -0.45F * fly;
                this.legs(fly, -0.95F, 0.0F, -0.35F, 2.2F);
                this.head.xRot = Mth.lerp(fly, this.head.xRot, 0.55F);
                this.hair.xRot = Mth.lerp(fly, this.hair.xRot, 0.9F);
                this.skirt.xRot = Mth.lerp(fly, this.skirt.xRot, 0.4F);
                this.crouch(pulse(ticks, 17.0F, 19.0F, 19.0F, 24.0F));
            }
            case ThuyLei.HOP_FLIP -> {
                // A straight kick at the end of the hop
                float kick = pulse(ticks, 3.0F, 7.0F, 10.0F, 13.0F);
                this.lean = Mth.lerp(kick, this.lean, 0.35F);
                this.legs(kick, -1.6F, ticks < 6.0F ? 1.6F : 0.05F, 0.2F, 0.3F);
                float tuck = pulse(ticks, 14.0F, 18.0F, 22.0F, 27.0F);
                if (ticks > 13.0F && ticks < 27.0F) {
                    // Head over heels backwards, knees to the chest
                    this.lean = ease((ticks - 14.0F) / 12.0F) * Mth.TWO_PI;
                }
                this.legs(tuck, -1.5F, 1.9F, -1.3F, 2.1F);
                this.hair.xRot = Mth.lerp(tuck, this.hair.xRot, 0.8F);
                this.crouch(pulse(ticks, 25.0F, 27.0F, 27.0F, 32.0F));
            }
            case ThuyLei.COMBO -> this.combo(ticks);
            case ThuyLei.CARTWHEEL_RIGHT -> this.cartwheel(ticks, -1.0F);
            case ThuyLei.CARTWHEEL_LEFT -> this.cartwheel(ticks, 1.0F);
            case ThuyLei.TORNADO_KICK -> {
                this.crouch(pulse(ticks, 0.0F, 4.0F, 4.0F, 7.0F));
                float level = pulse(ticks, 5.0F, 9.0F, 16.0F, 21.0F);
                this.roll = 1.35F * level;
                this.spin = ease((ticks - 5.0F) / 14.0F) * Mth.TWO_PI * 2.0F;
                this.drop -= 0.2F * level;
                this.legs(level, -0.75F, 0.0F, 0.6F, 0.15F);
                this.rightLeg.zRot = 0.5F * level;
                this.leftLeg.zRot = -0.25F * level;
                this.hair.xRot = Mth.lerp(level, this.hair.xRot, 0.9F);
                this.skirt.xRot = Mth.lerp(level, this.skirt.xRot, 0.5F);
                this.crouch(pulse(ticks, 18.0F, 20.0F, 20.0F, 24.0F));
            }
            case ThuyLei.HEEL_SLAM -> this.heelSlam(boss, ticks, partialTick);
            case ThuyLei.SKY_DASH -> {
                // Bent low behind the leading knee
                float low = pulse(ticks, 1.0F, 4.0F, 11.0F, 14.0F);
                this.lean = Mth.lerp(low, this.lean, -0.65F);
                this.drop += 0.25F * low;
                this.legs(low, -0.9F, 1.1F, 0.9F, 0.5F);
                this.head.xRot = Mth.lerp(low, this.head.xRot, -0.5F);
                this.hair.xRot = Mth.lerp(low, this.hair.xRot, 1.1F);
                this.skirt.xRot = Mth.lerp(low, this.skirt.xRot, 0.6F);
            }
            case ThuyLei.SKY_CHASE -> this.skyChase(ticks);
            default -> {
            }
        }
    }

    private void combo(float ticks) {
        // Low: the knee up and the shin snapped out
        float low = pulse(ticks, 2.0F, 6.0F, 7.0F, 9.0F);
        this.legs(low, -0.95F, ticks < 5.0F ? 1.5F : 0.0F, 0.1F, 0.2F);
        this.lean = Mth.lerp(low, this.lean, 0.15F);
        // High: the same foot again, up past his own head
        float high = pulse(ticks, 8.0F, 11.0F, 12.0F, 14.0F);
        this.legs(high, -2.35F, 0.05F, 0.15F, 0.15F);
        this.lean = Mth.lerp(high, this.lean, 0.45F);
        // Round: a full turn with the other leg out
        float round = pulse(ticks, 13.0F, 16.0F, 20.0F, 23.0F);
        if (ticks > 13.0F && ticks < 23.0F) {
            this.spin = -ease((ticks - 13.0F) / 9.0F) * Mth.TWO_PI;
        }
        this.legs(round, 0.0F, 0.2F, -1.45F, 0.05F);
        this.leftLeg.zRot = -0.65F * round;
        this.lean = Mth.lerp(round, this.lean, 0.25F);
        // The heel: swung high and chopped down
        float heel = pulse(ticks, 22.0F, 26.0F, 31.0F, 36.0F);
        float chop = ease((ticks - 27.0F) / 2.0F);
        this.legs(heel, Mth.lerp(chop, -2.0F, -0.9F), 0.05F, 0.2F, 0.25F);
        this.lean = Mth.lerp(heel, this.lean, Mth.lerp(chop, 0.45F, -0.3F));
        this.hair.xRot = Mth.lerp(round, this.hair.xRot, 0.9F);
        this.skirt.xRot = Mth.lerp(Math.max(high, round), this.skirt.xRot, 0.35F);
    }

    private void cartwheel(float ticks, float way) {
        float air = pulse(ticks, 1.0F, 5.0F, 11.0F, 15.0F);
        this.roll = way * ease((ticks - 2.0F) / 12.0F) * Mth.TWO_PI;
        this.legs(air, 0.0F, 0.05F, 0.0F, 0.05F);
        // Legs thrown wide, like spokes
        this.rightLeg.zRot = 0.85F * air;
        this.leftLeg.zRot = -0.85F * air;
        this.hair.xRot = Mth.lerp(air, this.hair.xRot, 0.6F);
        this.crouch(pulse(ticks, 12.0F, 14.0F, 14.0F, 16.0F));
    }

    private void heelSlam(ThuyLei boss, float ticks, float partialTick) {
        // The stamp
        float raise = pulse(ticks, 1.0F, 7.0F, 8.0F, 10.0F);
        this.legs(raise, -2.0F, 0.5F, 0.0F, 0.15F);
        this.lean = Mth.lerp(raise, this.lean, 0.25F);
        this.crouch(pulse(ticks, 8.0F, 10.0F, 13.0F, 15.0F));
        // Over forwards, knees tucked
        float tuck = pulse(ticks, 14.0F, 18.0F, 23.0F, 27.0F);
        if (ticks > 15.0F && ticks < 27.0F) {
            this.lean = -ease((ticks - 15.0F) / 12.0F) * Mth.TWO_PI;
        }
        this.legs(tuck, -1.5F, 1.9F, -1.3F, 2.1F);
        // Down heel first, then deep over it until he rises
        float landed = boss.impactTicks(partialTick);
        boolean down = landed < 30.0F;
        float dive = down ? 0.0F : ease((ticks - 24.0F) / 3.0F);
        this.legs(dive, -1.25F, 0.0F, -0.2F, 1.6F);
        this.lean = Mth.lerp(dive, this.lean, 0.3F);
        if (down) {
            float bent = pulse(landed, -1.0F, 1.0F, 7.0F, 14.0F);
            this.crouch(1.8F * bent);
            this.legs(bent, -1.3F, 0.3F, 0.25F, 1.7F);
        }
        this.hair.xRot = Mth.lerp(Math.max(tuck, dive), this.hair.xRot, 1.0F);
        this.skirt.xRot = Mth.lerp(Math.max(tuck, dive), this.skirt.xRot, 0.5F);
    }

    private void skyChase(float ticks) {
        // The launch: the leg swept from the ground to over his head
        float up = pulse(ticks, -1.0F, 2.0F, 6.0F, 9.0F);
        this.legs(up, -1.75F, 0.0F, 0.15F, 0.2F);
        this.lean = Mth.lerp(up, this.lean, 0.5F);
        // Rising after them in a corkscrew, knees tucked
        float rise = pulse(ticks, 8.0F, 10.0F, 15.0F, 18.0F);
        this.legs(rise, -1.0F, 1.6F, 0.2F, 1.2F);
        this.spin = ease((ticks - 8.0F) / 9.0F) * Mth.TWO_PI;
        // First in the air: a straight side kick
        float first = pulse(ticks, 17.0F, 20.0F, 22.0F, 24.0F);
        this.legs(first, -1.3F, 0.0F, 0.2F, 1.7F);
        this.lean = Mth.lerp(first, this.lean, 0.75F);
        // Second: all the way round with the other leg
        float second = pulse(ticks, 24.0F, 26.0F, 28.0F, 30.0F);
        this.legs(second, 0.2F, 1.5F, -1.45F, 0.05F);
        this.leftLeg.zRot = -0.65F * second;
        if (ticks > 23.0F && ticks < 29.0F) {
            this.spin = -ease((ticks - 23.0F) / 5.0F) * Mth.TWO_PI;
        }
        // Over forwards above them
        float tuck = pulse(ticks, 29.0F, 31.0F, 33.0F, 36.0F);
        if (ticks > 29.0F && ticks < 36.0F) {
            this.lean = -ease((ticks - 29.0F) / 6.0F) * Mth.TWO_PI;
        }
        this.legs(tuck, -1.5F, 1.9F, -1.3F, 2.1F);
        // The heel held high, then down on them
        float strike = pulse(ticks, 33.0F, 35.0F, 45.0F, 49.0F);
        float chop = ease((ticks - 36.0F) / 2.0F);
        this.legs(strike, Mth.lerp(chop, -1.95F, -1.35F), 0.05F, -0.3F, 1.8F);
        this.lean = Mth.lerp(strike, this.lean, Mth.lerp(chop, 0.55F, -0.6F));
        this.hair.xRot = Mth.lerp(Math.max(rise, Math.max(tuck, strike)), this.hair.xRot, 1.0F);
        this.skirt.xRot = Mth.lerp(Math.max(up, strike), this.skirt.xRot, 0.5F);
        this.crouch(pulse(ticks, 49.0F, 51.0F, 51.0F, 56.0F));
    }

    /** Takes both legs some way toward a pose. */
    private void legs(float amount, float right, float rightBend, float left, float leftBend) {
        this.rightLeg.xRot = Mth.lerp(amount, this.rightLeg.xRot, right);
        this.rightShin.xRot = Mth.lerp(amount, this.rightShin.xRot, rightBend);
        this.leftLeg.xRot = Mth.lerp(amount, this.leftLeg.xRot, left);
        this.leftShin.xRot = Mth.lerp(amount, this.leftShin.xRot, leftBend);
    }

    /** Nothing, rising to one by full, held until fade and gone by end. */
    private static float pulse(float t, float start, float full, float fade, float end) {
        return ease((t - start) / (full - start)) * (1.0F - ease((t - fade) / (end - fade)));
    }

    /** Knees bent and leaning in, gathering himself or taking a landing. */
    private void crouch(float amount) {
        this.drop += 0.22F * amount;
        this.lean -= 0.25F * amount;
        this.rightLeg.xRot -= 0.55F * amount;
        this.leftLeg.xRot -= 0.35F * amount;
        this.rightShin.xRot += 1.0F * amount;
        this.leftShin.xRot += 0.9F * amount;
    }

    /** Low to the ground and laid back, one leg out ahead and the other folded under him. */
    private void slide(float amount) {
        this.drop = Mth.lerp(amount, this.drop, 0.72F);
        this.lean = Mth.lerp(amount, this.lean, 1.05F);
        this.spin = Mth.lerp(amount, this.spin, -0.3F);
        this.rightLeg.xRot = Mth.lerp(amount, this.rightLeg.xRot, -0.5F);
        this.rightShin.xRot = Mth.lerp(amount, this.rightShin.xRot, 0.0F);
        this.leftLeg.xRot = Mth.lerp(amount, this.leftLeg.xRot, 0.35F);
        this.leftShin.xRot = Mth.lerp(amount, this.leftShin.xRot, 2.0F);
        this.head.xRot = Mth.lerp(amount, this.head.xRot, 0.75F);
        this.hair.xRot = Mth.lerp(amount, this.hair.xRot, 0.5F);
        this.skirt.xRot = Mth.lerp(amount, this.skirt.xRot, 0.7F);
    }

    /** Zero to one, gently at both ends. */
    private static float ease(float share) {
        float t = Mth.clamp(share, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        poseStack.pushPose();
        this.ride(poseStack);
        this.body.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.sash.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.skirt.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.head.render(poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.pushPose();
        this.head.follow(poseStack);
        this.hair.render(poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.popPose();
        limb(this.rightArm, this.rightForearm, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftArm, this.leftForearm, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.rightLeg, this.rightShin, poseStack, consumer, packedLight, packedOverlay, color);
        limb(this.leftLeg, this.leftShin, poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.popPose();
    }

    /** Turns and leans the whole of him about the hips. */
    private void ride(PoseStack poseStack) {
        float hips = this.rightLeg.pivot.y;
        poseStack.translate(0.0F, hips + this.drop, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(this.spin));
        // Model space has y down, so a negative turn about x tips the head back
        poseStack.mulPose(Axis.XP.rotation(-this.lean));
        poseStack.mulPose(Axis.ZP.rotation(this.roll));
        poseStack.translate(0.0F, -hips, 0.0F);
    }

    /** His eyes, carried by his head. */
    void renderEyes(PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        poseStack.pushPose();
        this.ride(poseStack);
        this.head.follow(poseStack);
        this.eyes.render(poseStack, consumer, light, overlay, -1);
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
