package com.example.marblefadegolem.thuylei.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Weighed down: everything it does is through the gravity it is registered with. */
public class CrushedEffect extends MobEffect {
    public CrushedEffect() {
        super(MobEffectCategory.HARMFUL, 0x8C121C);
    }
}
