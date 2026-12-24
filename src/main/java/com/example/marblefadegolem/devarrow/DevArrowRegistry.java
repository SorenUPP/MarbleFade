package com.example.marblefadegolem.devarrow;

import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** The dev arrow, for testing fights: no recipe, only the creative tab or /give. */
public class DevArrowRegistry {
    public static final DeferredItem<Item> DEV_ARROW = ModRegistries.ITEMS.register("dev_arrow",
            () -> new DevArrowItem(new Item.Properties().rarity(Rarity.EPIC)));
    public static final DeferredHolder<EntityType<?>, EntityType<DevArrow>> DEV_ARROW_ENTITY =
            ModRegistries.ENTITY_TYPES.register("dev_arrow", () -> EntityType.Builder.<DevArrow>of(DevArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).eyeHeight(0.13F).clientTrackingRange(4).updateInterval(20).build("dev_arrow"));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
    }

    public static void weapons(BuildCreativeModeTabContentsEvent event) {
        event.accept(DEV_ARROW.get());
    }
}
