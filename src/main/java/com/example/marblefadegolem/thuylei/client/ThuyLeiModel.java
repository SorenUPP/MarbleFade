package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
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
    /** Across from the middle, where he turns and tips about: under the foot he stands on, in blocks. */
    private float pivotX;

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
        this.pivotX = 0.0F;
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

        // Clasped behind him, the arms only stir. Every angle is set again each frame: the model is shared by every
        // Thuy Lei, so a pose left over from one move would otherwise stay on all of them
        reach(1.0F, this.rightArm, this.rightForearm, REST);
        reach(1.0F, this.leftArm, this.leftForearm, REST);
        this.rightArm.xRot = breath * 0.015F;
        this.leftArm.xRot = breath * 0.015F;
        this.skirt.xRot = move * 0.12F + Mth.sin(stride * 2.0F) * 0.04F * move;
        this.sash.xRot = 0.0F;

        float ticks = boss.kickTicks(partialTick);
        switch (boss.kick()) {
            case ThuyLei.SLIDE_KICK -> {
                this.crouch(pulse(ticks, 0.0F, 4.0F, 4.0F, 6.0F));
                this.slide(pulse(ticks, 4.0F, 7.0F, 12.0F, 19.0F));
                if (ticks > 4.0F && ticks < 19.0F) {
                    // The leading leg scythes across their ankles
                    this.spin = turn(ticks, 4.0F, 0.0F, 6.0F, 0.9F, 11.0F, -1.3F, 19.0F, 0.0F);
                }
            }
            case ThuyLei.FLYING_KICK -> {
                this.crouch(pulse(ticks, 0.0F, 4.0F, 4.0F, 6.0F));
                float fly = pulse(ticks, 3.0F, 8.0F, 15.0F, 22.0F);
                // Wound up, then the whole of him whips round behind the outstretched leg
                this.swipe(1.0F, fly, ease((ticks - 5.0F) / 4.0F), 1.25F, 0.45F);
                this.leftShin.xRot = Mth.lerp(fly, this.leftShin.xRot, 2.0F);
                if (ticks > 4.0F && ticks < 20.0F) {
                    this.spin = turn(ticks, 4.0F, 0.0F, 6.5F, 0.8F, 11.0F, -2.3F, 20.0F, -Mth.TWO_PI);
                }
                this.head.xRot = Mth.lerp(fly, this.head.xRot, 0.55F);
                this.hair.xRot = Mth.lerp(fly, this.hair.xRot, 0.9F);
                this.skirt.xRot = Mth.lerp(fly, this.skirt.xRot, 0.4F);
                this.crouch(pulse(ticks, 17.0F, 19.0F, 19.0F, 24.0F));
            }
            case ThuyLei.HOP_FLIP -> {
                // A swipe across them at the end of the hop
                float kick = pulse(ticks, 2.0F, 7.0F, 9.0F, 14.0F);
                this.swipe(1.0F, kick, ease((ticks - 3.5F) / 3.5F), 1.2F, 0.4F);
                if (ticks > 3.0F && ticks < 13.0F) {
                    this.spin = turn(ticks, 3.0F, 0.0F, 5.0F, 0.8F, 8.5F, -2.3F, 13.0F, -Mth.TWO_PI);
                }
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
            case ThuyLei.SKY_DASH, ThuyLei.SKY_LASER -> {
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
            case ThuyLei.LASER_CHARGE -> this.laserCharge(boss, ticks, ageInTicks);
            case ThuyLei.DRAGON_SEIZE -> {
                float landed = boss.impactTicks(partialTick);
                if (landed > 100.0F) {
                    // Bent low behind the leading knee on the way in
                    float low = pulse(ticks, 1.0F, 4.0F, 11.0F, 14.0F);
                    this.lean = Mth.lerp(low, this.lean, -0.65F);
                    this.drop += 0.25F * low;
                    this.legs(low, -0.9F, 1.1F, 0.9F, 0.5F);
                    this.hair.xRot = Mth.lerp(low, this.hair.xRot, 1.1F);
                } else {
                    // The leg swept up over his head, then he stands back and watches them taken
                    float up = pulse(landed, -1.0F, 2.0F, 7.0F, 12.0F);
                    this.legs(up, -2.3F, 0.0F, 0.15F, 0.2F);
                    this.lean = Mth.lerp(up, this.lean, 0.5F);
                    float watch = pulse(landed, 9.0F, 16.0F, 36.0F, 46.0F);
                    this.head.xRot = Mth.lerp(watch, this.head.xRot, -0.6F);
                    this.rightLeg.zRot = 0.2F * watch;
                    this.leftLeg.zRot = -0.2F * watch;
                    this.hair.xRot = Mth.lerp(watch, this.hair.xRot, 0.4F);
                }
            }
            case ThuyLei.DRAGON_BARRAGE -> this.barrage(ticks, ageInTicks);
            case ThuyLei.PALM_FAN -> this.palmFan(ticks);
            case ThuyLei.AIR_LASER -> this.airLaser(boss, ticks, ageInTicks);
            case ThuyLei.PHASE_SHIFT -> this.phaseShift(ticks, ageInTicks);
            case ThuyLei.DRAGON_DIVE -> {
                // Coiling up into the change, then deep over the landing
                float leap = pulse(ticks, 1.0F, 5.0F, 9.0F, 11.0F);
                this.legs(leap, -1.4F, 1.8F, -0.9F, 1.6F);
                this.spin = ease((ticks - 2.0F) / 8.0F) * Mth.TWO_PI * 2.0F;
                float landed = boss.impactTicks(partialTick);
                if (landed < 30.0F) {
                    float bent = pulse(landed, -1.0F, 1.0F, 8.0F, 18.0F);
                    this.crouch(1.8F * bent);
                    this.legs(bent, -1.3F, 0.3F, 0.25F, 1.7F);
                }
            }
            default -> {
            }
        }
        // Spotting: through a turn his eyes stay on them until the last, then the head whips round ahead of him
        if (this.spin != 0.0F) {
            float turned = Mth.wrapDegrees(this.spin * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            this.head.yRot = Mth.clamp(this.head.yRot - Mth.clamp(turned, -1.0F, 1.0F), -1.2F, 1.2F);
        }
    }

    /**
     * The leg swept up, a hop back with the knees tucked, then planted wide with his face lifted to them. He shakes
     * harder as it gathers and is rocked back as it goes off.
     */
    private void laserCharge(ThuyLei boss, float ticks, float ageInTicks) {
        float up = pulse(ticks, -1.0F, 2.0F, 4.0F, 8.0F);
        this.legs(up, -1.75F, 0.0F, 0.15F, 0.2F);
        float hop = pulse(ticks, 3.0F, 7.0F, 11.0F, 15.0F);
        this.legs(hop, -0.9F, 1.5F, -0.4F, 1.2F);
        float stand = pulse(ticks, 12.0F, 20.0F, ThuyLeiSnare.END, ThuyLeiSnare.END + 8.0F);
        float charge = Mth.clamp((ticks - ThuyLeiSnare.RISE) / (ThuyLeiSnare.FIRE - ThuyLeiSnare.RISE), 0.0F, 1.0F);
        float recoil = pulse(ticks, ThuyLeiSnare.FIRE - 1.0F, ThuyLeiSnare.FIRE + 2.0F, ThuyLeiSnare.BURST + 4.0F,
                ThuyLeiSnare.END);
        this.legs(stand, -0.3F, 0.55F, 0.35F, 0.35F);
        this.rightLeg.zRot = 0.25F * stand;
        this.leftLeg.zRot = -0.25F * stand;
        this.drop += 0.14F * stand;
        float shake = Mth.sin(ageInTicks * 2.8F) * 0.04F * charge * stand;
        this.lean = Mth.lerp(stand, this.lean, -0.12F + 0.4F * recoil) + shake;
        this.head.xRot = Mth.lerp(stand, this.head.xRot,
                Mth.clamp(boss.getXRot(), -70.0F, 30.0F) * Mth.DEG_TO_RAD + shake);
        this.hair.xRot = Mth.lerp(stand, this.hair.xRot, 0.5F + 0.9F * charge + shake * 4.0F);
        this.skirt.xRot = Mth.lerp(stand, this.skirt.xRot, 0.15F + 0.35F * charge);
    }

    /** The arms as joint angles: the upper arm about x, y and z, then the forearm about its own elbow. */
    private static final float[] REST = {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F};
    private static final float[] CHAMBER_RIGHT = {0.07F, 0.51F, 0.03F, -0.35F, 1.05F, -0.87F};
    private static final float[] CHAMBER_LEFT = {0.56F, -1.15F, -0.83F, 0.01F, -0.48F, 0.84F};
    private static final float[][] STRIKE_RIGHT = {{-1.36F, -0.5F, 0.32F, -0.39F, 0.81F, 0.98F},
            {-1.36F, -0.01F, -0.4F, -1.02F, 0.18F, 0.72F}, {-1.59F, 0.06F, -1.33F, -0.42F, 0.78F, 1.36F}};
    private static final float[][] STRIKE_LEFT = {{-1.31F, 0.09F, 0.22F, -0.88F, -0.16F, -0.45F},
            {-1.36F, 0.0F, 0.4F, 0.44F, -0.76F, -0.97F}, {-1.56F, -0.06F, 1.31F, -1.54F, -0.19F, -1.46F}};

    private static final float[] SPREAD_RIGHT = {0.17F, -0.18F, 1.72F, 0.18F, 1.64F, 0.06F};
    private static final float[] SPREAD_LEFT = {0.1F, -0.21F, -1.96F, -1.05F, -0.69F, 0.38F};

    /** Takes both arms some way toward a pose. */
    private void arms(float amount, float[] right, float[] left) {
        reach(amount, this.rightArm, this.rightForearm, right);
        reach(amount, this.leftArm, this.leftForearm, left);
    }

    private static void reach(float amount, QuadPart upper, QuadPart lower, float[] pose) {
        upper.xRot = Mth.lerp(amount, upper.xRot, pose[0]);
        upper.yRot = Mth.lerp(amount, upper.yRot, pose[1]);
        upper.zRot = Mth.lerp(amount, upper.zRot, pose[2]);
        lower.xRot = Mth.lerp(amount, lower.xRot, pose[3]);
        lower.yRot = Mth.lerp(amount, lower.yRot, pose[4]);
        lower.zRot = Mth.lerp(amount, lower.zRot, pose[5]);
    }

    /**
     * Planted wide with the hands drawn in at his hips, then a palm driven out; up into the air for a second, and the
     * recoil of that one throws him back over in a flip; and on landing one last palm. The arms open further apart on
     * each, and stay ready at his hips after.
     */
    private void palmFan(float ticks) {
        this.arms(ease(ticks / 10.0F), CHAMBER_RIGHT, CHAMBER_LEFT);
        float stance = pulse(ticks, 0.0F, 10.0F, 60.0F, 68.0F);
        this.legs(stance, -0.3F, 0.55F, 0.35F, 0.35F);
        this.rightLeg.zRot = 0.25F * stance;
        this.leftLeg.zRot = -0.25F * stance;
        this.drop += 0.14F * stance;
        float strike = 0.0F;
        for (int i = 0; i < STRIKE_RIGHT.length; i++) {
            float at = i == 0 ? 14.0F : i == 1 ? 30.0F : 54.0F;
            float thrust = pulse(ticks, at - 7.0F, at - 1.0F, at + 4.0F, at + 11.0F);
            this.arms(thrust, STRIKE_RIGHT[i], STRIKE_LEFT[i]);
            strike = Math.max(strike, thrust);
            this.spin += (i - 1) * 0.12F * thrust;
        }
        this.lean = Mth.lerp(strike, this.lean, -0.2F);
        // Down and up into the leap, knees drawn up as he rises
        this.crouch(pulse(ticks, 14.0F, 17.0F, 18.0F, 21.0F));
        // One knee driven up high and the other leg left long beneath him, held easily through the climb
        float jump = pulse(ticks, 18.0F, 25.0F, 31.0F, 37.0F);
        this.legs(jump, -1.7F, 1.8F, 0.12F, 0.12F);
        this.rightLeg.zRot = Mth.lerp(jump, this.rightLeg.zRot, 0.12F);
        this.lean = Mth.lerp(jump, this.lean, -0.1F);
        // The recoil: over backwards, knees tucked
        float tuck = pulse(ticks, 31.0F, 35.0F, 42.0F, 48.0F);
        if (ticks > 31.0F && ticks < 49.0F) {
            this.lean = ease((ticks - 31.0F) / 17.0F) * Mth.TWO_PI;
        }
        this.legs(tuck, -1.5F, 1.9F, -1.3F, 2.1F);
        this.crouch(1.2F * pulse(ticks, 46.0F, 49.0F, 50.0F, 54.0F));
        this.head.xRot = Mth.lerp(strike, this.head.xRot, 0.1F);
        float flare = Math.max(Math.max(stance, strike), tuck);
        this.hair.xRot = Mth.lerp(flare, this.hair.xRot, 0.5F + 0.6F * Math.max(strike, tuck));
        this.skirt.xRot = Mth.lerp(Math.max(strike, tuck), this.skirt.xRot, 0.35F);
    }

    /**
     * Sunk low, then up into the air with one knee drawn high and bent over them, his face turned down to where the
     * laser will land. He shakes as each gathers, and each one's kick snaps him back.
     */
    private void airLaser(ThuyLei boss, float ticks, float ageInTicks) {
        this.crouch(1.3F * pulse(ticks, 0.0F, 4.0F, 5.0F, 7.0F));
        float aloft = pulse(ticks, ThuyLei.AIR_LEAP, ThuyLei.AIR_LEAP + 4.0F, ThuyLei.AIR_FALL,
                ThuyLei.AIR_FALL + 8.0F);
        float drift = Mth.sin(ageInTicks * 0.2F);
        this.legs(aloft, -1.1F + drift * 0.08F, 1.7F, 0.25F - drift * 0.08F, 0.45F);
        this.lean = Mth.lerp(aloft, this.lean, -0.35F);
        this.head.xRot = Mth.lerp(aloft, this.head.xRot,
                Mth.clamp(boss.getXRot(), -30.0F, 75.0F) * Mth.DEG_TO_RAD);
        this.hair.xRot = Mth.lerp(aloft, this.hair.xRot, 0.9F + drift * 0.1F);
        this.skirt.xRot = Mth.lerp(aloft, this.skirt.xRot, 0.4F);
        // In flight the whole of him lies along the slant he is thrown on, head first, legs trailing
        double[] now = boss.ghost(0);
        double[] before = boss.ghost(2);
        if (now != null && before != null && aloft > 0.0F) {
            double dx = now[0] - before[0];
            double dy = now[1] - before[1];
            double dz = now[2] - before[2];
            float body = (float) now[3] * Mth.DEG_TO_RAD;
            // Toward his left, and toward where he faces
            double left = dx * Mth.cos(body) + dz * Mth.sin(body);
            double ahead = -dx * Mth.sin(body) + dz * Mth.cos(body);
            double speed = Math.sqrt(dx * dx + dy * dy + dz * dz) / 2.0;
            float fly = aloft * (float) Mth.clamp((speed - 0.15) / 0.45, 0.0, 1.0);
            float upright = (float) Math.max(Math.abs(dy), 0.2);
            this.roll = Mth.lerp(fly, this.roll, Mth.clamp((float) Math.atan2(left, upright), -1.3F, 1.3F));
            this.lean = Mth.lerp(fly, this.lean, Mth.clamp((float) Math.atan2(-ahead, upright), -1.0F, 1.0F));
            this.legs(fly, 0.15F, 0.15F, 0.35F, 0.25F);
            this.head.xRot = Mth.lerp(fly, this.head.xRot, -0.3F);
            this.hair.xRot = Mth.lerp(fly, this.hair.xRot, 1.4F);
            this.skirt.xRot = Mth.lerp(fly, this.skirt.xRot, 0.6F);
        }
        for (int shot : ThuyLei.AIR_SHOTS) {
            float charge = pulse(ticks, shot - 7.0F, shot - 1.0F, shot, shot + 1.0F);
            this.lean += Mth.sin(ageInTicks * 2.8F) * 0.05F * charge;
            float recoil = pulse(ticks, shot, shot + 1.5F, shot + 3.0F, shot + 10.0F);
            this.lean = Mth.lerp(recoil, this.lean, 0.75F);
            this.legs(recoil, 0.45F, 0.35F, 0.7F, 0.3F);
            this.head.xRot = Mth.lerp(recoil, this.head.xRot, -0.4F);
            this.hair.xRot = Mth.lerp(recoil, this.hair.xRot, 1.3F);
        }
        this.crouch(1.2F * pulse(ticks, ThuyLei.AIR_FALL + 8.0F, ThuyLei.AIR_FALL + 10.0F, ThuyLei.AIR_FALL + 10.0F,
                ThuyLei.AIR_FALL + 16.0F));
    }

    private static final float[] RAISED_RIGHT = {2.01F, -1.71F, 0.57F, 0.25F, -0.94F, 0.86F};
    private static final float[] RAISED_LEFT = {2.98F, 0.27F, 0.01F, -0.99F, 0.55F, -0.33F};
    private static final float[] SLAM_RIGHT = {-1.01F, 0.04F, -0.35F, -0.33F, 0.06F, 0.96F};
    private static final float[] SLAM_LEFT = {-1.04F, -0.13F, 0.42F, -0.27F, 0.0F, -0.89F};

    /**
     * A palm thrown out at them to freeze them where they stand, then down on his haunches with both fists raised
     * and driven into the ground. The blow throws him up with his arms flung wide, and there he shudders harder and
     * harder as he glows, until he bursts.
     */
    private void phaseShift(float ticks, float ageInTicks) {
        this.arms(ease(ticks / 6.0F), CHAMBER_RIGHT, CHAMBER_LEFT);
        float stance = pulse(ticks, 0.0F, 6.0F, 24.0F, 30.0F);
        this.legs(stance, -0.3F, 0.55F, 0.35F, 0.35F);
        this.rightLeg.zRot = 0.25F * stance;
        this.leftLeg.zRot = -0.25F * stance;
        this.drop += 0.14F * stance;
        // The freezing palm, both hands out
        float freeze = pulse(ticks, 1.0F, 5.0F, 11.0F, 16.0F);
        this.arms(freeze, STRIKE_RIGHT[0], STRIKE_LEFT[0]);
        this.lean = Mth.lerp(freeze, this.lean, -0.2F);
        // Down low, the fists lifted over his head
        float crouch = pulse(ticks, 14.0F, 22.0F, 29.0F, 31.0F);
        this.crouch(1.7F * crouch);
        this.arms(pulse(ticks, 15.0F, 23.0F, 27.0F, 29.0F), RAISED_RIGHT, RAISED_LEFT);
        // The slam
        float slam = pulse(ticks, 27.0F, 30.0F, 33.0F, 40.0F);
        this.arms(slam, SLAM_RIGHT, SLAM_LEFT);
        this.lean = Mth.lerp(slam, this.lean, -0.8F);
        this.crouch(1.9F * slam);
        // Thrown up: arms wide, head back, legs trailing, and the shudder
        float open = pulse(ticks, 32.0F, 44.0F, 200.0F, 210.0F);
        this.arms(open, SPREAD_RIGHT, SPREAD_LEFT);
        this.lean = Mth.lerp(open, this.lean, 0.3F);
        this.head.xRot = Mth.lerp(open, this.head.xRot, -0.7F);
        float hang = pulse(ticks, 31.0F, 40.0F, 200.0F, 210.0F);
        this.legs(hang, 0.2F, 0.25F, 0.05F, 0.2F);
        this.hair.xRot = Mth.lerp(Math.max(open, hang), this.hair.xRot, 0.9F);
        this.skirt.xRot = Mth.lerp(hang, this.skirt.xRot, 0.55F);
        float shudder = pulse(ticks, 54.0F, 80.0F, 122.0F, 124.0F);
        this.lean += Mth.sin(ageInTicks * 2.6F) * 0.07F * shudder;
        this.roll += Mth.sin(ageInTicks * 3.1F) * 0.05F * shudder;
    }

    /**
     * Hanging in the air, one knee drawn up and drifting. A quick swiping kick, side about, sends each single dragon off,
     * and both legs thrown wide send the pair.
     */
    private void barrage(float ticks, float ageInTicks) {
        int last = ThuyLei.VOLLEY[ThuyLei.VOLLEY.length - 1];
        float aloft = pulse(ticks, 0.0F, 12.0F, last + 14.0F, last + 22.0F);
        float drift = Mth.sin(ageInTicks * 0.18F);
        this.legs(aloft, -0.95F + drift * 0.08F, 1.7F, 0.25F - drift * 0.1F, 0.45F);
        this.lean = Mth.lerp(aloft, this.lean, 0.2F);
        this.drop += drift * 0.06F * aloft;
        this.head.xRot = Mth.lerp(aloft, this.head.xRot, -0.15F);
        this.hair.xRot = Mth.lerp(aloft, this.hair.xRot, 1.0F + drift * 0.15F);
        this.skirt.xRot = Mth.lerp(aloft, this.skirt.xRot, 0.35F + drift * 0.06F);
        // Coiling up as he rises
        this.spin = ticks < 16.0F ? ease(ticks / 16.0F) * Mth.TWO_PI : 0.0F;
        for (int i = 0; i < ThuyLei.VOLLEY.length; i++) {
            float at = ThuyLei.VOLLEY[i];
            float kick = pulse(ticks, at - 5.0F, at, at + 1.0F, at + 5.0F);
            if (kick <= 0.0F) {
                continue;
            }
            if (i == 4 || i == 5) {
                this.legs(kick, -0.2F, 0.05F, -0.2F, 0.05F);
                this.rightLeg.zRot = 1.3F * kick;
                this.leftLeg.zRot = -1.3F * kick;
                this.lean = Mth.lerp(kick, this.lean, 0.5F);
                continue;
            }
            float side = i % 2 == 0 ? 1.0F : -1.0F;
            this.swipe(side, kick, ease((ticks - at + 3.5F) / 3.5F), 1.35F, 0.4F);
            this.spin = side * turn(ticks, at - 4.0F, 0.0F, at - 2.0F, 0.6F, at + 1.0F, -1.4F, at + 4.0F, 0.0F);
        }
    }

    private void combo(float ticks) {
        // Low: a swipe from his right at the ribs
        float low = pulse(ticks, 1.0F, 6.0F, 7.0F, 11.0F);
        this.swipe(1.0F, low, ease((ticks - 2.5F) / 3.5F), 1.0F, 0.25F);
        // High: straight back the other way with the other leg, at the head
        float high = pulse(ticks, 7.0F, 11.0F, 12.0F, 16.0F);
        this.swipe(-1.0F, high, ease((ticks - 8.0F) / 3.0F), 1.5F, 0.55F);
        if (ticks > 2.0F && ticks < 13.0F) {
            this.spin = ticks < 9.0F ? turn(ticks, 2.0F, 0.0F, 4.0F, 0.7F, 7.0F, -1.9F, 9.0F, -0.9F)
                    : turn(ticks, 9.0F, -0.9F, 10.0F, -0.6F, 12.0F, 1.9F, 13.0F, 1.4F);
        }
        // Round: a full turn with the other leg out
        float round = pulse(ticks, 13.0F, 16.0F, 20.0F, 23.0F);
        if (ticks >= 13.0F && ticks < 23.0F) {
            this.spin = Mth.lerp(ease((ticks - 13.0F) / 9.0F), 1.4F, -Mth.TWO_PI);
        }
        this.legs(round, 0.0F, 0.2F, -1.45F, 0.05F);
        this.leftLeg.zRot = Mth.lerp(round, this.leftLeg.zRot, -0.65F);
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
        // Sunk into the takeoff, then over sideways and turned all the way round at once, a twisting aerial
        this.crouch(1.2F * pulse(ticks, 0.0F, 2.5F, 2.5F, 4.0F));
        float air = pulse(ticks, 3.0F, 8.0F, 24.0F, 28.0F);
        float over = ease((ticks - 4.0F) / 22.0F);
        this.roll = way * over * Mth.TWO_PI;
        this.spin = -way * over * Mth.TWO_PI;
        this.legs(air, 0.0F, 0.05F, 0.0F, 0.05F);
        // Legs thrown wide, like spokes
        this.rightLeg.zRot = 0.85F * air;
        this.leftLeg.zRot = -0.85F * air;
        this.hair.xRot = Mth.lerp(air, this.hair.xRot, 0.6F);
        this.crouch(pulse(ticks, 27.0F, 29.0F, 29.0F, 32.0F));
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
        // First in the air: a swipe across them
        float first = pulse(ticks, 16.0F, 20.0F, 21.0F, 25.0F);
        this.swipe(1.0F, first, ease((ticks - 17.0F) / 3.0F), 1.25F, 0.45F);
        if (ticks > 17.0F && ticks < 23.0F) {
            this.spin = turn(ticks, 17.0F, 0.0F, 18.5F, 0.7F, 21.0F, -2.2F, 23.0F, -Mth.TWO_PI);
        }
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

    /**
     * A swipe kick: the knee brought up out to the side and the shin snapped straight, the body tipped away from it.
     * Side is 1 for the right leg and -1 for the left, open how far the shin has unfolded from nothing to one, raise how
     * far the leg lifts and tip how far the body gives way.
     */
    private void swipe(float side, float amount, float open, float raise, float tip) {
        QuadPart leg = side > 0 ? this.rightLeg : this.leftLeg;
        QuadPart shin = side > 0 ? this.rightShin : this.leftShin;
        QuadPart standing = side > 0 ? this.leftLeg : this.rightLeg;
        QuadPart standingShin = side > 0 ? this.leftShin : this.rightShin;
        float strike = snap(open);
        float fold = refold(amount, open);
        // The knee comes up in front, folded tight; the hip turning over carries it out to the side as the shin snaps
        // straight, and on the way down it folds back in before the foot is set down
        float thigh = Mth.lerp(strike, -1.45F, -0.3F) - 0.5F * fold;
        float out = side * raise * Mth.lerp(strike, 0.45F, 1.0F);
        float bend = Mth.lerp(strike, 2.2F, 0.05F) + 1.9F * fold;
        leg.xRot = Mth.lerp(amount, leg.xRot, thigh);
        leg.zRot = Mth.lerp(amount, leg.zRot, out);
        shin.xRot = Mth.lerp(amount, shin.xRot, bend);
        // The body leans well away to carry the leg, a little back, and all of it turns over the standing foot
        float away = side * tip * 1.4F * Mth.lerp(strike, 0.5F, 1.0F);
        float back = 0.15F * strike;
        this.roll = Mth.lerp(amount, this.roll, away);
        this.lean = Mth.lerp(amount, this.lean, back);
        this.stand(standing, standingShin, amount, away, back);
        this.hair.xRot = Mth.lerp(amount, this.hair.xRot, 0.7F + 0.3F * strike);
        this.skirt.xRot = Mth.lerp(amount, this.skirt.xRot, 0.35F + 0.15F * strike);
    }

    /** The leg he stands on: kept straight down under him however he tips, the knee soft, his weight sunk onto it. */
    private void stand(QuadPart standing, QuadPart standingShin, float amount, float roll, float lean) {
        standing.xRot = Mth.lerp(amount, standing.xRot, lean - 0.12F);
        standing.zRot = Mth.lerp(amount, standing.zRot, -roll);
        standingShin.xRot = Mth.lerp(amount, standingShin.xRot, 0.3F);
        this.drop += 0.08F * amount;
        this.pivotX = Mth.lerp(amount, this.pivotX, standing.pivot.x);
    }

    /** A strike: most of the way out at once, the last of it eased in. */
    private static float snap(float open) {
        float rest = 1.0F - Mth.clamp(open, 0.0F, 1.0F);
        return 1.0F - rest * rest * rest;
    }

    /** How far the knee folds back in on the way down: none going out, most halfway back. */
    private static float refold(float amount, float open) {
        return Mth.clamp(open, 0.0F, 1.0F) * amount * (1.0F - amount) * 4.0F * (open >= 1.0F ? 1.0F : 0.0F);
    }

    /**
     * How far round he is, through four moments, each given as a tick and an angle. It starts and ends at rest and runs
     * through the two between without checking, only stopping there if the turn reverses.
     */
    private static float turn(float ticks, float t0, float a0, float t1, float a1, float t2, float a2, float t3,
                              float a3) {
        float first = (a1 - a0) / (t1 - t0);
        float middle = (a2 - a1) / (t2 - t1);
        float last = (a3 - a2) / (t3 - t2);
        float at1 = through(first, middle);
        float at2 = through(middle, last);
        if (ticks < t1) {
            return hermite(ticks, t0, t1, a0, a1, 0.0F, at1);
        }
        if (ticks < t2) {
            return hermite(ticks, t1, t2, a1, a2, at1, at2);
        }
        return hermite(ticks, t2, t3, a2, a3, at2, 0.0F);
    }

    /** The speed to pass a moment at, between the speeds either side, without swinging past it. */
    private static float through(float before, float after) {
        return before * after <= 0.0F ? 0.0F : 2.0F * before * after / (before + after);
    }

    private static float hermite(float ticks, float from, float to, float a, float b, float speedA, float speedB) {
        float span = to - from;
        float s = Mth.clamp((ticks - from) / span, 0.0F, 1.0F);
        float s2 = s * s;
        float s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * a + (s3 - 2 * s2 + s) * span * speedA + (-2 * s3 + 3 * s2) * b
                + (s3 - s2) * span * speedB;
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
        poseStack.translate(this.pivotX, hips + this.drop, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(this.spin));
        // Model space has y down, so a negative turn about x tips the head back
        poseStack.mulPose(Axis.XP.rotation(-this.lean));
        poseStack.mulPose(Axis.ZP.rotation(this.roll));
        poseStack.translate(-this.pivotX, -hips, 0.0F);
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
