package com.example.marblefadegolem;

import com.example.marblefadegolem.entity.BossLimit;
import com.example.marblefadegolem.entity.ChainedGolem;
import com.example.marblefadegolem.entity.GolemBoss;
import com.example.marblefadegolem.registry.ModEntities;
import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.slf4j.Logger;

@Mod(MarbleFadeGolem.MODID)
public class MarbleFadeGolem {
    /** Must match mod_id in gradle.properties. */
    public static final String MODID = "marblefadegolem";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Register DeferredRegisters, configs and network payloads here.
     * Ember is the frailer of the two, with 60% of the Glacier's health. The Glacier counts as having more than
     * vanilla's 1024 max health through scaled damage, see {@link GolemBoss#MAX_HEALTH}; nothing global is changed.
     */
    public MarbleFadeGolem(IEventBus modEventBus, ModContainer modContainer) {
        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModEntities.ITEMS.register(modEventBus);
        ModEntities.PARTICLES.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(BossLimit::onJoin);

        modEventBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(ModEntities.GLACIER.get(), GolemBoss.createAttributes().build());
            event.put(ModEntities.EMBER.get(), GolemBoss.createAttributes()
                    .add(Attributes.MAX_HEALTH, GolemBoss.MAX_HEALTH * 0.6).build());
            event.put(ModEntities.CHAINED_GOLEM.get(), ChainedGolem.createAttributes().build());
        });
        modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.accept(ModEntities.GLACIER_SPAWN_EGG.get());
                event.accept(ModEntities.CHAINED_GOLEM_SPAWN_EGG.get());
            }
        });
        LOGGER.info("{} loaded", MODID);
    }
}
