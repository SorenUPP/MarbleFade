package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.item.AirStrike;

/**
 * The shape the wearer's body takes through an air strike: sunk low and gathering while the key is held, then flung
 * upward, arms rising to the spears overhead, and at last thrown forward after them. Plain numbers, so every moment
 * flows into the next.
 */
public final class StrikePose {
    public static final int HEAD = 0, BODY = 1, TWIST = 2, RIGHT_ARM_X = 3, RIGHT_ARM_Z = 4, LEFT_ARM_X = 5,
            LEFT_ARM_Z = 6, RIGHT_LEG_X = 7, LEFT_LEG_X = 8, LEG_SPREAD = 9, CROUCH = 10, AIMING = 11, SIZE = 12;

    //                                        head   body  twist  rArmX  rArmZ  lArmX  lArmZ  rLegX  lLegX spread crouch aim
    private static final float[] SETTLE = {0.35F, 0.25F, 0, 0.35F, 0.35F, 0.35F, -0.35F, 0, 0, 0.12F, 0.55F, 0};
    private static final float[] BRACED = {0.15F, 0.45F, 0, 0.65F, 0.85F, 0.65F, -0.85F, 0, 0, 0.24F, 1.0F, 0};
    private static final float[] LEAPING = {-0.3F, -0.1F, 0, 0.55F, 0.25F, 0.55F, -0.25F, 0.15F, 0.35F, 0.04F, 0, 0};
    private static final float[] OPENING = {-0.15F, 0, 0, -0.2F, 1.25F, -0.2F, -1.25F, -0.15F, 0.2F, 0.08F, 0, 0};
    private static final float[] CALLING = {-0.55F, -0.15F, 0, -0.35F, 2.55F, -0.35F, -2.55F, -0.35F, 0.25F, 0.12F, 0, 0};
    private static final float[] WINDING = {-0.6F, -0.22F, 0.3F, -0.5F, 2.85F, -0.5F, -2.85F, -0.45F, 0.3F, 0.14F, 0, 0};
    private static final float[] THROWN = {0.1F, 0.22F, -0.3F, -1.45F, 0.12F, 0.35F, -1.05F, 0.35F, -0.2F, 0.1F, 0, 1};

    private StrikePose() {
    }

    /** While the key is held, for so many ticks. Returns how strongly the pose replaces the ordinary one. */
    public static float holding(float tick, float[] out) {
        float power = clamp(tick / AirStrike.HOLD);
        blend(out, SETTLE, BRACED, smooth(power));
        // Breathing at first, shaking as it fills
        float breath = (float) Math.sin(tick * 0.16F) * 0.035F;
        float shake = (float) Math.sin(tick * 2.3F) * 0.055F * power * power;
        out[RIGHT_ARM_Z] += breath + shake;
        out[LEFT_ARM_Z] -= breath + shake;
        out[BODY] += breath * 0.5F;
        out[TWIST] += shake * 0.6F;
        return smooth(clamp(tick / 9.0F));
    }

    /** Through the strike itself, so many ticks after the leap. */
    public static float striking(float tick, float[] out) {
        if (tick < 5) {
            blend(out, BRACED, LEAPING, smooth(tick / 5.0F));
        } else if (tick < AirStrike.CHARGE + 6) {
            blend(out, LEAPING, OPENING, smooth((tick - 5) / (AirStrike.CHARGE + 1)));
        } else if (tick < AirStrike.THROW - 10) {
            blend(out, OPENING, CALLING, smooth((tick - AirStrike.CHARGE - 6) / (AirStrike.THROW - AirStrike.CHARGE - 16)));
        } else if (tick < AirStrike.THROW - 3) {
            blend(out, CALLING, WINDING, smooth((tick - AirStrike.THROW + 10) / 7.0F));
        } else {
            blend(out, WINDING, THROWN, smooth((tick - AirStrike.THROW + 3) / 8.0F));
        }
        // Hanging in the air, the limbs drift; while the spears gather, the arms tremble with them
        float airborne = smooth(clamp((tick - 6) / 12.0F));
        float drift = (float) Math.sin(tick * 0.13F) * 0.09F * airborne;
        out[RIGHT_LEG_X] += drift;
        out[LEFT_LEG_X] -= drift;
        float gathering = clamp((tick - AirStrike.CHARGE) / (AirStrike.THROW - AirStrike.CHARGE))
                * clamp((AirStrike.THROW - tick) / 6.0F);
        float shake = (float) Math.sin(tick * 2.1F) * 0.05F * gathering;
        out[RIGHT_ARM_Z] += drift * 0.5F + shake;
        out[LEFT_ARM_Z] -= drift * 0.5F + shake;
        // Each volley gives the throwing arm a small kick
        out[RIGHT_ARM_X] -= 0.09F * out[AIMING] * (float) Math.abs(Math.sin(tick * Math.PI / 8.0));
        return smooth(clamp((AirStrike.END - tick) / 12.0F));
    }

    private static void blend(float[] out, float[] from, float[] to, float t) {
        for (int i = 0; i < SIZE; i++) {
            out[i] = from[i] + (to[i] - from[i]) * t;
        }
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static float smooth(float t) {
        t = clamp(t);
        return t * t * (3.0F - 2.0F * t);
    }
}
