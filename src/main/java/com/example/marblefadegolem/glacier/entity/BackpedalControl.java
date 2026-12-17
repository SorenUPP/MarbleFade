package com.example.marblefadegolem.glacier.entity;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;

/** The vanilla backwards walk is a crawl, this one goes at a chosen speed. */
final class BackpedalControl extends MoveControl {
    BackpedalControl(Mob mob) {
        super(mob);
    }

    void backpedal(double speed) {
        this.strafe(-1.0F, 0.0F);
        this.speedModifier = speed;
    }
}
