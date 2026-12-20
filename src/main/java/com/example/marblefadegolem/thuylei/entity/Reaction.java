package com.example.marblefadegolem.thuylei.entity;

import com.example.marblefadegolem.MarbleFadeGolem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells everyone who can see a player what has just been done to them in his air combo, so that their body can be
 * seen to take it.
 */
public record Reaction(int entity, int stage) implements CustomPacketPayload {
    public static final int LAUNCHED = 0;
    public static final int HIT_FROM_RIGHT = 1;
    public static final int HIT_FROM_LEFT = 2;
    public static final int SLAMMED = 3;
    public static final int LANDED = 4;
    public static final int HELD = 5;
    public static final int SUSPENDED = 6;

    /**
     * Where someone has got to: the last of the three great moments and when it came, and the side and time of the
     * last kick in the air.
     */
    public record Taken(int stage, long since, long launched, float side, long struck) {
    }

    /** On the client, by entity id. Read by the renderer. */
    public static final Map<Integer, Taken> SHOWN = new ConcurrentHashMap<>();

    static final Type<Reaction> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "thuy_lei_reaction"));
    static final StreamCodec<ByteBuf, Reaction> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Reaction::entity,
            ByteBufCodecs.VAR_INT, Reaction::stage, Reaction::new);

    @Override
    public Type<Reaction> type() {
        return TYPE;
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToClient(TYPE, CODEC, (payload, context) ->
                        take(payload.entity(), payload.stage(), context.player().level().getGameTime())));
    }

    private static void take(int entity, int stage, long now) {
        SHOWN.compute(entity, (id, last) -> {
            if (stage == LAUNCHED || last == null) {
                return new Taken(stage, now, now, 0.0F, -100);
            }
            if (stage == HIT_FROM_RIGHT || stage == HIT_FROM_LEFT) {
                return new Taken(last.stage(), last.since(), last.launched(), stage == HIT_FROM_RIGHT ? 1.0F : -1.0F,
                        now);
            }
            return new Taken(stage, now, last.launched(), last.side(), last.struck());
        });
    }

    /** Server side. Only players have a pose to change. */
    static void tell(LivingEntity victim, int stage) {
        if (victim instanceof Player) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(victim, new Reaction(victim.getId(), stage));
        }
    }
}
