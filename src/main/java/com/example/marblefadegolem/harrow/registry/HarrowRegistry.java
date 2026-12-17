package com.example.marblefadegolem.harrow.registry;

import com.example.marblefadegolem.harrow.entity.ChainedGolem;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Everything Harrow adds to the game. */
public class HarrowRegistry {
    public static final DeferredHolder<EntityType<?>, EntityType<ChainedGolem>> CHAINED_GOLEM =
            ModRegistries.ENTITY_TYPES.register("chained_golem", () -> EntityType.Builder.of(ChainedGolem::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.1F)
                    .eyeHeight(2.8F)
                    .clientTrackingRange(10)
                    .build("chained_golem"));

    public static final DeferredItem<Item> CHAINED_GOLEM_SPAWN_EGG = ModRegistries.ITEMS.register("chained_golem_spawn_egg",
            () -> new DeferredSpawnEggItem(CHAINED_GOLEM, 0x4A5060, 0xD8821A, new Item.Properties()));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(CHAINED_GOLEM.get(), ChainedGolem.createAttributes().build());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(CHAINED_GOLEM_SPAWN_EGG.get());
    }
}
