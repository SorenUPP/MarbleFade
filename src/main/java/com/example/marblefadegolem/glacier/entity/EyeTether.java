package com.example.marblefadegolem.glacier.entity;

import com.example.marblefadegolem.MarbleFadeGolem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;
import static com.example.marblefadegolem.glacier.entity.GolemBoss.DATA_GAZE_TARGET;

/** Glacier's eye tether: who holds it, the slowness it builds up, the mark and the freeze before a slam. */
final class EyeTether {
    private final GolemBoss boss;
    public static final double GAZE_RANGE = 16.0;

    /**
     * Glacier's tether.
     *
     * Tethered this long, the slowness goes up a level.
     */
    private static final int SLOW_STEP_TICKS = 100;

    /** Amplifier, 4 is Slowness V. */
    private static final int MAX_SLOWNESS = 4;

    /** After this many steals the holder is marked for the slam. */
    private static final int STEALS_TO_MARK = 2;
    private static final double MARK_RANGE = 64.0;

    /** Tethered this long, the holder is frozen for the slam. */
    private static final int FREEZE_AFTER_TICKS = 120;

    /** Thaw anyway if the golem can't get to them. */
    private static final int FREEZE_LIMIT_TICKS = 200;

    private static final ResourceLocation FROZEN =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "frozen");

    @Nullable
    LivingEntity tetherTarget;

    /** Glacier only. */
    private final Map<UUID, Float> damageDealt = new HashMap<>();
    private int tetherTicks;
    private int tetherSteals;

    /** The tether holder can't lose it and will take the next slam. */
    boolean marked;

    @Nullable
    private LivingEntity frozenVictim;
    private int frozenTicks;

    EyeTether(GolemBoss boss) {
        this.boss = boss;
    }

    /**
     * Glacier's tether goes to whoever has dealt the most damage since the last reset.
     * Once it has been stolen STEALS_TO_MARK times, the new holder keeps it and takes the next slam.
     */
    void recordDamage(LivingEntity attacker, float dealt) {
        this.damageDealt.merge(attacker.getUUID(), Math.max(0.0F, dealt), Float::sum);
        if (this.tetherTarget == null) {
            this.giveTether(this.topDamageDealer(attacker));
        } else if (!this.marked && attacker != this.tetherTarget
                && this.damageDealt.get(attacker.getUUID())
                > this.damageDealt.getOrDefault(this.tetherTarget.getUUID(), 0.0F)) {
            this.giveTether(attacker);
            if (++this.tetherSteals >= STEALS_TO_MARK) {
                this.mark(attacker);
            }
        }
    }

    private LivingEntity topDamageDealer(LivingEntity fallback) {
        LivingEntity best = fallback;
        float most = this.damageDealt.getOrDefault(fallback.getUUID(), 0.0F);
        for (var entry : this.damageDealt.entrySet()) {
            if (entry.getValue() > most && this.boss.level() instanceof ServerLevel level
                    && level.getEntity(entry.getKey()) instanceof LivingEntity living && this.boss.canHoldTether(living)) {
                best = living;
                most = entry.getValue();
            }
        }
        return best;
    }

    private void giveTether(LivingEntity holder) {
        this.tetherTarget = holder;
        this.tetherTicks = 0;
        this.boss.setTarget(holder);
    }

    void mark(LivingEntity holder) {
        this.marked = true;
        this.boss.playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 1.0F, 1.4F);
        if (holder instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.marblefadegolem.marked", this.boss.getDisplayName())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    /**
     * Roots the holder to the spot until the slam lands. They are marked too, so nobody can take the tether.
     */
    private void freeze(LivingEntity victim) {
        this.marked = true;
        this.frozenVictim = victim;
        this.frozenTicks = 0;
        victim.stopRiding();
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance instance = victim.getAttribute(attribute);
            if (instance != null) {
                instance.addOrUpdateTransientModifier(new AttributeModifier(FROZEN, -1.0,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        this.boss.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.GLASS_BREAK,
                this.boss.getSoundSource(), 1.5F, 1.6F);
        if (victim instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.marblefadegolem.frozen", this.boss.getDisplayName())
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    void unfreeze() {
        if (this.frozenVictim == null) {
            return;
        }
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance instance = this.frozenVictim.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(FROZEN);
            }
        }
        this.frozenVictim = null;
    }

    /**
     * Full frost overlay, just short of damage.
     */
    void tickFreeze() {
        LivingEntity victim = this.frozenVictim;
        if (victim == null) {
            return;
        }
        if (++this.frozenTicks > FREEZE_LIMIT_TICKS && this.boss.slam.slamTick == 0) {
            this.resetTether();
            return;
        }
        victim.setTicksFrozen(victim.getTicksRequiredToFreeze() - 1);
        if (this.boss.level() instanceof ServerLevel level && this.frozenTicks % 4 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                    6, victim.getBbWidth() * 0.4, victim.getBbHeight() * 0.3, victim.getBbWidth() * 0.4, 0.0);
        }
    }

    /** Start the contest over: no holder, no damage on record, no mark. */
    void resetTether() {
        this.unfreeze();
        this.tetherTarget = null;
        this.damageDealt.clear();
        this.tetherTicks = 0;
        this.tetherSteals = 0;
        this.marked = false;
        this.boss.setSynced(DATA_GAZE_TARGET, 0);
    }

    /**
     * The holder is gone. Others keep the damage they have dealt.
     * Out of range or out of sight only hides the beam, it comes back when the golem sees them again.
     * Slowness II. Glacier's grows a level for every 5 seconds the same holder stays tethered.
     * Short so it wears off almost as soon as the tether breaks.
     */
    void tickGaze() {
        LivingEntity target = this.tetherTarget;
        if (target != null && (!target.isAlive() || target.level() != this.boss.level()
                || this.boss.isGlacier() && !target.canBeSeenAsEnemy()
                || this.marked && this.boss.distanceToSqr(target) > MARK_RANGE * MARK_RANGE)) {
            this.unfreeze();
            this.damageDealt.remove(target.getUUID());
            if (this.marked) {
                this.marked = false;
                this.tetherSteals = 0;
            }
            this.tetherTarget = target = null;
        }
        boolean gazing = target != null && target.canBeSeenAsEnemy()
                && this.boss.distanceToSqr(target) <= GAZE_RANGE * GAZE_RANGE
                && this.boss.getSensing().hasLineOfSight(target);
        this.boss.setSynced(DATA_GAZE_TARGET, gazing ? target.getId() : 0);

        if (gazing) {
            this.boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
            int slowness = this.boss.isGlacier() ? Math.min(1 + this.tetherTicks++ / SLOW_STEP_TICKS, MAX_SLOWNESS) : 1;
            if (this.boss.isGlacier() && this.tetherTicks > FREEZE_AFTER_TICKS && this.frozenVictim == null) {
                this.freeze(target);
            }
            if (this.boss.tickCount % 5 == 0 || !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, slowness), this.boss);
            }
        }
    }
}
