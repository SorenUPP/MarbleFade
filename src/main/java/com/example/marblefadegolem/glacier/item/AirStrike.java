package com.example.marblefadegolem.glacier.item;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.entity.BarrageFormation;
import com.example.marblefadegolem.glacier.entity.CinderBolt;
import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import io.netty.buffer.ByteBuf;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * MarbleFade's barrage in a player's hands: up into the air, a star of spears gathering overhead, then the rain of them
 * on whatever threatens below.
 */
public final class AirStrike {
    /** How long the key is held before it goes. */
    public static final int HOLD = 100;
    public static final int COOLDOWN = 800;
    public static final int CHARGE = 16;
    public static final int THROW = 76;
    public static final int SPEARS = GolemBoss.BARRAGE_SPEARS;
    public static final int INTERVAL = GolemBoss.BARRAGE_INTERVAL;
    public static final int END = THROW + SPEARS * INTERVAL + 10;
    private static final double LEAP = 1.38;
    private static final double RANGE = 48.0;
    private static final double SCATTER = 10.0;
    private static final double SEEN = 128.0;
    /** How long after it ends a fall still does no harm. */
    private static final int SOFT_LANDING = 200;
    /** Kept on the player, so that one who left mid-air is put back under gravity. */
    private static final String AIRBORNE = MarbleFadeGolem.MODID + ":air_strike";

    /** On the client: who is in the middle of one, by entity id, and when each began. Read by the renderer. */
    public static final Map<Integer, Long> SHOWN = new ConcurrentHashMap<>();
    /** On the client: who is holding the key, by entity id, so that their charge can be seen. */
    public static final Map<Integer, Charge> CHARGING = new ConcurrentHashMap<>();
    private static final int ENDED = 0, BEGAN = 1, GATHERING = 2, LET_GO = 3;
    private static final Map<UUID, Strike> STRIKES = new HashMap<>();
    private static final Map<UUID, Integer> LANDING = new HashMap<>();

    private static final class Strike {
        final ServerPlayer player;
        final ServerLevel level;
        int tick;

        Strike(ServerPlayer player) {
            this.player = player;
            this.level = player.serverLevel();
        }
    }

