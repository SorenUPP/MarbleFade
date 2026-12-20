package com.example.marblefadegolem.shared.client;

import com.example.marblefadegolem.glacier.client.GlacierBar;
import com.example.marblefadegolem.rodovia.client.RodoviaBar;
import com.example.marblefadegolem.rodovia.entity.Seraph;
import com.example.marblefadegolem.thuylei.client.ThuyLeiBar;
import com.example.marblefadegolem.thuylei.entity.ThuyLei;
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
        } else if (ThuyLei.BAR.equals(marker)) {
            ThuyLeiBar.render(event);
        } else {
            // Any other boss is left alone there
            GlacierBar.render(event, marker);
        }
    }
}
