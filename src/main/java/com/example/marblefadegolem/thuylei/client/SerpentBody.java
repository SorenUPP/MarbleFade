package com.example.marblefadegolem.thuylei.client;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** What the serpent's body is drawn from: the great dragon itself, or a player in the shape of a smaller one. */
public interface SerpentBody {
    /** The scale it is drawn at: the great dragon's is {@link SerpentModel#SIZE}. */
    float size();

    /** Where the middle of it is drawn, which everything else is drawn from. */
    Vec3 origin(float partialTick);

    /** Where it is the given number of blocks along its body from the middle of it: negative is ahead. */
    Vec3 along(double arc, float partialTick);

    Vec3 heading(float partialTick);

    float age(float partialTick);

    /** How far along its swimming stroke it is, and how much it climbs, glides and dives just now. */
    float cycle(float partialTick);

    float climb();

    float glide();

    float dive();

    /** Down on the ground, sat up in its coils, and thrown up to land, each from 0 to 1. */
    float grounded();

    float seated();

    float flare();

    /** How wide its jaws are open, from 0 to 1. */
    float gape(float partialTick);

    /** How far its head is thrown back, in radians up. */
    float rear(float partialTick);

    /** How far its glow flares past its slow pulse, from 0 to 1. */
    float glow(float partialTick);

    /** What it turns its head to look at, or null to look ahead. */
    @Nullable
    Vec3 lookAt(float partialTick);

    /** How far off what it looks at may be before it stops turning to it, in blocks. */
    default double lookReach() {
        return 20.0;
    }

    Level level();

    /** Ticks since it began to burst apart as it dies, or below 0 while it is whole. */
    default float ruin(float partialTick) {
        return -1.0F;
    }
}
