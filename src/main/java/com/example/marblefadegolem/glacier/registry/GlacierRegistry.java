package com.example.marblefadegolem.glacier.registry;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.item.SymphonyOfEmber;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import com.example.marblefadegolem.glacier.world.CalderaStructure;
import com.example.marblefadegolem.glacier.world.DragonPiece;
import com.example.marblefadegolem.glacier.world.CalderaTilePiece;
import com.example.marblefadegolem.glacier.world.MountainPiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.item.Rarity;
import com.example.marblefadegolem.shared.item.ArenaCompass;
import com.example.marblefadegolem.glacier.entity.CinderBolt;
import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Everything the Glacier and Ember fight adds to the game. */
public class GlacierRegistry {
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CINDERBLIGHT_PARTICLE =
            ModRegistries.PARTICLES.register("cinderblight", () -> new SimpleParticleType(false));

    /** Seen from far away too. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CINDER_BLAST =
            ModRegistries.PARTICLES.register("cinder_blast", () -> new SimpleParticleType(true));

    /** Sized to the Blockbench design: 3.4 blocks to the top of the head, back spikes stick out above. */
    public static final DeferredHolder<EntityType<?>, EntityType<GolemBoss>> GLACIER = ModRegistries.ENTITY_TYPES.register("glacier",
            () -> EntityType.Builder.of(GolemBoss::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.4F)
                    .eyeHeight(3.05F)
                    .clientTrackingRange(13)
                    .build("glacier"));

    /**
     * Glacier's ranged guard, with its own model. Spawned along with it.
     *
     * It walks through its own fire.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<GolemBoss>> EMBER = ModRegistries.ENTITY_TYPES.register("ember",
            () -> EntityType.Builder.of(GolemBoss::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.1F)
                    .fireImmune()
                    .eyeHeight(2.75F)
                    .clientTrackingRange(13)
                    .build("ember"));

    public static final DeferredHolder<EntityType<?>, EntityType<CinderBolt>> CINDER_BOLT =
            ModRegistries.ENTITY_TYPES.register("cinder_bolt", () -> EntityType.Builder.<CinderBolt>of(CinderBolt::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("cinder_bolt"));

    public static final DeferredItem<Item> GLACIER_SPAWN_EGG = ModRegistries.ITEMS.register("glacier_spawn_egg",
            () -> new DeferredSpawnEggItem(GLACIER, 0xBFE9FF, 0x2E6F9E, new Item.Properties()));

    public static final DeferredHolder<StructureType<?>, StructureType<CalderaStructure>> CALDERA_STRUCTURE =
            ModRegistries.STRUCTURES.register("split_caldera", () -> () -> CalderaStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CALDERA_MOUNTAIN =
            ModRegistries.STRUCTURE_PIECES.register("caldera_mountain",
                    () -> (StructurePieceType) (context, tag) -> new MountainPiece(tag));
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CALDERA_DRAGON =
            ModRegistries.STRUCTURE_PIECES.register("caldera_dragon",
                    () -> (StructurePieceType) (context, tag) -> new DragonPiece(tag));
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CALDERA_TILE =
            ModRegistries.STRUCTURE_PIECES.register("caldera_tile",
                    () -> (StructurePieceType) (context, tag) -> new CalderaTilePiece(context.structureTemplateManager(), tag));

    /** Finds the Split Caldera, where the twins wait. */
    public static final DeferredItem<Item> COMPASS_OF_KINGS = ModRegistries.ITEMS.register("compass_of_kings",
            () -> new ArenaCompass(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON), "split_caldera",
                    "message.marblefadegolem.caldera_found", "message.marblefadegolem.no_caldera",
                    "item.marblefadegolem.compass_of_kings.hint"));

    /** As strong as netherite. Its one layer is only a formality: the chestplate brings its own shape and texture. */
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> EMBER_ARMOUR =
            ModRegistries.ARMOR_MATERIALS.register("ember", () -> new ArmorMaterial(Map.of(ArmorItem.Type.CHESTPLATE, 8), 15,
                    SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(Items.NETHERITE_INGOT),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "ember"))),
                    3.0F, 0.1F));
    /** MarbleFade leaves it behind. */
    public static final DeferredItem<Item> SYMPHONY_OF_EMBER = ModRegistries.ITEMS.register("symphony_of_ember",
            () -> new SymphonyOfEmber(EMBER_ARMOUR, new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                    .durability(ArmorItem.Type.CHESTPLATE.getDurability(37))));

    public static void armour(BuildCreativeModeTabContentsEvent event) {
        event.accept(SYMPHONY_OF_EMBER.get());
    }

    public static void tools(BuildCreativeModeTabContentsEvent event) {
        event.accept(COMPASS_OF_KINGS.get());
    }

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
    }

    /**
     * Ember is the frailer of the two, with 60% of the Glacier's health. The Glacier counts as having more than
     * vanilla's 1024 max health through scaled damage, see {@link GolemBoss#MAX_HEALTH}; nothing global is changed.
     */
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(GLACIER.get(), GolemBoss.createAttributes().build());
        event.put(EMBER.get(), GolemBoss.createAttributes()
                .add(Attributes.MAX_HEALTH, GolemBoss.MAX_HEALTH * 0.6).build());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(GLACIER_SPAWN_EGG.get());
    }
}
