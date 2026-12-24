package com.example.marblefadegolem.thuylei.registry;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.example.marblefadegolem.thuylei.effect.CorruptedEffect;
import com.example.marblefadegolem.thuylei.effect.CrushedEffect;
import com.example.marblefadegolem.thuylei.effect.ElectrifiedEffect;
import com.example.marblefadegolem.thuylei.entity.SkyCombo;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiBlight;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiBolt;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiIllusion;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.example.marblefadegolem.thuylei.item.ThuyLeiTalisman;
import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.example.marblefadegolem.thuylei.world.CourtPlacement;
import com.example.marblefadegolem.thuylei.world.CourtVoid;
import com.example.marblefadegolem.thuylei.world.CourtTilePiece;
import com.example.marblefadegolem.thuylei.world.CrimsonCourt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Everything Thuy Lei adds to the game. */
public class ThuyLeiRegistry {
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLei>> THUY_LEI =
            ModRegistries.ENTITY_TYPES.register("thuy_lei", () -> EntityType.Builder.of(ThuyLei::new, MobCategory.MONSTER)
                    .sized(0.8F, 2.4F)
                    .eyeHeight(2.05F)
                    .clientTrackingRange(10)
                    // Sent every tick, or his dives lag behind the blows
                    .updateInterval(1)
                    .build("thuy_lei"));

