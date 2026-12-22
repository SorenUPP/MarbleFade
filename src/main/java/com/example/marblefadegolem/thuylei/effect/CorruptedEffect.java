package com.example.marblefadegolem.thuylei.effect;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;

/**
 * Standing on the ground his breath has corrupted: slowed, unable to heal by any means, the screen glitching crimson.
 * The harm itself comes from the ground, for as long as they stay on it.
 */
public class CorruptedEffect extends MobEffect {
    public CorruptedEffect() {
        super(MobEffectCategory.HARMFUL, 0x3A0610);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "effect.corrupted"), -0.3,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** No healing at all while it lasts. */
    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingHealEvent event) -> {
            if (event.getEntity().hasEffect(ThuyLeiRegistry.CORRUPTED)) {
                event.setCanceled(true);
            }
        });
    }
}
