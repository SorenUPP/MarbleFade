package com.example.marblefadegolem.spiderqueen.registry;

import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.example.marblefadegolem.spiderqueen.entity.SpiderQueen;
import com.example.marblefadegolem.spiderqueen.entity.Spiderling;
import com.example.marblefadegolem.spiderqueen.entity.WebShot;
import com.example.marblefadegolem.spiderqueen.entity.WebWrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Everything the Spider Queen adds to the game. */
public class SpiderQueenRegistry {
    public static final DeferredHolder<EntityType<?>, EntityType<SpiderQueen>> SPIDER_QUEEN =
            ModRegistries.ENTITY_TYPES.register("spider_queen", () -> EntityType.Builder.of(SpiderQueen::new, MobCategory.MONSTER)
                    .sized(2.8F, 1.8F)
                    .eyeHeight(1.2F)
                    .clientTrackingRange(10)
                    .build("spider_queen"));

    public static final DeferredHolder<EntityType<?>, EntityType<Spiderling>> SPIDERLING =
            ModRegistries.ENTITY_TYPES.register("spiderling", () -> EntityType.Builder.of(Spiderling::new, MobCategory.MONSTER)
                    .sized(0.6F, 0.4F)
                    .eyeHeight(0.3F)
                    .clientTrackingRange(8)
                    // Gone with the fight: a brood is never left in a saved world
                    .noSave()
                    .build("spiderling"));

    /** Half as big again as a spider. */
    public static final DeferredHolder<EntityType<?>, EntityType<Spiderling>> ARMORED_SPIDERLING =
            ModRegistries.ENTITY_TYPES.register("armored_spiderling", () -> EntityType.Builder.of(Spiderling::new, MobCategory.MONSTER)
                    .sized(2.1F, 1.35F)
                    .eyeHeight(0.95F)
                    .clientTrackingRange(8)
                    .noSave()
                    .build("armored_spiderling"));

    public static final DeferredHolder<EntityType<?>, EntityType<WebShot>> WEB_SHOT =
            ModRegistries.ENTITY_TYPES.register("web_shot", () -> EntityType.Builder.<WebShot>of(WebShot::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(6)
                    .updateInterval(2)
                    .noSave()
                    .build("web_shot"));

    public static final DeferredHolder<EntityType<?>, EntityType<WebWrap>> WEB_WRAP =
            ModRegistries.ENTITY_TYPES.register("web_wrap", () -> EntityType.Builder.<WebWrap>of(WebWrap::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .noSave()
                    .build("web_wrap"));

    public static final DeferredItem<Item> SPIDER_QUEEN_SPAWN_EGG = ModRegistries.ITEMS.register("spider_queen_spawn_egg",
            () -> new DeferredSpawnEggItem(SPIDER_QUEEN, 0x2B1E2E, 0xC4141C, new Item.Properties()));

    /** Loads this class, so that what it registers is known before the registers are filled. */
    public static void init() {
    }

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(SPIDER_QUEEN.get(), SpiderQueen.createAttributes().build());
        event.put(SPIDERLING.get(), Spiderling.createCaveAttributes().build());
        event.put(ARMORED_SPIDERLING.get(), Spiderling.createArmoredAttributes().build());
    }

    public static void spawnEggs(BuildCreativeModeTabContentsEvent event) {
        event.accept(SPIDER_QUEEN_SPAWN_EGG.get());
    }
}
