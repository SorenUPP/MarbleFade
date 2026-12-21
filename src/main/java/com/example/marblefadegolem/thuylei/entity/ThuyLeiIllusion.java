package com.example.marblefadegolem.thuylei.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * A copy of Thuy Lei made of his glitch, sent running at someone so that they watch it and not him. It looks and moves
 * as he does, but it has no bar, harms no one, and breaks up into static as it reaches them or the moment it is hit.
 */
public class ThuyLeiIllusion extends ThuyLei {
    /** How near it comes before it throws its kick, the ticks into the kick it breaks up, and the longest it lasts. */
    private static final double FEINT = 2.8;
    private static final int BREAK = 6;
    private static final int LIFE = 80;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.12F, 0.2F), 0.7F);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(0.92F, 0.66F, 0.18F), 0.7F);

    private int feinted = -1;

    public ThuyLeiIllusion(EntityType<? extends ThuyLei> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    /** Server side, before it joins the level. */
    void send(ThuyLei owner, @Nullable LivingEntity target) {
        this.moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), 0.0F);
        this.yBodyRot = owner.yBodyRot;
        this.yHeadRot = owner.yHeadRot;
        this.setTarget(target);
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    protected boolean isIllusion() {
        return true;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity target = this.getTarget();
        if (this.tickCount > LIFE || target == null || !target.isAlive()) {
            this.shatter();
            return;
        }
        if (this.feinted >= 0) {
            if (++this.feinted >= BREAK) {
                this.shatter();
            }
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (this.distanceTo(target) > FEINT) {
            // Slower than he is, to give him time to get round behind them
            this.getNavigation().moveTo(target, 0.5);
        } else {
            // Right up to them, the kick begins, and there is nothing there
            this.getNavigation().stop();
            this.startKick(ThuyLei.HOP_FLIP);
            this.feinted = 0;
        }
    }

    /** Gone in a burst of static. */
    private void shatter() {
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(RED, this.getX(), this.getY() + 1.2, this.getZ(), 40, 0.4, 0.9, 0.4, 0.0);
            level.sendParticles(GOLD, this.getX(), this.getY() + 1.2, this.getZ(), 40, 0.4, 0.9, 0.4, 0.0);
            level.sendParticles(new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.03F), 1.2F), this.getX(), this.getY() + 1.2, this.getZ(), 20, 0.3,
                    0.8, 0.3, 0.15);
            this.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.4F, 0.6F);
            this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.6F);
        }
        this.discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && source.getEntity() != null) {
            this.shatter();
        }
        return false;
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        return false;
    }
}
