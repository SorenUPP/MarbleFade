package com.example.marblefadegolem.glacier.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.example.marblefadegolem.glacier.entity.GolemBoss.BARRAGE_SPEARS;

/** Where the MarbleFade barrage's spears hang while it charges: nested pentagons, then spiral arms. Pure geometry, used by the boss and the renderer. */
public final class BarrageFormation {
    private BarrageFormation() {
    }

    /**
     * The charging formation: nested pentagons in the middle (the first PENTAGON_SPEARS), then spiral arms
     * swirling out around them.
     */
    public static final int PENTAGON_SPEARS = 30;
    public static final int SPIRAL_ARMS = 10;
    public static final int SPIRAL_LENGTH = 8;
    public static final int FORMATION_SPEARS = PENTAGON_SPEARS + SPIRAL_ARMS * SPIRAL_LENGTH;

    /** The middle of the formation, relative to the feet. */
    public static Vec3 barrageHub(float bodyYaw) {
        return Vec3.directionFromRotation(0.0F, bodyYaw).scale(-0.5).add(0.0, 7.0, 0.0);
    }

    /**
     * Where one spear sits in the flat formation, which faces the way it is tipped.
     *
     * Three pentagons with 1, 2 and 3 spears a side.
     * Ring by ring, outwards.
     */
    public static Vec3 formationPlace(float bodyYaw, float pitch, int index) {
        double x;
        double y;
        if (index < PENTAGON_SPEARS) {
            int ring = index < 5 ? 1 : index < 15 ? 2 : 3;
            int along = index - (ring == 1 ? 0 : ring == 2 ? 5 : 15);
            double radius = 0.3 + ring * 0.75;
            double from = Math.PI * 2 * (along / ring) / 5;
            double to = from + Math.PI * 2 / 5;
            double part = (double) (along % ring) / ring;
            x = radius * Mth.lerp(part, Math.sin(from), Math.sin(to));
            y = radius * Mth.lerp(part, Math.cos(from), Math.cos(to));
        } else {
            int spiral = index - PENTAGON_SPEARS;
            int step = spiral / SPIRAL_ARMS;
            double radius = 3.2 + step * 0.55;
            double angle = Math.PI * 2 * (spiral % SPIRAL_ARMS) / SPIRAL_ARMS + step * 0.24;
            x = radius * Math.sin(angle);
            y = radius * Math.cos(angle);
        }
        Vec3 right = Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F);
        Vec3 up = Vec3.directionFromRotation(pitch - 90.0F, bodyYaw);
        return right.scale(x).add(up.scale(y));
    }

    /** Where a spear of the formation hangs, relative to the feet. */
    public static Vec3 formationOffset(float bodyYaw, float pitch, int index) {
        return barrageHub(bodyYaw).add(formationPlace(bodyYaw, pitch, index));
    }

    /** Which way it points: down at the target, splayed a little out from the middle. */
    public static Vec3 formationAim(float bodyYaw, float pitch, int index) {
        return Vec3.directionFromRotation(pitch, bodyYaw)
                .add(formationPlace(bodyYaw, pitch, index).scale(0.05)).normalize();
    }

    /** The formation spear that the barrage's spear of this number leaves from. */
    public static int formationIndex(int spear) {
        return spear * FORMATION_SPEARS / BARRAGE_SPEARS;
    }

    /** Where each of the barrage's spears leaves from. */
    public static Vec3 barrageSpearOffset(float bodyYaw, float pitch, int index) {
        return formationOffset(bodyYaw, pitch, formationIndex(index));
    }
}
