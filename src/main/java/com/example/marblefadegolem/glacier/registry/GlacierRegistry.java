package com.example.marblefadegolem.glacier.registry;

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
