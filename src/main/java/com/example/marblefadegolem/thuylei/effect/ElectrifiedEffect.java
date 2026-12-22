package com.example.marblefadegolem.thuylei.effect;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * His red lightning left in the body: every two seconds it shocks them, a little harm, a jolt that throws them off
 * their footing and a moment stunned where they stand.
 */
public class ElectrifiedEffect extends MobEffect {
    /** Ticks from one shock to the next, and how long each holds them. */
    public static final int GAP = 40;
    public static final int SHOCK = 12;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.08F, 0.12F), 0.9F);

    public ElectrifiedEffect() {
        super(MobEffectCategory.HARMFUL, 0xE0142A);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % GAP == GAP / 2;
    }

    @Override
    public boolean applyEffectTick(LivingEntity victim, int amplifier) {
        if (!(victim.level() instanceof ServerLevel level)) {
            return true;
        }
        victim.hurt(victim.damageSources().magic(), 1.5F + amplifier);
        victim.addEffect(new MobEffectInstance(RodoviaRegistry.STUNNED, SHOCK, 0, false, false, true));
        var random = victim.getRandom();
        victim.setDeltaMovement(victim.getDeltaMovement().add((random.nextDouble() - 0.5) * 0.35, 0.18,
                (random.nextDouble() - 0.5) * 0.35));
        victim.hurtMarked = true;
        double mid = victim.getY() + victim.getBbHeight() * 0.5;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), mid, victim.getZ(), 10, 0.5, 0.6, 0.5, 0.3);
        level.sendParticles(RED, victim.getX(), mid, victim.getZ(), 18, 0.4, 0.7, 0.4, 0.05);
        level.playSound(null, victim.getX(), mid, victim.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE,
                0.7F, 1.7F);
        return true;
    }

    /** Whether a shock still has hold of them, from what is left of the effect. */
    public static boolean shocking(int duration) {
        int phase = duration % GAP;
        return phase <= GAP / 2 && phase > GAP / 2 - SHOCK;
    }
}
