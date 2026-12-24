package com.example.marblefadegolem.shared.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/**
 * The one place the view is drawn back behind the player for the mod's moments: a boss's grab, a sword move, a strike
 * being called, a shape taken. Each asks to hold the view while it lasts; the player's own view is kept from the first
 * ask and given back when the last lets go, however their moments overlap.
 */
public final class ThirdPerson {
    private static final Set<String> HOLDERS = new HashSet<>();
    /** The view the player had before anything held it, or null while nothing does. */
    @Nullable
    private static CameraType own;

    private ThirdPerson() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            HOLDERS.clear();
            giveBack();
        });
        // In a boss's grip the use key does nothing at all, not even begin to
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) -> {
            var player = Minecraft.getInstance().player;
            if (event.isUseItem() && player != null
                    && com.example.marblefadegolem.shared.entity.Grip.held(player)) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            var player = Minecraft.getInstance().player;
            if (player != null && player.isUsingItem()
                    && com.example.marblefadegolem.shared.entity.Grip.held(player)) {
                player.stopUsingItem();
            }
        });
    }

    /**
     * Holds the view behind the player, or lets it go, for the given reason. Held from behind it is always from
     * behind; otherwise it is only drawn back from the first person, a view from the front left as it is.
     */
    public static void hold(String reason, boolean held, boolean fromBehind) {
        Minecraft minecraft = Minecraft.getInstance();
        if (held) {
            if (HOLDERS.isEmpty() && own == null) {
                own = minecraft.options.getCameraType();
            }
            HOLDERS.add(reason);
            CameraType now = minecraft.options.getCameraType();
            if (now.isFirstPerson() || fromBehind && now != CameraType.THIRD_PERSON_BACK) {
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (HOLDERS.remove(reason) && HOLDERS.isEmpty()) {
            giveBack();
        }
    }

    /** Whether anything holds the view now. */
    public static boolean held() {
        return !HOLDERS.isEmpty();
    }

    private static void giveBack() {
        if (own != null) {
            Minecraft.getInstance().options.setCameraType(own);
            own = null;
        }
    }
}
