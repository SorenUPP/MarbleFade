package com.example.marblefadegolem.registry;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.entity.ChainedGolem;
import com.example.marblefadegolem.entity.CinderBolt;
import com.example.marblefadegolem.entity.GolemBoss;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MarbleFadeGolem.MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, MarbleFadeGolem.MODID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CINDERBLIGHT_PARTICLE =
            PARTICLES.register("cinderblight", () -> new SimpleParticleType(false));
    /** Seen from far away too. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CINDER_BLAST =
            PARTICLES.register("cinder_blast", () -> new SimpleParticleType(true));
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MarbleFadeGolem.MODID);

    /** Sized to the Blockbench design: 3.4 blocks to the top of the head, back spikes stick out above. */
    public static final DeferredHolder<EntityType<?>, EntityType<GolemBoss>> GLACIER = ENTITY_TYPES.register("glacier",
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
    public static final DeferredHolder<EntityType<?>, EntityType<GolemBoss>> EMBER = ENTITY_TYPES.register("ember",
            () -> EntityType.Builder.of(GolemBoss::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.1F)
                    .fireImmune()
                    .eyeHeight(2.75F)
                    .clientTrackingRange(13)
                    .build("ember"));

    public static final DeferredHolder<EntityType<?>, EntityType<CinderBolt>> CINDER_BOLT =
            ENTITY_TYPES.register("cinder_bolt", () -> EntityType.Builder.<CinderBolt>of(CinderBolt::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("cinder_bolt"));

    public static final DeferredHolder<EntityType<?>, EntityType<ChainedGolem>> CHAINED_GOLEM =
            ENTITY_TYPES.register("chained_golem", () -> EntityType.Builder.of(ChainedGolem::new, MobCategory.MONSTER)
                    .sized(1.4F, 3.1F)
                    .eyeHeight(2.8F)
                    .clientTrackingRange(10)
                    .build("chained_golem"));

    public static final DeferredItem<Item> CHAINED_GOLEM_SPAWN_EGG = ITEMS.register("chained_golem_spawn_egg",
            () -> new DeferredSpawnEggItem(CHAINED_GOLEM, 0x4A5060, 0xD8821A, new Item.Properties()));

    public static final DeferredItem<Item> GLACIER_SPAWN_EGG = ITEMS.register("glacier_spawn_egg",
            () -> new DeferredSpawnEggItem(GLACIER, 0xBFE9FF, 0x2E6F9E, new Item.Properties()));
}
