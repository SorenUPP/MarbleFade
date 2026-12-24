package com.example.marblefadegolem;

import com.example.marblefadegolem.glacier.item.AirStrike;
import com.example.marblefadegolem.glacier.entity.ArenaPost;
import com.example.marblefadegolem.glacier.entity.BossLimit;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.example.marblefadegolem.rodovia.effect.StunnedEffect;
import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.example.marblefadegolem.shared.world.ArenaProtection;
import com.example.marblefadegolem.thuylei.entity.Reaction;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import com.example.marblefadegolem.thuylei.world.CourtEnd;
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
        ThuyLeiRegistry.init();
        com.example.marblefadegolem.milicia.MiliciaRegistry.init();
        com.example.marblefadegolem.devarrow.DevArrowRegistry.init();
        com.example.marblefadegolem.skills.Skills.register(modEventBus);
        ModRegistries.ENTITY_TYPES.register(modEventBus);
        ModRegistries.ITEMS.register(modEventBus);
        ModRegistries.PARTICLES.register(modEventBus);
        ModRegistries.SOUNDS.register(modEventBus);
        ModRegistries.EFFECTS.register(modEventBus);
        ModRegistries.ARMOR_MATERIALS.register(modEventBus);
        AirStrike.register(modEventBus);
        Reaction.register(modEventBus);
        com.example.marblefadegolem.thuylei.potential.TruePotential.payloads(modEventBus);
        ModRegistries.STRUCTURES.register(modEventBus);
        ModRegistries.STRUCTURE_PIECES.register(modEventBus);
        ModRegistries.STRUCTURE_PLACEMENTS.register(modEventBus);
        ModRegistries.FEATURES.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(BossLimit::onJoin);
        ArenaProtection.register();
        com.example.marblefadegolem.shared.entity.Grip.register();
        CourtEnd.register();
        ArenaPost.register();
        StunnedEffect.register();

        modEventBus.addListener(GlacierRegistry::attributes);
        modEventBus.addListener(RodoviaRegistry::attributes);
        modEventBus.addListener(ThuyLeiRegistry::attributes);
        modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                GlacierRegistry.spawnEggs(event);
                RodoviaRegistry.spawnEggs(event);
                ThuyLeiRegistry.spawnEggs(event);
            } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                RodoviaRegistry.tools(event);
                GlacierRegistry.tools(event);
                ThuyLeiRegistry.tools(event);
            } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                RodoviaRegistry.weapons(event);
                com.example.marblefadegolem.milicia.MiliciaRegistry.weapons(event);
                com.example.marblefadegolem.devarrow.DevArrowRegistry.weapons(event);
                GlacierRegistry.armour(event);
            }
        });
        LOGGER.info("{} loaded", MODID);
    }
}