    /** The key was held long enough. */
    public record Start() implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "air_strike"));
        static final StreamCodec<ByteBuf, Start> CODEC = StreamCodec.unit(new Start());

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /** A charge as the client sees it: when it began, and when it was let go, or -1 while it is still held. */
    public record Charge(long began, long released) {
    }

    /** The key went down or came up, for the others to see. */
    public record Gather(boolean held) implements CustomPacketPayload {
        public static final Type<Gather> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "air_strike_gather"));
        static final StreamCodec<ByteBuf, Gather> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Gather::held, Gather::new);

        @Override
        public Type<Gather> type() {
            return TYPE;
        }
    }

    /** Tells the clients that can see someone how far their strike has got. */
    public record State(int entity, int stage) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "air_strike_state"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::entity,
                ByteBufCodecs.VAR_INT, State::stage, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar network = event.registrar("1");
            // A packet that claims the key was held: start() checks everything that matters
            network.playToServer(Start.TYPE, Start.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    start(player);
                }
            });
            network.playToClient(State.TYPE, State.CODEC, (payload, context) -> {
                long now = context.player().level().getGameTime();
                switch (payload.stage()) {
                    case BEGAN -> {
                        CHARGING.remove(payload.entity());
                        SHOWN.put(payload.entity(), now);
                    }
                    case ENDED -> SHOWN.remove(payload.entity());
                    case GATHERING -> gathering(payload.entity(), now);
                    case LET_GO -> letGo(payload.entity(), now);
                    default -> {
                    }
                }
            });
            network.playToServer(Gather.TYPE, Gather.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player && (!payload.held() || wearing(player))) {
                    // Not back to the one holding the key, who has seen to their own
                    tell(player, payload.held() ? GATHERING : LET_GO, false);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tickAll());
        NeoForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
            UUID id = event.getEntity().getUUID();
            if (STRIKES.containsKey(id) || LANDING.remove(id) != null) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Strike strike = STRIKES.remove(event.getEntity().getUUID());
            if (strike != null) {
                end(strike);
            }
        });
        // Should the game have stopped without a goodbye
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity().getPersistentData().getBoolean(AIRBORNE)) {
                event.getEntity().setNoGravity(false);
                event.getEntity().getPersistentData().remove(AIRBORNE);
            }
        });
    }

    public static void gathering(int entity, long now) {
        CHARGING.put(entity, new Charge(now, -1));
    }

    public static void letGo(int entity, long now) {
        CHARGING.computeIfPresent(entity, (id, charge) -> charge.released() < 0 ? new Charge(charge.began(), now) : charge);
    }

    public static boolean wearing(Player player) {
        return player.getItemBySlot(EquipmentSlot.CHEST).is(GlacierRegistry.SYMPHONY_OF_EMBER.get());
    }

    /** Leaps, if the wearer is able to. */
    public static boolean start(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isFallFlying() || !wearing(player)
                || STRIKES.containsKey(player.getUUID())
                || player.getCooldowns().isOnCooldown(GlacierRegistry.SYMPHONY_OF_EMBER.get())) {
            return false;
        }
        STRIKES.put(player.getUUID(), new Strike(player));
        player.getCooldowns().addCooldown(GlacierRegistry.SYMPHONY_OF_EMBER.get(), COOLDOWN);
        player.getPersistentData().putBoolean(AIRBORNE, true);
        launch(player, new Vec3(0.0, LEAP, 0.0));
        sound(player, SoundEvents.GHAST_SCREAM, 3.0F, 0.6F);
        sound(player, SoundEvents.RAVAGER_ROAR, 2.0F, 0.6F);
        tell(player, BEGAN, true);
        return true;
    }

    /** Everyone near enough to see it, the wearer among them if asked. */
    private static void tell(ServerPlayer player, int stage, boolean wearerToo) {
        State state = new State(player.getId(), stage);
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if ((wearerToo || viewer != player) && viewer.distanceToSqr(player) < SEEN * SEEN
                    && viewer.connection.hasChannel(State.TYPE)) {
                PacketDistributor.sendToPlayer(viewer, state);
            }
        }
    }

    private static void launch(ServerPlayer player, Vec3 movement) {
        player.setDeltaMovement(movement);
        player.hurtMarked = true;
    }

    private static void tickAll() {
        LANDING.values().removeIf(left -> left <= 0);
        LANDING.replaceAll((id, left) -> left - 1);
        STRIKES.values().removeIf(strike -> {
            ServerPlayer player = strike.player;
            if (!player.isAlive() || player.hasDisconnected() || player.serverLevel() != strike.level || ++strike.tick >= END) {
                end(strike);
                return true;
            }
            tick(strike);
            return false;
        });
    }

    private static void end(Strike strike) {
        ServerPlayer player = strike.player;
        player.setNoGravity(false);
        player.getPersistentData().remove(AIRBORNE);
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
        LANDING.put(player.getUUID(), SOFT_LANDING);
        tell(player, ENDED, true);
    }

    private static void tick(Strike strike) {
        ServerPlayer player = strike.player;
        player.resetFallDistance();
        int tick = strike.tick;
        if (tick < CHARGE) {
            return;
        }
        if (!player.isNoGravity()) {
            player.setNoGravity(true);
            launch(player, Vec3.ZERO);
        }
        List<LivingEntity> found = player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(RANGE), other -> threatens(player, other));
        found.sort(Comparator.comparingDouble(player::distanceToSqr));
        if (tick < THROW) {
            float heat = (float) (tick - CHARGE) / (THROW - CHARGE);
            if (tick % Math.max(3, 14 - (int) (heat * 12)) == 0) {
                sound(player, SoundEvents.BLAZE_SHOOT, 0.6F + heat, 0.5F + heat * 1.3F);
            }
            if (tick % 12 == 0) {
                sound(player, SoundEvents.ENCHANTMENT_TABLE_USE, 2.0F, 0.6F + heat);
            }
            if (tick == CHARGE || tick == THROW - 8) {
                sound(player, SoundEvents.ENDER_DRAGON_GROWL, 2.0F, tick == CHARGE ? 0.7F : 1.2F);
            }
            return;
        }
        int index = (tick - THROW) / INTERVAL;
        if ((tick - THROW) % INTERVAL == 0 && index < SPEARS) {
            loose(player, index, found);
        }
    }

    /** Monsters, the twins, and anything that has its eye on the wearer. Never their own side. */
    private static boolean threatens(ServerPlayer player, LivingEntity other) {
        boolean hostile = other instanceof Enemy || other instanceof GolemBoss
                || other instanceof Mob mob && mob.getTarget() == player;
        return hostile && other.isAlive() && !other.isAlliedTo(player)
                && !(other instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()));
    }

    /**
     * One spear. With anyone to aim at, the targets take them in turn and each spear follows its own; with no one,
     * they fall where the wearer looks, every other one scattered about.
     */
    private static void loose(ServerPlayer player, int index, List<LivingEntity> targets) {
        Vec3 point = targets.isEmpty()
                ? player.level().clip(new ClipContext(player.getEyePosition(), player.getEyePosition().add(player.getLookAngle().scale(RANGE)),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation()
                : targets.get(index % targets.size()).position();
        if (targets.isEmpty() && index % 2 == 1) {
            double angle = player.getRandom().nextDouble() * Math.PI * 2;
            double out = 2.5 + player.getRandom().nextDouble() * (SCATTER - 2.5);
            point = point.add(Math.cos(angle) * out, 0.0, Math.sin(angle) * out);
        }
        float yaw = player.getYRot();
        Vec3 from = player.position().add(BarrageFormation.barrageSpearOffset(yaw, pitch(player.getXRot()), index));
        Vec3 out = from.subtract(player.position().add(BarrageFormation.barrageHub(yaw))).normalize();
        out = new Vec3(out.x, Math.abs(out.y) * 0.4, out.z);
        Vec3 start = out.scale(0.8).add(point.subtract(from).normalize().scale(0.6)).add(0.0, 0.2, 0.0).normalize();
        CinderBolt bolt = new CinderBolt(player, start, player.level());
        bolt.setPos(from);
        bolt.makeSwift();
        bolt.curveTo(point.add(0.0, -0.3, 0.0));
        if (targets.isEmpty()) {
            bolt.sharpen();
        } else {
            bolt.seek(targets.get(index % targets.size()));
        }
        player.level().addFreshEntity(bolt);
        sound(player, SoundEvents.TRIDENT_THROW.value(), 2.0F, 0.6F + index * 0.05F);
    }

    /** How steeply the star of spears is tipped, from how the wearer looks. */
    public static float pitch(float look) {
        return Mth.clamp(look, 20.0F, 80.0F);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
