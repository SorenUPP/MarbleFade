package com.example.marblefadegolem.thuylei.registry;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.example.marblefadegolem.thuylei.effect.CrushedEffect;
import com.example.marblefadegolem.thuylei.entity.SkyCombo;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiIllusion;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiSnare;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.example.marblefadegolem.thuylei.world.CourtPlacement;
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
                            .clientTrackingRange(10)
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

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
        NeoForge.EVENT_BUS.addListener(SkyCombo::land);
        NeoForge.EVENT_BUS.addListener(ThuyLeiDragon::keep);
        NeoForge.EVENT_BUS.addListener(ThuyLeiSnare::keep);
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(THUY_LEI.get(), ThuyLei.createAttributes().build());
        event.put(THUY_LEI_ILLUSION.get(), ThuyLei.createAttributes().build());
        event.put(THUY_LEI_WYRM.get(), ThuyLeiWyrm.createAttributes().build());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(THUY_LEI_SPAWN_EGG.get());
        event.accept(THUY_LEI_WYRM_SPAWN_EGG.get());
    }
}
