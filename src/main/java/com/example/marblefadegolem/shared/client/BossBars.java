package com.example.marblefadegolem.shared.client;

import com.example.marblefadegolem.glacier.client.GlacierBar;
import com.example.marblefadegolem.harrow.client.HarrowBar;
import com.example.marblefadegolem.harrow.entity.ChainedGolem;
import com.example.marblefadegolem.rodovia.client.RodoviaBar;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Replaces the vanilla boss bar of each of the mod's bosses with its own. */
public class BossBars {
    public static void startFrame(RenderGuiEvent.Pre event) {
        GlacierBar.startFrame();
    }

    public static void render(CustomizeGuiOverlayEvent.BossEventProgress event) {
        String marker = event.getBossEvent().getName().getStyle().getInsertion();
        if (Seraph.BAR.equals(marker) || Seraph.FALLEN_BAR.equals(marker)) {
            RodoviaBar.render(event, Seraph.FALLEN_BAR.equals(marker));
        } else if (ChainedGolem.BAR.equals(marker) || ChainedGolem.CORRUPT_BAR.equals(marker)) {
            HarrowBar.render(event, ChainedGolem.CORRUPT_BAR.equals(marker));
        } else {
            // Any other boss is left alone there
            GlacierBar.render(event, marker);
        }
    }
}
