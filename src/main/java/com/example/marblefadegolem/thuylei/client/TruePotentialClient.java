package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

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
    /** Past the head and neck, for one who sees out of its eyes. */
    private static final int BEHIND_EYES = 7;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1.0F, 0.12F, 0.1F), 0.7F);
    private static final Map<Integer, PlayerSerpent> SERPENTS = new HashMap<>();
    private static int held;
    private static boolean spent;
    private static long lastBolt;

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> attack());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::drawPlayer);
        NeoForge.EVENT_BUS.addListener(TruePotentialClient::drawOwn);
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
        });
    }

    /**
     * In the shape the attack key throws bolts instead of blows: one each click, and one as often as they come back
     * while it is held. It is kept from reaching the game, so that it neither hits nor mines.
     */
    private static void attack() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || !TruePotential.shifted(player)) {
            return;
        }
        KeyMapping attack = minecraft.options.keyAttack;
        boolean clicked = false;
        while (attack.consumeClick()) {
            clicked = true;
        }
        boolean holding = minecraft.screen == null && down(minecraft, attack);
        attack.setDown(false);
        long now = player.level().getGameTime();
        // A clock behind the last bolt is another world's
        if ((clicked || holding) && minecraft.screen == null
                && (now - lastBolt >= TruePotential.COOLDOWN || now < lastBolt)) {
            lastBolt = now;
            PacketDistributor.sendToServer(new TruePotential.Strike());
        }
    }

    /** Whether the key a mapping is bound to is held down just now, mouse button or key. */
    private static boolean down(Minecraft minecraft, KeyMapping mapping) {
        InputConstants.Key key = mapping.getKey();
        long window = minecraft.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return key.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(window, key.getValue());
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

    /** Seen out of its own eyes, the rest of their body is still there behind them, for them to look back on. */
    private static void drawOwn(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || player == null
                || !minecraft.options.getCameraType().isFirstPerson() || !TruePotential.shifted(player)) {
            return;
        }
        PlayerSerpent serpent = SERPENTS.get(player.getId());
        if (serpent == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Vec3 feet = player.getPosition(partialTick);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(feet.x - camera.x, feet.y - camera.y, feet.z - camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        int light = minecraft.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
        SerpentModel.get().render(serpent, partialTick, pose, buffers, light, BEHIND_EYES);
        buffers.endBatch();
        pose.popPose();
    }
}
