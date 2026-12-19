package com.example.marblefadegolem.spiderqueen.entity;

import com.example.marblefadegolem.spiderqueen.registry.SpiderQueenRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * One of the queen's young, either a small cave spider, quick and frail, or a big armored one, slow and tough.
 * Both climb as a spider does, and die with their mother.
 */
public class Spiderling extends Spider {
    private static final int LIFETIME = 20 * 45;
    private UUID mother;

    public Spiderling(EntityType<? extends Spiderling> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createCaveAttributes() {
        return Spider.createAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.MOVEMENT_SPEED, 0.42);
    }

    public static AttributeSupplier.Builder createArmoredAttributes() {
        return Spider.createAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
    }

    /** Unlike a spider's, its hunger does not fade in daylight. */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LeapAtTargetGoal(this, 0.35F));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    void bornTo(SpiderQueen queen) {
        this.mother = queen.getUUID();
    }

    boolean isChildOf(SpiderQueen queen) {
        return queen.getUUID().equals(this.mother);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel level && this.isAlive() && this.mother != null) {
            Entity queen = level.getEntity(this.mother);
            if (queen == null || !queen.isAlive() || this.tickCount > LIFETIME) {
                level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.2, this.getZ(), 8,
                        0.2, 0.15, 0.2, 0.02);
                this.discard();
            }
        }
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public float getVoicePitch() {
        float pitch = this.getType() == SpiderQueenRegistry.ARMORED_SPIDERLING.get() ? 0.8F : 1.6F;
        return pitch + this.random.nextFloat() * 0.2F;
    }
}
