package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The player's side of the dragon's shape: the key held to take it, their bolts on the attack key, and every player in
 * the shape drawn as a serpent of their own in place of themselves.
 */
public class TruePotentialClient {
    private static final KeyMapping KEY = new KeyMapping("key.marblefadegolem.true_potential",
            InputConstants.Type.KEYSYM, InputConstants.KEY_B, "key.categories.marblefadegolem");
    private static final int BARS = 20;
    /** How far back the view is drawn from one in the shape, to take in their whole serpent. */
    private static final float VIEW_DISTANCE = 10.0F;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1.0F, 0.12F, 0.1F), 0.7F);
    private static final Map<Integer, PlayerSerpent> SERPENTS = new HashMap<>();
    private static int held;
    private static boolean spent;
    private static long lastBolt;
    /** The view to go back to once out of the shape, or null while it has not been changed. */
    private static CameraType before;

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        SerpentHealthBar.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::interact);
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::screen);
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::hud);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::drawPlayer);
        NeoForge.EVENT_BUS.addListener((CalculateDetachedCameraDistanceEvent event) -> {
            if (event.getCamera().getEntity() instanceof Player player && TruePotential.shifted(player)) {
                event.setDistance(VIEW_DISTANCE);
            }
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null && TruePotential.shifted(player)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            TruePotential.SHOWN.clear();
            TruePotential.THROWN.clear();
            TruePotential.woken = false;
            SERPENTS.clear();
            held = 0;
            if (before != null) {
                Minecraft.getInstance().options.setCameraType(before);
                before = null;
            }
        });
    }

    /**
     * In the shape the attack key pours out lightning for as long as it is held, a bolt as often as they come; it and
     * the use key never reach the game, so that nothing is hit, mined, used or placed.
     */
    private static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && TruePotential.shifted(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    private static void attack(Minecraft minecraft, LocalPlayer player) {
        if (!TruePotential.shifted(player) || minecraft.screen != null || !minecraft.options.keyAttack.isDown()) {
            return;
        }
        long now = player.level().getGameTime();
        // A clock behind the last bolt is another world's
        if (now - lastBolt >= TruePotential.COOLDOWN || now < lastBolt) {
            lastBolt = now;
            PacketDistributor.sendToServer(new TruePotential.Strike());
        }
    }

    /** No inventory of any kind in the shape: a serpent carries nothing. */
    private static void screen(ScreenEvent.Opening event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && TruePotential.shifted(player)
                && event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            event.setCanceled(true);
        }
    }

    /** Nor the hotbar and what goes with it, nor the food bar: it neither holds things nor hungers. */
    private static void hud(RenderGuiLayerEvent.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !TruePotential.shifted(player)) {
            return;
        }
        ResourceLocation layer = event.getName();
        // Their hearts and armour too: the dragon's own bar shows both instead
        if (layer.equals(VanillaGuiLayers.HOTBAR) || layer.equals(VanillaGuiLayers.FOOD_LEVEL)
                || layer.equals(VanillaGuiLayers.PLAYER_HEALTH) || layer.equals(VanillaGuiLayers.ARMOR_LEVEL)
                || layer.equals(VanillaGuiLayers.SELECTED_ITEM_NAME) || layer.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || layer.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || layer.equals(VanillaGuiLayers.AIR_LEVEL)) {
            event.setCanceled(true);
        }
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            SERPENTS.clear();
            return;
        }
        SERPENTS.keySet().removeIf(id -> !TruePotential.SHOWN.contains(id));
        for (int id : TruePotential.SHOWN) {
            Entity entity = level.getEntity(id);
            if (!(entity instanceof Player shifted)) {
                continue;
            }
            PlayerSerpent serpent = SERPENTS.computeIfAbsent(id, key -> new PlayerSerpent(shifted));
            serpent.tick(shifted);
            if (!minecraft.isPaused()) {
                embers(level, serpent, shifted);
            }
        }
        if (!minecraft.isPaused()) {
            key(minecraft, player);
            attack(minecraft, player);
        }
        view(minecraft, player);
    }

    /**
     * In the shape they are seen from behind, their whole serpent in sight, never out of its eyes; out of it, the view
     * they had before comes back.
     */
    private static void view(Minecraft minecraft, LocalPlayer player) {
        if (TruePotential.shifted(player)) {
            if (before == null) {
                before = minecraft.options.getCameraType();
            }
            if (minecraft.options.getCameraType().isFirstPerson()) {
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (before != null) {
            minecraft.options.setCameraType(before);
            before = null;
        }
    }

    /** Crimson embers drifting off the body, and now and then a spark. */
    private static void embers(ClientLevel level, PlayerSerpent serpent, Player player) {
        var random = player.getRandom();
        double length = com.example.marblefadegolem.thuylei.client.SerpentModel.length(TruePotential.SIZE);
        Vec3 at = serpent.along(random.nextDouble() * length, 1.0F)
                .add(random.nextGaussian() * 0.3, random.nextGaussian() * 0.3, random.nextGaussian() * 0.3);
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z,
                    random.nextGaussian() * 0.05, random.nextGaussian() * 0.05, random.nextGaussian() * 0.05);
        } else {
            level.addParticle(EMBER, at.x, at.y, at.z, 0.0, 0.02, 0.0);
        }
    }

    /**
     * Counts how long the key has been down, and shows it filling: long to take the shape, short to let it go. It has
     * to be let go before it counts again.
     */
    private static void key(Minecraft minecraft, LocalPlayer player) {
        if (!KEY.isDown() || minecraft.screen != null) {
            if (held > 0 && !spent) {
                player.displayClientMessage(Component.empty(), true);
            }
            held = 0;
            spent = false;
            return;
        }
        if (spent) {
            return;
        }
        boolean shifted = TruePotential.shifted(player);
        if (!shifted && !TruePotential.allowed(player)) {
            if (held++ == 0) {
                player.displayClientMessage(Component.translatable("message.marblefadegolem.true_potential.sealed")
                        .withStyle(ChatFormatting.DARK_GRAY), true);
            }
            return;
        }
        int need = shifted ? TruePotential.RELEASE : TruePotential.HOLD;
        held++;
        int filled = Math.min(BARS, held * BARS / need);
        player.displayClientMessage(Component.translatable(shifted ? "message.marblefadegolem.true_potential.release"
                        : "message.marblefadegolem.true_potential.name").withStyle(ChatFormatting.RED).append(" ")
                .append(Component.literal("|".repeat(filled)).withStyle(ChatFormatting.DARK_RED))
                .append(Component.literal("|".repeat(BARS - filled)).withStyle(ChatFormatting.DARK_GRAY)), true);
        if (held % 5 == 0 && !shifted) {
            player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F + 1.2F * held / need);
        }
        if (held >= need) {
            held = 0;
            spent = true;
            player.displayClientMessage(Component.empty(), true);
            PacketDistributor.sendToServer(new TruePotential.Shift());
        }
    }

    /** Every player in the shape is drawn as their serpent instead of themselves. */
    private static void drawPlayer(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!TruePotential.shifted(player)) {
            return;
        }
        event.setCanceled(true);
        PlayerSerpent serpent = SERPENTS.get(player.getId());
        if (serpent == null) {
            return;
        }
        SerpentModel.get().render(serpent, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(),
                event.getPackedLight());
    }
}
