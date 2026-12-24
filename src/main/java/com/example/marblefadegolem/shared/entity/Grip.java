package com.example.marblefadegolem.shared.entity;

import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A player in a boss's grip: carried or held by anything, thrown up or pinned by Thuy Lei, or stunned by Rodovia.
 * While gripped they can use nothing: no eating or drinking, no drawing a bow, nothing thrown, placed or opened, and
 * whatever they had begun to use is stopped.
 */
public final class Grip {
    private Grip() {
    }

    public static boolean held(LivingEntity entity) {
        return entity.isPassenger()
                || entity.hasEffect(ThuyLeiRegistry.LAUNCHED)
                || entity.hasEffect(ThuyLeiRegistry.CRUSHED)
                || entity.hasEffect(RodoviaRegistry.STUNNED);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Start event) -> {
            if (event.getEntity() instanceof Player player && held(player)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Tick event) -> {
            if (event.getEntity() instanceof Player player && held(player)) {
                // Seized mid bite or mid draw: let go of it
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (held(event.getEntity())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (held(event.getEntity())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (held(event.getEntity())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteractSpecific event) -> {
            if (held(event.getEntity())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        });
    }
}
