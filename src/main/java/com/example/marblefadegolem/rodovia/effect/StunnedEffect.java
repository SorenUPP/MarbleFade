package com.example.marblefadegolem.rodovia.effect;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Struck by a spear from her blade: no walking, no jumping, and nothing it strikes is hurt. */
public class StunnedEffect extends MobEffect {
    public StunnedEffect() {
        super(MobEffectCategory.HARMFUL, 0xFFE484);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "stunned");
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, id, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.JUMP_STRENGTH, id, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean applyEffectTick(LivingEntity victim, int amplifier) {
        if (victim instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    /** Whatever the stunned do, claws or arrows, comes to nothing. */
    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            if (event.getSource().getEntity() instanceof LivingEntity attacker
                    && attacker.hasEffect(RodoviaRegistry.STUNNED)) {
                event.setCanceled(true);
            }
        });
    }
}
