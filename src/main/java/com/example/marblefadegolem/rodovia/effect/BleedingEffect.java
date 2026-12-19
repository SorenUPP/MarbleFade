package com.example.marblefadegolem.rodovia.effect;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** The dark side of her blade: the wound stays open, taking a little more each second. */
public class BleedingEffect extends MobEffect {
    private static final float DAMAGE = 1.5F;

    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, 0x8E0A1E);
    }

    @Override
    public boolean applyEffectTick(LivingEntity victim, int amplifier) {
        victim.hurt(victim.damageSources().magic(), DAMAGE * (amplifier + 1));
        if (victim.level() instanceof ServerLevel level) {
            level.sendParticles(RodoviaRegistry.BLOOD_DROP.get(), victim.getX(), victim.getY(0.6), victim.getZ(), 10,
                    victim.getBbWidth() * 0.3, victim.getBbHeight() * 0.2, victim.getBbWidth() * 0.3, 0.05);
        }
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }
}
