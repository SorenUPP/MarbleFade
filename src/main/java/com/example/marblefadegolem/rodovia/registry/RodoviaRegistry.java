package com.example.marblefadegolem.rodovia.registry;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.effect.BleedingEffect;
import com.example.marblefadegolem.rodovia.effect.StunnedEffect;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.rodovia.entity.SeraphBeam;
import com.example.marblefadegolem.rodovia.entity.SeraphBlood;
import com.example.marblefadegolem.rodovia.entity.SeraphCage;
import com.example.marblefadegolem.rodovia.entity.SeraphHalo;
import com.example.marblefadegolem.rodovia.entity.SeraphSigil;
import com.example.marblefadegolem.rodovia.entity.SeraphSpear;
import com.example.marblefadegolem.rodovia.item.BladeOfRodovia;
import com.example.marblefadegolem.shared.item.ArenaCompass;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Everything Rodovia adds to the game. */
public class RodoviaRegistry {
    public static final DeferredHolder<SoundEvent, SoundEvent> SERAPH_LAUGH = ModRegistries.SOUNDS.register("seraph_laugh",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "seraph_laugh")));

    /** Anastasia's blood: a burst, a shock along the ground, and drops. All seen from far away too. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLOOD_SPLASH =
            ModRegistries.PARTICLES.register("blood_splash", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLOOD_RING =
            ModRegistries.PARTICLES.register("blood_ring", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLOOD_DROP =
            ModRegistries.PARTICLES.register("blood_drop", () -> new SimpleParticleType(true));

    public static final DeferredHolder<EntityType<?>, EntityType<Seraph>> SERAPH =
            ModRegistries.ENTITY_TYPES.register("seraph", () -> EntityType.Builder.of(Seraph::new, MobCategory.MONSTER)
                    .sized(1.0F, 3.0F)
                    .eyeHeight(2.6F)
                    .clientTrackingRange(10)
                    // Sent every tick, or her dives lag behind the blows
                    .updateInterval(1)
                    .build("seraph"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphHalo>> SERAPH_HALO =
            ModRegistries.ENTITY_TYPES.register("seraph_halo", () -> EntityType.Builder.<SeraphHalo>of(SeraphHalo::new, MobCategory.MISC)
                    .sized(0.99F, 0.99F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("seraph_halo"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphSpear>> SERAPH_SPEAR =
            ModRegistries.ENTITY_TYPES.register("seraph_spear", () -> EntityType.Builder.<SeraphSpear>of(SeraphSpear::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("seraph_spear"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphSigil>> SERAPH_SIGIL =
            ModRegistries.ENTITY_TYPES.register("seraph_sigil", () -> EntityType.Builder.<SeraphSigil>of(SeraphSigil::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .build("seraph_sigil"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphCage>> SERAPH_CAGE =
            ModRegistries.ENTITY_TYPES.register("seraph_cage", () -> EntityType.Builder.<SeraphCage>of(SeraphCage::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraph_cage"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphBeam>> SERAPH_BEAM =
            ModRegistries.ENTITY_TYPES.register("seraph_beam", () -> EntityType.Builder.<SeraphBeam>of(SeraphBeam::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraph_beam"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeraphBlood>> SERAPH_BLOOD =
            ModRegistries.ENTITY_TYPES.register("seraph_blood", () -> EntityType.Builder.<SeraphBlood>of(SeraphBlood::new, MobCategory.MISC)
                    .sized(2.0F, 0.1F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .build("seraph_blood"));

    public static final DeferredItem<Item> SERAPH_SPAWN_EGG = ModRegistries.ITEMS.register("seraph_spawn_egg",
            () -> new DeferredSpawnEggItem(SERAPH, 0xF4F5FA, 0xD6AA46, new Item.Properties()));

    public static final DeferredItem<Item> FEATHER_COMPASS = ModRegistries.ITEMS.register("feather_compass",
            () -> new ArenaCompass(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON), "rodovia_arena",
                    "message.marblefadegolem.arena_found", "message.marblefadegolem.no_arena",
                    "item.marblefadegolem.feather_compass.hint"));

    /** What her blade does to those it strikes. */
    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING =
            ModRegistries.EFFECTS.register("bleeding", BleedingEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> STUNNED =
            ModRegistries.EFFECTS.register("stunned", StunnedEffect::new);

    public static final DeferredItem<Item> BLADE_OF_RODOVIA = ModRegistries.ITEMS.register("blade_of_rodovia",
            () -> new BladeOfRodovia(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(SERAPH.get(), Seraph.createAttributes().build());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(SERAPH_SPAWN_EGG.get());
    }

    public static void weapons(BuildCreativeModeTabContentsEvent event) {
        event.accept(BLADE_OF_RODOVIA.get());
    }

    public static void tools(BuildCreativeModeTabContentsEvent event) {
        event.accept(FEATHER_COMPASS.get());
    }
}
