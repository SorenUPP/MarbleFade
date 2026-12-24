package com.example.marblefadegolem;

import com.example.marblefadegolem.glacier.client.GlacierClient;
import com.example.marblefadegolem.rodovia.client.RodoviaClient;
import com.example.marblefadegolem.shared.client.BossBars;
import com.example.marblefadegolem.shared.client.SlamShake;
import com.example.marblefadegolem.thuylei.client.ThuyLeiClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

/** Only loaded on the client, so client-only classes (screens, keybinds) are safe here. */
@Mod(value = MarbleFadeGolem.MODID, dist = Dist.CLIENT)
public class MarbleFadeGolemClient {
    /** What all the bosses share, then each one's own renderers and effects. */
    public MarbleFadeGolemClient(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(SlamShake::shake);
        NeoForge.EVENT_BUS.addListener(BossBars::render);
        NeoForge.EVENT_BUS.addListener(BossBars::startFrame);
        com.example.marblefadegolem.shared.client.ThirdPerson.register();
        GlacierClient.register(modEventBus);
        RodoviaClient.register(modEventBus);
        ThuyLeiClient.register(modEventBus);
        com.example.marblefadegolem.milicia.client.MiliciaClient.register(modEventBus);
        com.example.marblefadegolem.devarrow.client.DevArrowClient.register(modEventBus);
        com.example.marblefadegolem.skills.client.SkillsClient.register();
        com.example.marblefadegolem.skills.client.AbilityClient.register(modEventBus);
    }
}
