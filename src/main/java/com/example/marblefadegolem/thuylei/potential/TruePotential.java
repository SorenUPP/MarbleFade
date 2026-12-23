package com.example.marblefadegolem.thuylei.potential;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiBolt;
import com.example.marblefadegolem.thuylei.registry.ThuyLeiRegistry;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The dragon's shape, for players: woken in them for the rest of the fight when its breath curses the whole arena, and
 * theirs for good once they carry the talisman it leaves. Holding the key shifts them into a smaller serpent of their
 * own that flies, and throws the dragon's red lightning wherever they look.
 */
public final class TruePotential {
    /** How long the key is held to take the shape, or to let it go, in ticks. */
    public static final int HOLD = 30;
    public static final int RELEASE = 12;
    /** The scale the serpent is drawn at, and how high over a player's feet its head is. */
    public static final float SIZE = 0.6F;
    public static final double HEAD_UP = 0.9;
    /** While the attack is held lightning pours out: ticks between bolts, how far they reach and what each does. */
    public static final int COOLDOWN = 3;
    private static final double RANGE = 64.0;
    private static final float DAMAGE = 3.0F;
    private static final int ELECTRIFY = 40;
    /** In the shape they are three times as hard to kill. */
    private static final ResourceLocation HEALTH = id("true_potential_health");
    private static final double HEALTH_BONUS = 2.0;
    /** How fast they fly in the dragon's shape: twice a creative player's speed. */
    private static final float FLY_SPEED = 0.1F;
    private static final float WALK_FLY_SPEED = 0.05F;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.08F, 0.12F), 1.8F);

    /** On the server: who has it for the rest of a fight, and by which dragon; who is in the shape, and their bolts. */
    private static final Map<UUID, UUID> GRANTED = new HashMap<>();
    private static final Set<UUID> SHIFTED = new HashSet<>();
    private static final Map<UUID, Long> LAST_BOLT = new HashMap<>();
    private static final Map<UUID, Integer> BOLTS = new HashMap<>();

    /** On the client: who is in the shape, by entity id; when each last threw a bolt; and whether it is woken here. */
    public static final Set<Integer> SHOWN = ConcurrentHashMap.newKeySet();
    public static final Map<Integer, Long> THROWN = new ConcurrentHashMap<>();
    public static volatile boolean woken;

    private TruePotential() {
    }

    /** The key was held long enough: into the shape, or out of it. */
    public record Shift() implements CustomPacketPayload {
        public static final Type<Shift> TYPE = new Type<>(id("true_potential_shift"));
        static final StreamCodec<ByteBuf, Shift> CODEC = StreamCodec.unit(new Shift());

        @Override
        public Type<Shift> type() {
            return TYPE;
        }
    }

    /** A bolt, thrown where they look. */
    public record Strike() implements CustomPacketPayload {
        public static final Type<Strike> TYPE = new Type<>(id("true_potential_strike"));
        static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.unit(new Strike());

        @Override
        public Type<Strike> type() {
            return TYPE;
        }
    }

    /** Tells the clients that can see someone whether they are in the shape. */
    public record Form(int entity, boolean on) implements CustomPacketPayload {
        static final Type<Form> TYPE = new Type<>(id("true_potential_form"));
        static final StreamCodec<ByteBuf, Form> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Form::entity,
                ByteBufCodecs.BOOL, Form::on, Form::new);

        @Override
        public Type<Form> type() {
            return TYPE;
        }
    }

    /** Someone in the shape threw a bolt, so that their jaws open with it. */
    public record Thrown(int entity) implements CustomPacketPayload {
        static final Type<Thrown> TYPE = new Type<>(id("true_potential_thrown"));
        static final StreamCodec<ByteBuf, Thrown> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Thrown::entity,
                Thrown::new);

        @Override
        public Type<Thrown> type() {
            return TYPE;
        }
    }

    /** Tells a player whether it is woken in them for this fight. */
    public record Woken(boolean on) implements CustomPacketPayload {
        static final Type<Woken> TYPE = new Type<>(id("true_potential_woken"));
        static final StreamCodec<ByteBuf, Woken> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Woken::on, Woken::new);

        @Override
        public Type<Woken> type() {
            return TYPE;
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, path);
    }

    public static void payloads(IEventBus modEventBus) {
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar network = event.registrar("1");
            // Both only ask: shift() and strike() check everything that matters
            network.playToServer(Shift.TYPE, Shift.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    shift(player);
                }
            });
            network.playToServer(Strike.TYPE, Strike.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    strike(player);
                }
            });
            network.playToClient(Form.TYPE, Form.CODEC, (payload, context) -> {
                if (payload.on()) {
                    SHOWN.add(payload.entity());
                } else {
                    SHOWN.remove(payload.entity());
                }
            });
            network.playToClient(Thrown.TYPE, Thrown.CODEC, (payload, context) ->
                    THROWN.put(payload.entity(), context.player().level().getGameTime()));
            network.playToClient(Woken.TYPE, Woken.CODEC, (payload, context) -> woken = payload.on());
        });
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getTarget() instanceof ServerPlayer seen && SHIFTED.contains(seen.getUUID())
                    && event.getEntity() instanceof ServerPlayer watcher) {
                PacketDistributor.sendToPlayer(watcher, new Form(seen.getId(), true));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && GRANTED.containsKey(player.getUUID())) {
                PacketDistributor.sendToPlayer(player, new Woken(true));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && SHIFTED.contains(player.getUUID())) {
                revert(player, false);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && SHIFTED.contains(player.getUUID())) {
                PacketDistributor.sendToPlayer(player, new Form(player.getId(), true));
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && SHIFTED.contains(player.getUUID())) {
                revert(player, false);
            }
        });
        // A serpent has no hands: nothing is used, opened, worked or let fall
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (shifted(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (shifted(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (shifted(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (shifted(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ItemTossEvent event) -> {
            if (shifted(event.getPlayer())) {
                event.setCanceled(true);
                event.getPlayer().getInventory().add(event.getEntity().getItem());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerContainerEvent.Open event) -> {
            if (event.getEntity() instanceof ServerPlayer player && shifted(player)) {
                player.closeContainer();
            }
        });
        // In the shape, falls do them no harm
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            if (event.getEntity() instanceof Player player && shifted(player)
                    && event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL)) {
                event.setCanceled(true);
            }
        });
    }

    /** Whether they carry the talisman anywhere about them. */
    public static boolean carries(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ThuyLeiRegistry.THUY_LEI_TALISMAN.get())) {
                return true;
            }
        }
        return player.getOffhandItem().is(ThuyLeiRegistry.THUY_LEI_TALISMAN.get());
    }

    /** Whether they may take the shape: on the server, as it knows; on the client, as it has been told. */
    public static boolean allowed(Player player) {
        if (carries(player)) {
            return true;
        }
        return player.level().isClientSide ? woken : GRANTED.containsKey(player.getUUID());
    }

    /** Whether they are in the dragon's shape just now. */
    public static boolean shifted(Player player) {
        return player.level().isClientSide ? SHOWN.contains(player.getId()) : SHIFTED.contains(player.getUUID());
    }

    /** The dragon's breath fell on them: it is woken in them for the rest of the fight. */
    public static void grant(ServerPlayer player, Entity dragon) {
        boolean fresh = GRANTED.put(player.getUUID(), dragon.getUUID()) == null;
        PacketDistributor.sendToPlayer(player, new Woken(true));
        if (!fresh || SHIFTED.contains(player.getUUID())) {
            return;
        }
        Component key = Component.keybind("key.marblefadegolem.true_potential");
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(
                "message.marblefadegolem.true_potential.title").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                "message.marblefadegolem.true_potential.hold", key).withStyle(ChatFormatting.RED)));
        player.sendSystemMessage(Component.translatable("message.marblefadegolem.true_potential.hold", key)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.5F);
    }

    /** The dragon is gone without being beaten: what its breath woke goes with it. */
    public static void revoke(Entity dragon) {
        MinecraftServer server = dragon.getServer();
        GRANTED.entrySet().removeIf(entry -> {
            if (!entry.getValue().equals(dragon.getUUID())) {
                return false;
            }
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                PacketDistributor.sendToPlayer(player, new Woken(false));
            }
            return true;
        });
    }

    /**
     * The dragon is beaten: everyone who fought it, near its arena or woken by its breath, is left its talisman, and
     * with it the shape for good.
     */
    public static void victory(ServerLevel level, Entity dragon, Vec3 centre) {
        for (ServerPlayer player : level.players()) {
            boolean fought = GRANTED.containsKey(player.getUUID()) && dragon.getUUID().equals(GRANTED.get(player.getUUID()));
            if (player.isSpectator() || !fought && player.distanceToSqr(centre) > 200.0 * 200.0) {
                continue;
            }
            if (!carries(player)) {
                ItemStack talisman = new ItemStack(ThuyLeiRegistry.THUY_LEI_TALISMAN.get());
                if (!player.getInventory().add(talisman)) {
                    player.drop(talisman, false);
                }
                player.sendSystemMessage(Component.translatable("message.marblefadegolem.true_potential.talisman")
                        .withStyle(ChatFormatting.GOLD));
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
        revoke(dragon);
    }

    /** Into the shape, or back out of it. */
    private static void shift(ServerPlayer player) {
        if (SHIFTED.contains(player.getUUID())) {
            revert(player, true);
            return;
        }
        if (!allowed(player) || player.isSpectator() || !player.isAlive()) {
            return;
        }
        SHIFTED.add(player.getUUID());
        var abilities = player.getAbilities();
        abilities.mayfly = true;
        abilities.flying = true;
        abilities.setFlyingSpeed(FLY_SPEED);
        player.onUpdateAbilities();
        player.removeEffect(ThuyLeiRegistry.CORRUPTED);
        player.closeContainer();
        // Three times the health, as hurt as they were
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null && !health.hasModifier(HEALTH)) {
            float share = player.getHealth() / player.getMaxHealth();
            health.addTransientModifier(new AttributeModifier(HEALTH, HEALTH_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            player.setHealth(player.getMaxHealth() * share);
        }
        see(player);
        player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.6, 0.0));
        player.hurtMarked = true;
        ServerLevel level = player.serverLevel();
        Vec3 at = player.position().add(0.0, 1.0, 0.0);
        level.sendParticles(RED, at.x, at.y, at.z, 80, 1.2, 1.0, 1.2, 0.1);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 40, 1.0, 1.0, 1.0, 0.4);
        level.playSound(null, at.x, at.y, at.z, ThuyLeiRegistry.WYRM_ROAR.get(), SoundSource.PLAYERS, 1.2F, 1.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.0F, 1.6F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Form(player.getId(), true));
    }

    private static void revert(ServerPlayer player, boolean shown) {
        SHIFTED.remove(player.getUUID());
        LAST_BOLT.remove(player.getUUID());
        BOLTS.remove(player.getUUID());
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null && health.hasModifier(HEALTH)) {
            float share = player.getHealth() / player.getMaxHealth();
            health.removeModifier(HEALTH);
            player.setHealth(Math.max(1.0F, player.getMaxHealth() * share));
        }
        MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);
        if (sight != null && !sight.isVisible() && !sight.showIcon()) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
        var abilities = player.getAbilities();
        if (!player.isCreative() && !player.isSpectator()) {
            abilities.mayfly = false;
            abilities.flying = false;
            if (!player.onGround()) {
                // Let down gently, not dropped out of the sky
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false, true));
            }
        }
        abilities.setFlyingSpeed(WALK_FLY_SPEED);
        player.onUpdateAbilities();
        if (shown) {
            ServerLevel level = player.serverLevel();
            Vec3 at = player.position().add(0.0, 1.0, 0.0);
            level.sendParticles(RED, at.x, at.y, at.z, 40, 0.8, 0.8, 0.8, 0.05);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 0.6F);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Form(player.getId(), false));
    }

    /** A bolt of the dragon's red lightning from their jaws, where they look, as often as it has come back. */
    private static void strike(ServerPlayer player) {
        if (!SHIFTED.contains(player.getUUID()) || !player.isAlive()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long last = LAST_BOLT.get(player.getUUID());
        if (last != null && now - last < COOLDOWN) {
            return;
        }
        LAST_BOLT.put(player.getUUID(), now);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        int count = BOLTS.merge(player.getUUID(), 1, Integer::sum);
        // A stream of them, a little scattered, the thunder of only some heard
        Vec3 aim = look.add(player.getRandom().nextGaussian() * 0.015, player.getRandom().nextGaussian() * 0.015,
                player.getRandom().nextGaussian() * 0.015).normalize();
        ThuyLeiBolt bolt = ThuyLeiBolt.strike(level, player, eye.add(look.scale(1.6)), eye.add(aim.scale(RANGE)), DAMAGE,
                ELECTRIFY, 0.7F);
        if (count % 4 != 0) {
            bolt.quiet();
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Thrown(player.getId()));
    }

    /** Night vision for as long as they keep the shape, without its icon or swirl. */
    private static void see(ServerPlayer player) {
        MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);
        if (sight == null || sight.getDuration() < 260 && !sight.isVisible() && !sight.showIcon()) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, false));
        }
    }

    /** Keeps those in the shape flying and clear of the curse, and lets it go from whoever may no longer have it. */
    private static void tick(MinecraftServer server) {
        if (SHIFTED.isEmpty()) {
            return;
        }
        for (UUID id : Set.copyOf(SHIFTED)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                SHIFTED.remove(id);
                continue;
            }
            if (!allowed(player) || player.isSpectator()) {
                revert(player, true);
                player.displayClientMessage(Component.translatable("message.marblefadegolem.true_potential.fades")
                        .withStyle(ChatFormatting.DARK_RED), true);
                continue;
            }
            var abilities = player.getAbilities();
            if (!abilities.mayfly || abilities.getFlyingSpeed() != FLY_SPEED) {
                abilities.mayfly = true;
                abilities.setFlyingSpeed(FLY_SPEED);
                player.onUpdateAbilities();
            }
            player.fallDistance = 0.0F;
            // No hunger, and the dark is no dark to them
            player.getFoodData().setExhaustion(0.0F);
            see(player);
            if (player.hasEffect(ThuyLeiRegistry.CORRUPTED)) {
                player.removeEffect(ThuyLeiRegistry.CORRUPTED);
            }
        }
    }
}