    /** A glitch copy of him, sent to draw the eye. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiIllusion>> THUY_LEI_ILLUSION =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_illusion",
                    () -> EntityType.Builder.<ThuyLeiIllusion>of(ThuyLeiIllusion::new, MobCategory.MISC)
                            .sized(0.8F, 2.4F)
                            .eyeHeight(2.05F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .noSave()
                            .build("thuy_lei_illusion"));

    /** One stroke of his red lightning. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiBolt>> THUY_LEI_BOLT =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_bolt",
                    () -> EntityType.Builder.<ThuyLeiBolt>of(ThuyLeiBolt::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(16)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("thuy_lei_bolt"));

    /** Half of the arena corrupted by his dragon's breath. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiBlight>> THUY_LEI_BLIGHT =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_blight",
                    () -> EntityType.Builder.<ThuyLeiBlight>of(ThuyLeiBlight::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(16)
                            .updateInterval(20)
                            .noSave()
                            .fireImmune()
                            .build("thuy_lei_blight"));

    /** His dragon shape. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiDragon>> THUY_LEI_DRAGON =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_dragon",
                    () -> EntityType.Builder.<ThuyLeiDragon>of(ThuyLeiDragon::new, MobCategory.MISC)
                            .sized(2.2F, 2.0F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .noSave()
                            .fireImmune()
                            .build("thuy_lei_dragon"));

    /** The great dragon of the second phase, flying and fighting as the Ender Dragon does. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiWyrm>> THUY_LEI_WYRM =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_wyrm",
                    () -> EntityType.Builder.<ThuyLeiWyrm>of(ThuyLeiWyrm::new, MobCategory.MONSTER)
                            .sized(16.0F, 8.0F)
                            .clientTrackingRange(16)
                            // Sent every tick: the body is strung along where it has been, so gaps show as stutter
                            .updateInterval(1)
                            .fireImmune()
                            .build("thuy_lei_wyrm"));

    /** What holds someone in the air for his eyes. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThuyLeiSnare>> THUY_LEI_SNARE =
            ModRegistries.ENTITY_TYPES.register("thuy_lei_snare",
                    () -> EntityType.Builder.<ThuyLeiSnare>of(ThuyLeiSnare::new, MobCategory.MISC)
                            .sized(0.6F, 0.6F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .noSave()
                            .fireImmune()
                            .build("thuy_lei_snare"));

    /** His arena over the middle of the End island, and the placement that puts it only there. */
    public static final DeferredHolder<StructureType<?>, StructureType<CrimsonCourt>> COURT_STRUCTURE =
            ModRegistries.STRUCTURES.register("crimson_court", () -> () -> CrimsonCourt.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> COURT_TILE =
            ModRegistries.STRUCTURE_PIECES.register("crimson_court_tile",
                    () -> (StructurePieceType) (context, tag) -> new CourtTilePiece(context.structureTemplateManager(), tag));
    public static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<CourtPlacement>> COURT_PLACEMENT =
            ModRegistries.STRUCTURE_PLACEMENTS.register("crimson_court", () -> () -> CourtPlacement.CODEC);

    public static final DeferredItem<Item> THUY_LEI_WYRM_SPAWN_EGG = ModRegistries.ITEMS.register(
            "thuy_lei_wyrm_spawn_egg",
            () -> new DeferredSpawnEggItem(THUY_LEI_WYRM, 0x151419, 0xA67C32, new Item.Properties()));

    public static final DeferredItem<Item> THUY_LEI_SPAWN_EGG = ModRegistries.ITEMS.register("thuy_lei_spawn_egg",
            () -> new DeferredSpawnEggItem(THUY_LEI, 0x151419, 0x8C121C, new Item.Properties()));

    /** On whoever he has kicked into the sky: no harm in itself, and their fall does none either. */
    public static final DeferredHolder<MobEffect, MobEffect> LAUNCHED =
            ModRegistries.EFFECTS.register("launched", CrushedEffect::new);

    /** What his slam leaves on whoever it sends down: three times their weight for a moment. */
    public static final DeferredHolder<MobEffect, MobEffect> CRUSHED =
            ModRegistries.EFFECTS.register("crushed", () -> new CrushedEffect().addAttributeModifier(Attributes.GRAVITY,
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "effect.crushed"), 2.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** His lightning in the body: a shock every two seconds, each one a jolt and a moment stunned. */
    public static final DeferredHolder<MobEffect, MobEffect> ELECTRIFIED =
            ModRegistries.EFFECTS.register("electrified", ElectrifiedEffect::new);

    /** Clears the End's island away from under the court. */
    public static final DeferredHolder<net.minecraft.world.level.levelgen.feature.Feature<?>, CourtVoid> COURT_VOID =
            ModRegistries.FEATURES.register("court_void",
                    () -> new CourtVoid(net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.CODEC));

    /** The roar of his dragon. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> WYRM_ROAR =
            ModRegistries.SOUNDS.register("wyrm_roar", () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "wyrm_roar")));

    /** The roar it gives as it rears up gigantic at the end of its death. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> WYRM_RISE_ROAR =
            ModRegistries.SOUNDS.register("wyrm_rise_roar", () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "wyrm_rise_roar")));

    /** The thunder in its voice as it breathes lightning into the sky. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> WYRM_THUNDER =
            ModRegistries.SOUNDS.register("wyrm_thunder", () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "wyrm_thunder")));

    /** Standing on ground his breath has corrupted: slowed, no healing, the screen glitching. */
    public static final DeferredHolder<MobEffect, MobEffect> CORRUPTED =
            ModRegistries.EFFECTS.register("corrupted", CorruptedEffect::new);

    /** Left by his dragon when it falls: the shape of a smaller one, for whoever carries it. */
    public static final DeferredItem<Item> THUY_LEI_TALISMAN = ModRegistries.ITEMS.register("thuy_lei_talisman",
            () -> new ThuyLeiTalisman(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)
                    .fireResistant()));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
        NeoForge.EVENT_BUS.addListener(SkyCombo::land);
        NeoForge.EVENT_BUS.addListener(ThuyLeiDragon::keep);
        NeoForge.EVENT_BUS.addListener(ThuyLeiSnare::keep);
        CorruptedEffect.register();
        TruePotential.register();
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(THUY_LEI.get(), ThuyLei.createAttributes().build());
        event.put(THUY_LEI_ILLUSION.get(), ThuyLei.createAttributes().build());
        event.put(THUY_LEI_WYRM.get(), ThuyLeiWyrm.createAttributes().build());
    }

    public static void tools(BuildCreativeModeTabContentsEvent event) {
        event.accept(THUY_LEI_TALISMAN.get());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(THUY_LEI_SPAWN_EGG.get());
        event.accept(THUY_LEI_WYRM_SPAWN_EGG.get());
    }
}
