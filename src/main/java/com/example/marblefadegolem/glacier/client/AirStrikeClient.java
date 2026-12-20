package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.BarrageFormation;
import com.example.marblefadegolem.glacier.item.AirStrike;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** The wearer's side of the Symphony of Ember: the key that is held, the spears overhead, and the armour's shape. */
public class AirStrikeClient {
    private static final KeyMapping KEY = new KeyMapping("key.marblefadegolem.air_strike", InputConstants.Type.KEYSYM,
            InputConstants.KEY_G, "key.categories.marblefadegolem");
    private static final int BARS = 20;
    private static int held;
    private static boolean spent;
    /** How long the key is down before the view draws back to show the charge. */
    private static final int WATCH_AFTER = 5;
    /** The view to go back to once the strike is over, or null while it has not been changed. */
    private static CameraType before;

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        modEventBus.addListener((RegisterClientExtensionsEvent event) -> event.registerItem(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity wearer,
                    net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot,
                    net.minecraft.client.model.HumanoidModel<?> original) {
                SymphonyModel model = SymphonyModel.worn();
                copy(original, model);
                model.track(wearer);
                return model;
            }

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return SymphonyModel.held();
            }
        }, GlacierRegistry.SYMPHONY_OF_EMBER.get()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(AirStrikeClient::spears);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            AirStrike.SHOWN.clear();
            AirStrike.CHARGING.clear();
            held = 0;
            if (before != null) {
                Minecraft.getInstance().options.setCameraType(before);
                before = null;
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.world.entity.LivingEntity> void copy(
            net.minecraft.client.model.HumanoidModel<T> from, SymphonyModel to) {
        from.copyPropertiesTo((net.minecraft.client.model.HumanoidModel<T>) (net.minecraft.client.model.HumanoidModel<?>) to);
    }

    /** Counts how long the key has been down, and shows it filling. It has to be let go before it counts again. */
    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.isPaused()) {
            return;
        }
        view(minecraft, player);
        if (!KEY.isDown()) {
            if (held > 0 && !spent) {
                player.displayClientMessage(Component.empty(), true);
                relax(player);
            }
            held = 0;
            spent = false;
            return;
        }
        if (spent || minecraft.screen != null || !AirStrike.wearing(player)) {
            // A screen opened or the armour came off while charging
            if (held > 0) {
                held = 0;
                relax(player);
            }
            return;
        }
        if (player.getCooldowns().isOnCooldown(GlacierRegistry.SYMPHONY_OF_EMBER.get())) {
            player.displayClientMessage(Component.translatable("message.marblefadegolem.air_strike_cooling")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (held++ == 0) {
            AirStrike.gathering(player.getId(), player.level().getGameTime());
            PacketDistributor.sendToServer(new AirStrike.Gather(true));
        }
        int filled = held * BARS / AirStrike.HOLD;
        player.displayClientMessage(Component.translatable("item.marblefadegolem.symphony_of_ember").append(" ")
                .append(Component.literal("|".repeat(filled)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("|".repeat(BARS - filled)).withStyle(ChatFormatting.DARK_GRAY)), true);
        if (held % 10 == 0) {
            player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 0.5F + 1.5F * held / AirStrike.HOLD);
        }
        if (held >= AirStrike.HOLD) {
            held = 0;
            spent = true;
            PacketDistributor.sendToServer(new AirStrike.Start());
        }
    }

    private static void relax(LocalPlayer player) {
        AirStrike.letGo(player.getId(), player.level().getGameTime());
        PacketDistributor.sendToServer(new AirStrike.Gather(false));
    }

    /** Seen from behind while charging and while the strike lasts, so that the wearer and their spears are in sight; then as before. */
    private static void view(Minecraft minecraft, LocalPlayer player) {
        Long began = AirStrike.SHOWN.get(player.getId());
        // A strike whose end was never heard of runs out by itself
        if (began != null && player.level().getGameTime() - began > AirStrike.END + 40) {
            AirStrike.SHOWN.remove(player.getId());
            began = null;
        }
        boolean watching = began != null || held >= WATCH_AFTER
                // The moment between a full charge and the server's answer
                || spent && AirStrike.CHARGING.containsKey(player.getId())
                        && player.level().getGameTime() - AirStrike.CHARGING.get(player.getId()).began() < AirStrike.HOLD + 20
                        && AirStrike.CHARGING.get(player.getId()).released() < 0;
        if (watching && before == null) {
            before = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!watching && before != null) {
            minecraft.options.setCameraType(before);
            before = null;
        }
    }

    /** The star of spears over each one that is calling the strike, unfolding as it charges and emptying as it rains. */
    private static void spears(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || minecraft.level == null || AirStrike.SHOWN.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        AirStrike.SHOWN.forEach((id, began) -> {
            Entity wearer = minecraft.level.getEntity(id);
            float tick = minecraft.level.getGameTime() - began + partial;
            if (wearer == null || tick < AirStrike.CHARGE || tick > AirStrike.END) {
                return;
            }
            float charge = Math.min(1.0F, (tick - AirStrike.CHARGE) / (AirStrike.THROW - AirStrike.CHARGE));
            float yaw = wearer.getViewYRot(partial);
            float pitch = AirStrike.pitch(wearer.getViewXRot(partial));
            int thrown = tick < AirStrike.THROW ? 0
                    : Math.min(AirStrike.SPEARS, ((int) tick - AirStrike.THROW) / AirStrike.INTERVAL + 1);
            int gone = BarrageFormation.formationIndex(thrown);
            int shown = Math.min(BarrageFormation.FORMATION_SPEARS, (int) (charge * 1.5F * BarrageFormation.FORMATION_SPEARS) + 1);
            Vec3 at = wearer.getPosition(partial).subtract(camera);
            for (int i = gone; i < shown; i++) {
                Vec3 spear = at.add(BarrageFormation.formationOffset(yaw, pitch, i));
                Vec3 aim = BarrageFormation.formationAim(yaw, pitch, i);
                boolean middle = i < BarrageFormation.PENTAGON_SPEARS;
                float pulse = 1.0F + 0.12F * Mth.sin(tick * 0.4F - i * 0.2F);
                pose.pushPose();
                pose.translate(spear.x, spear.y, spear.z);
                pose.mulPose(Axis.YP.rotation((float) Mth.atan2(aim.x, aim.z)));
                pose.mulPose(Axis.XP.rotation((float) -Math.asin(aim.y)));
                CinderSpear.drawSmall(pose, buffers, (middle ? 0.24F : 0.3F) * pulse, middle);
                pose.popPose();
            }
        });
        buffers.endBatch();
    }
}
