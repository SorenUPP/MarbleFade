package com.example.marblefadegolem.milicia;

import com.example.marblefadegolem.milicia.item.BowOfMilicia;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Bow of Milicia and what it needs. */
public class MiliciaRegistry {
    public static final DeferredItem<Item> BOW_OF_MILICIA = ModRegistries.ITEMS.register("bow_of_milicia",
            () -> new BowOfMilicia(new Item.Properties().durability(1024).rarity(Rarity.EPIC).fireResistant()));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
        Homing.register();
    }

    public static void weapons(BuildCreativeModeTabContentsEvent event) {
        event.accept(BOW_OF_MILICIA.get());
    }
}
