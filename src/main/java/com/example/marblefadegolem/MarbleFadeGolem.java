package com.example.marblefadegolem;

import com.example.marblefadegolem.glacier.entity.BossLimit;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.example.marblefadegolem.rodovia.effect.StunnedEffect;
import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import com.example.marblefadegolem.rodovia.world.TowerProtection;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.slf4j.Logger;

@Mod(MarbleFadeGolem.MODID)
public class MarbleFadeGolem {
    /** Must match mod_id in gradle.properties. */
    public static final String MODID = "marblefadegolem";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** The shared registers, then each boss's own things. */
    public MarbleFadeGolem(IEventBus modEventBus, ModContainer modContainer) {
        GlacierRegistry.init();
        RodoviaRegistry.init();
        ModRegistries.ENTITY_TYPES.register(modEventBus);
        ModRegistries.ITEMS.register(modEventBus);
        ModRegistries.PARTICLES.register(modEventBus);
        ModRegistries.SOUNDS.register(modEventBus);
        ModRegistries.EFFECTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(BossLimit::onJoin);
        TowerProtection.register();
        StunnedEffect.register();

        modEventBus.addListener(GlacierRegistry::attributes);
        modEventBus.addListener(RodoviaRegistry::attributes);
        modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                GlacierRegistry.spawnEggs(event);
                RodoviaRegistry.spawnEggs(event);
            } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                RodoviaRegistry.tools(event);
            } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                RodoviaRegistry.weapons(event);
            }
        });
        LOGGER.info("{} loaded", MODID);
    }
}
