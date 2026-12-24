package com.example.marblefadegolem.skills.ability;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.example.marblefadegolem.skills.Skills;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Casting the abilities skills give: the key's request, the checks that its caster may cast it now, and each ability
 * played out on the server, blow by blow, with what the clients need to show it.
 */
public final class Abilities {
    /**
     * Sword Arts: when each of its four blows lands, in ticks from the start: the drawing cut, the rising cut, the spin
     * and the cleave, which falls as the caster lands, at the earliest at its time here.
     */
    public static final int[] ARTS_BLOWS = {9, 15, 24, 37};
    /** Sword Arts: the dash into the drawing cut, the hop of the spin, the leap, the hang at its top and the drop. */
    public static final int ARTS_DASH = 7;
    public static final int ARTS_HOP = 21;
    public static final int ARTS_LEAP = 28;
    public static final int ARTS_HANG = 33;
    public static final int ARTS_DROP = 35;
    /** Sword Arts: how far a foe can be to be taken as its focus, and how close the others to be drawn into it. */
    static final double ARTS_SEEK = 10.0;
    static final double ARTS_NEAR = 6.0;
    /** Sword Arts: while the caster has dashed through their focus, before turning back to face it. */
    public static final int ARTS_TURN = 11;
    /** Sword Arts: the blade flicked clean, and sheathed. */
    public static final int ARTS_FLICK = 47;
    public static final int ARTS_SHEATHE = 52;
    /**
     * Ground Slam: when the caster leaps, hangs at the top drawing the foes in under them, and dives; when they are
     * taken to land, though it falls when they do; and how long after landing the aftershock and the sword wrenched out.
     */
    public static final int SLAM_LEAP = 6;
    public static final int SLAM_HANG = 14;
    public static final int SLAM_DIVE = 17;
    public static final int SLAM_HIT = 20;
    public static final int SLAM_AFTER = 8;
    public static final int SLAM_WRENCH = 14;
    /** How far the slam's shockwave reaches, how far its aftershock, and how far off its focus can be. */
    public static final double SLAM_REACH = 6.5;
    static final double SLAM_AFTER_REACH = 9.0;
    static final double SLAM_SEEK = 10.0;
    /** Blade Bending: when the palm strikes the foe back, when the blades are called up, and so when they burst. */
    public static final int BENDING_PUSH = 3;
    public static final int BENDING_CALL = 4;
    public static final int BENDING_BURST = BENDING_CALL + BladeStorm.BURST;
    /** How far away a foe can be marked for Blade Bending. */
    static final double BENDING_RANGE = 24.0;

    public static final DeferredHolder<EntityType<?>, EntityType<BladeStorm>> BLADE_STORM =
            ModRegistries.ENTITY_TYPES.register("blade_storm", () -> EntityType.Builder.<BladeStorm>of(BladeStorm::new,
                    MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(1).noSave()
                    .build("blade_storm"));
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownBlade>> THROWN_BLADE =
            ModRegistries.ENTITY_TYPES.register("thrown_blade", () -> EntityType.Builder.<ThrownBlade>of(ThrownBlade::new,
                    MobCategory.MISC).sized(0.8F, 0.4F).clientTrackingRange(8).updateInterval(1).noSave()
                    .build("thrown_blade"));

    /** Blade Flow: how long after one ability ends the next must come to carry the Flow on, and its most. */
    public static final int FLOW_WINDOW = 80;
    public static final int FLOW_MAX = 5;

    /** An ability being cast: what, from when, and whether its main moment has come yet. */
    public static final class Cast {
        public final Ability ability;
        public final long start;
        boolean struck;
        /** Sword Arts: the foe the form is aimed at, by entity id, or -1 with none near. */
        public volatile int focus = -1;
        /** Sword Arts, on the server: the way the caster faces, whether the focus is up in the air, and all struck. */
        Vec3 facing = Vec3.ZERO;
        boolean juggled;
        /** Ground Slam, on the server: where the caster comes down, and when they did. */
        Vec3 landing = Vec3.ZERO;
        int hitAt = -1;
        /** Sword Arts, on the server: which blow is being struck, for the marks it leaves. */
        int blow = -1;
        final Set<Integer> marked = new HashSet<>();
        /** Thousand Cuts, on the server: where the caster stood, and the foes cut, in turn. */
        Vec3 origin = Vec3.ZERO;
        final List<Integer> chain = new ArrayList<>();
        /** The Flow it was cast in, which strengthens every blow of it. */
        int flow;

        Cast(Ability ability, long start) {
            this.ability = ability;
            this.start = start;
        }
    }

    static final Map<UUID, Cast> ACTIVE = new HashMap<>();
    static final Map<UUID, long[]> READY = new HashMap<>();

    /** On the client: the casts of every player in sight, by entity id, to pose and draw them. */
    public static final Map<Integer, Cast> SHOWN = new ConcurrentHashMap<>();
    /** On the client: when the blows in sight that struck the ground landed and where, by entity id. */
    public static final Map<Integer, Impact> IMPACTS = new ConcurrentHashMap<>();
    /** On the client: the cuts Sword Arts has left on foes, glowing till the blade is sheathed. */
    public static final List<Mark> MARKS = new CopyOnWriteArrayList<>();
    /** On the client: every shockwave rolling out, aftershocks too. */
    public static final List<Impact> RINGS = new CopyOnWriteArrayList<>();
    /** On the client: when each of its own player's abilities is ready again, in game time. */
    public static final long[] READY_AT = new long[Ability.values().length];
    /** On the client: its own player's Flow, and when it runs out. */
    public static int flowShown;
    public static long flowUntil;
    /** On the server: each player's Flow, when it runs out, and the ability that last carried it. */
    static final Map<UUID, long[]> FLOW = new HashMap<>();

    private Abilities() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar network = event.registrar("1");
            network.playToServer(Request.TYPE, Request.CODEC, (payload, context) -> {
                Ability ability = Ability.byId(payload.ability());
                if (ability != null && context.player() instanceof ServerPlayer player) {
                    cast(player, ability);
                }
            });
            network.playToClient(Casting.TYPE, Casting.CODEC, (payload, context) -> {
                Ability ability = Ability.byId(payload.ability());
                if (ability == null) {
                    // Broken off
                    SHOWN.remove(payload.entity());
                } else {
                    // Sent as it begins: begun now, by this side's own clock
                    Cast cast = new Cast(ability, clock(context));
                    cast.focus = payload.focus();
                    SHOWN.put(payload.entity(), cast);
                }
            });
            network.playToClient(Mark.TYPE, Mark.CODEC, (payload, context) -> {
                long now = clock(context);
                MARKS.add(new Mark(payload.caster(), payload.target(), payload.blow(), now,
                        now + payload.sheathe() - payload.time()));
            });
            network.playToClient(Focus.TYPE, Focus.CODEC, (payload, context) -> {
                Cast cast = SHOWN.get(payload.entity());
                if (cast != null) {
                    cast.focus = payload.target();
                }
            });
            network.playToClient(Cooldown.TYPE, Cooldown.CODEC, (payload, context) -> {
                if (payload.ability() >= 0 && payload.ability() < READY_AT.length) {
                    READY_AT[payload.ability()] = clock(context) + payload.readyAt();
                }
            });
            network.playToClient(Flow.TYPE, Flow.CODEC, (payload, context) -> {
                flowShown = payload.count();
                flowUntil = clock(context) + payload.until();
            });
            network.playToClient(Impact.TYPE, Impact.CODEC, (received, context) -> {
                Impact payload = new Impact(received.entity(), received.x(), received.y(), received.z(), clock(context),
                        received.reach(), received.main());
                RINGS.add(payload);
                if (payload.main()) {
                    IMPACTS.put(payload.entity(), payload);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener(Abilities::tick);
        NeoForge.EVENT_BUS.addListener(Techniques::guard);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            ACTIVE.remove(event.getEntity().getUUID());
            READY.remove(event.getEntity().getUUID());
            FLOW.remove(event.getEntity().getUUID());
        });
    }

    /**
     * The game time on the receiving side. Times are sent relative to when they are sent and set by this clock, since
     * a server's clock and its players' need not agree.
     */
    private static long clock(net.neoforged.neoforge.network.handling.IPayloadContext context) {
        return context.player().level().getGameTime();
    }

    /** Asks the server to cast an ability. */
    public static void request(Ability ability) {
        PacketDistributor.sendToServer(new Request(ability.ordinal()));
    }

    /**
     * Whether something has the player in its grip, so that no move of theirs can be begun or carried on: carried or
     * held by anything, thrown up or pinned by Thuy Lei, or stunned by Rodovia.
     */
    public static boolean held(LivingEntity player) {
        return com.example.marblefadegolem.shared.entity.Grip.held(player);
    }

    /** Whether the player holds a sword in their main hand: every sword ability needs one. */
    public static boolean armed(net.minecraft.world.entity.player.Player player) {
        return player.getMainHandItem().is(ItemTags.SWORDS);
    }

    static void cast(ServerPlayer player, Ability ability) {
        long now = player.level().getGameTime();
        long[] ready = READY.computeIfAbsent(player.getUUID(), id -> new long[Ability.values().length]);
        if (!ability.keyed() || player.isSpectator() || !player.isAlive() || !Skills.has(player, ability.skill())
                || !armed(player) || held(player) || ACTIVE.containsKey(player.getUUID())
                || now < ready[ability.ordinal()]) {
            return;
        }
        Cast cast = new Cast(ability, now);
        cast.facing = flatLook(player);
        if (ability == Ability.BLADE_BENDING) {
            LivingEntity target = marked(player);
            if (target == null) {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_BASS,
                        SoundSource.PLAYERS, 0.6F, 0.6F);
                return;
            }
            cast.focus = target.getId();
        } else if (ability == Ability.GROUND_SLAM) {
            // Coming down on the nearest foe before them, or a little ahead with none
            LivingEntity focus = seek(player, cast);
            if (focus != null && focus.distanceTo(player) > SLAM_SEEK) {
                focus = null;
            }
            cast.focus = focus == null ? -1 : focus.getId();
            cast.landing = focus == null ? player.position().add(cast.facing.scale(3.0)) : focus.position();
            if (focus != null) {
                cast.facing = toward(player, focus, cast.facing);
            }
        } else if (ability == Ability.SWORD_ARTS) {
            LivingEntity focus = seek(player, cast);
            cast.focus = focus == null ? -1 : focus.getId();
            if (focus != null) {
                cast.facing = toward(player, focus, cast.facing);
            }
        } else if (ability == Ability.RETURNING_BLADE) {
            // At what they look at, else the nearest before them
            LivingEntity focus = marked(player);
            if (focus == null || focus.distanceTo(player) > Techniques.THROW_RANGE) {
                focus = seek(player, cast);
            }
            cast.focus = focus == null ? -1 : focus.getId();
            if (focus != null) {
                cast.facing = toward(player, focus, cast.facing);
            }
        } else if (ability == Ability.THOUSAND_CUTS) {
            if (!Techniques.chain(player, cast)) {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_BASS,
                        SoundSource.PLAYERS, 0.6F, 0.6F);
                return;
            }
        }
        cast.origin = player.position();
        cast.flow = flow(player, ability, now);
        start(player, cast);
        // The deeper the Flow, the sooner it comes round again
        float cut = 1.0F - 0.08F * (cast.flow - 1);
        ready[ability.ordinal()] = now + Math.round(ability.cooldown() * cut);
        PacketDistributor.sendToPlayer(player, new Cooldown(ability.ordinal(), ready[ability.ordinal()] - now));
        if (cast.flow >= FLOW_MAX) {
            // Full Flow: every other ability brought three seconds nearer
            for (Ability other : Ability.values()) {
                if (other != ability && ready[other.ordinal()] > now) {
                    ready[other.ordinal()] = Math.max(now, ready[other.ordinal()] - 60);
                    PacketDistributor.sendToPlayer(player, new Cooldown(other.ordinal(), ready[other.ordinal()] - now));
                }
            }
        }
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
    }

    /** Sets a cast going, and tells those in sight of it. */
    static void start(ServerPlayer player, Cast cast) {
        ACTIVE.put(player.getUUID(), cast);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Casting(player.getId(), cast.ability.ordinal(), cast.start, cast.focus));
    }

    /**
     * Blade Flow: the Flow a new cast comes in, carried on by a different ability soon after the last, and told to its
     * caster; 1 for those without the skill.
     */
    static int flow(ServerPlayer player, Ability ability, long now) {
        if (!Skills.has(player, Skills.BLADE_FLOW)) {
            return 1;
        }
        long[] flow = FLOW.computeIfAbsent(player.getUUID(), id -> new long[]{0, 0, -1});
        int count = now <= flow[1] && flow[2] != ability.ordinal() ? (int) Math.min(flow[0] + 1, FLOW_MAX) : 1;
        flow[0] = count;
        flow[1] = now + ability.duration() + FLOW_WINDOW;
        flow[2] = ability.ordinal();
        PacketDistributor.sendToPlayer(player, new Flow(count, flow[1] - now));
        if (count > 1) {
            ServerLevel level = player.serverLevel();
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 1.0F, 0.8F + 0.15F * count);
            level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY(1.0), player.getZ(), 10 * count,
                    0.5, 0.6, 0.5, 0.6);
            if (count >= FLOW_MAX) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                        SoundSource.PLAYERS, 0.8F, 1.6F);
            }
        }
        return count;
    }

    /** How much harder the blows of a cast strike for the Flow it was cast in. */
    static float flowPower(int flow) {
        return 1.0F + 0.1F * Math.max(0, flow - 1);
    }

    /** The Flow a player's current cast strikes with, as a multiplier, for blows struck outside it. */
    public static float flowPower(@Nullable Player player) {
        Cast cast = player == null ? null : ACTIVE.get(player.getUUID());
        if (cast != null) {
            return flowPower(cast.flow);
        }
        long[] flow = player == null ? null : FLOW.get(player.getUUID());
        return flow == null || player.level().getGameTime() > flow[1] ? 1.0F : flowPower((int) flow[0]);
    }

    /** The living thing the player looks at, near enough and in plain sight, for Blade Bending. */
    @Nullable
    static LivingEntity marked(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(BENDING_RANGE));
        HitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getLocation();
        }
        AABB box = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.5);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                entity -> entity instanceof LivingEntity living && living.isAlive() && !entity.isSpectator()
                        && !(entity instanceof ArmorStand), eye.distanceToSqr(end));
        if (hit == null) {
            // A little forgiveness: the nearest thing close to where they look
            hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, box.inflate(1.0),
                    entity -> entity instanceof LivingEntity living && living.isAlive() && entity != player
                            && !(entity instanceof ArmorStand), 1.2F);
        }
        return hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
    }

    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Cast cast = ACTIVE.get(player.getUUID());
        if (cast == null) {
            return;
        }
        int t = (int) (player.level().getGameTime() - cast.start);
        if (!player.isAlive() || t > cast.ability.duration()) {
            ACTIVE.remove(player.getUUID());
            return;
        }
        if (held(player)) {
            // Seized by something stronger: the move is broken off, and those watching are told
            ACTIVE.remove(player.getUUID());
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new Casting(player.getId(), -1, 0L, -1));
            return;
        }
        ServerLevel level = player.serverLevel();
        switch (cast.ability) {
            case SWORD_ARTS -> arts(level, player, cast, t);
            case GROUND_SLAM -> slam(level, player, cast, t);
            case BLADE_BENDING -> bending(level, player, cast, t);
            case RETURNING_BLADE -> Techniques.hurl(level, player, cast, t);
            case RIPOSTE -> Techniques.stance(level, player, cast, t);
            case COUNTER -> Techniques.counter(level, player, cast, t);
            case THOUSAND_CUTS -> Techniques.cuts(level, player, cast, t);
        }
    }

    // Sword Arts

    static void arts(ServerLevel level, ServerPlayer player, Cast cast, int t) {
        LivingEntity focus = focus(level, player, cast, t);
        // Facing the focus throughout, but for the moment after dashing through it, before turning back
        if (focus != null && facesFocus(Ability.SWORD_ARTS, t)) {
            cast.facing = toward(player, focus, cast.facing);
        }
        Vec3 forward = cast.facing;
        Vec3 feet = player.position();
        if (t >= ARTS_HOP) {
            player.fallDistance = 0.0F;
        }
        switch (t) {
            case 0 -> {
                // Settling into the stance, hand to the hilt
                sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 0.6F);
                push(player, Vec3.ZERO, 0.0);
            }
            case 3 -> {
                for (int i = 0; i < 16; i++) {
                    double a = Mth.TWO_PI * i / 16;
                    level.sendParticles(ParticleTypes.CLOUD, feet.x + Math.cos(a) * 1.4, feet.y + 0.05,
                            feet.z + Math.sin(a) * 1.4, 0, -Math.cos(a), 0.0, -Math.sin(a), 0.08);
                }
                sound(level, player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.35F, 1.9F);
            }
            case ARTS_DASH -> {
                // Gone in a blink, through the focus to the far side of it
                double reach = 4.0;
                if (focus != null) {
                    reach = Mth.clamp(flat(focus.position().subtract(feet)).length() + focus.getBbWidth() * 0.5 + 2.0,
                            2.0, 9.0);
                }
                // On the ground each tick keeps 0.546 of its speed: this carries them the reach
                push(player, forward.scale(reach * 0.454), 0.0);
                for (int i = 0; i < 12; i++) {
                    Vec3 at = feet.add(forward.scale(reach * i / 12.0));
                    level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 1, 0.1, 0.05, 0.1, 0.02);
                }
                sound(level, player, SoundEvents.TRIDENT_THROW.value(), 1.0F, 1.5F);
            }
            case ARTS_TURN + 2 -> {
                // Turned back on the focus, closing in for the rising cut
                if (focus != null) {
                    double gap = flat(focus.position().subtract(feet)).length() - focus.getBbWidth() * 0.5 - 1.3;
                    push(player, forward.scale(Mth.clamp(gap, 0.0, 4.0) * 0.454), 0.0);
                } else {
                    push(player, forward.scale(0.35), 0.0);
                }
            }
            case ARTS_HOP -> push(player, forward.scale(0.15), 0.36);
            case ARTS_LEAP -> {
                // Up after the focus, if it was thrown up, to meet it at the top
                Vec3 along = forward.scale(0.42);
                if (focus != null && cast.juggled) {
                    Vec3 gap = flat(focus.position().subtract(feet));
                    // Through the air each tick keeps 0.91 of its speed: over the rise that comes to 4.1 times it
                    along = gap.normalize().scale(Mth.clamp(gap.length() - 1.4, 0.0, 6.0) / 4.1);
                }
                push(player, along, 0.72);
                sound(level, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F, 0.6F);
                level.sendParticles(ParticleTypes.CLOUD, feet.x, feet.y + 0.1, feet.z, 14, 0.6, 0.05, 0.6, 0.06);
            }
            case ARTS_HANG, ARTS_HANG + 1 -> {
                // A breath at the top of the leap
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x * 0.5, 0.02, motion.z * 0.5);
                player.hurtMarked = true;
            }
            case ARTS_DROP -> {
                push(player, forward.scale(0.1), -1.9);
                if (focus != null && cast.juggled) {
                    // Struck down ahead of the caster
                    focus.setDeltaMovement(forward.x * 0.2, -2.4, forward.z * 0.2);
                    focus.hurtMarked = true;
                    sound(level, focus, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.5F);
                }
            }
            case ARTS_FLICK -> {
                Vec3 side = player.position().add(forward.scale(0.6)).add(-forward.z * 1.2, 0.6, forward.x * 1.2);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, side.x, side.y, side.z, 1, 0.0, 0.0, 0.0, 0.0);
                sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 1.8F);
            }
            case ARTS_SHEATHE -> sheathe(level, player, cast, 0.6F);
            default -> {
            }
        }
        // The focus, thrown up by the rising cut, kept up through the spin and carried to the top of the leap
        if (focus != null && cast.juggled && t > ARTS_BLOWS[1] + 3 && t < ARTS_DROP) {
            Vec3 aim = t < ARTS_LEAP
                    ? new Vec3(focus.getX(), feet.y + 2.4, focus.getZ())
                    : player.position().add(forward.scale(1.3 + focus.getBbWidth() * 0.5)).add(0.0, 0.3, 0.0);
            hold(focus, aim, t < ARTS_LEAP ? 0.25 : 0.55);
        }
        if (t == ARTS_BLOWS[0] || t == ARTS_BLOWS[1] || t == ARTS_BLOWS[2]) {
            cast.blow = t == ARTS_BLOWS[0] ? 0 : t == ARTS_BLOWS[1] ? 1 : 2;
        }
        if (t == ARTS_BLOWS[0]) {
            // The drawing cut: across, wide, catching what the dash passed through
            for (LivingEntity target : hitArc(level, player, cast, 4.6, 110.0, 1.1F, 0.0F, focus)) {
                // Thrown aside, off the line of the dash
                Vec3 off = flat(target.position().subtract(feet));
                Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
                double away = off.dot(side) >= 0.0 ? 1.0 : -1.0;
                target.setDeltaMovement(side.scale(0.45 * away).add(0.0, 0.25, 0.0));
                target.hurtMarked = true;
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 1,
                        0.0, 0.0, 0.0, 0.0);
            }
            sweepArc(level, player, forward, 2.6, 70.0, -70.0, 0.0);
            sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.3F);
            sound(level, player, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F, 1.2F);
        } else if (t == ARTS_BLOWS[1]) {
            // The rising cut throws the focus up high, the rest a little
            for (LivingEntity target : hitArc(level, player, cast, 4.0, 70.0, 1.0F, 0.0F, focus)) {
                boolean thrown = target == focus;
                target.setDeltaMovement(forward.x * 0.1, thrown ? 0.95 : 0.45, forward.z * 0.1);
                target.hurtMarked = true;
                if (thrown) {
                    cast.juggled = true;
                    level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY(), target.getZ(), 10, 0.3,
                            0.05, 0.3, 0.08);
                }
            }
            sweepArc(level, player, forward, 2.4, -60.0, 60.0, 0.6);
            sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.05F);
            if (cast.juggled) {
                sound(level, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 1.2F);
            }
        } else if (t == ARTS_BLOWS[2] - 3) {
            // The spin draws the foes about in toward the caster
            for (LivingEntity target : near(level, player)) {
                if (target == focus && cast.juggled) {
                    continue;
                }
                Vec3 in = flat(feet.subtract(target.position()));
                double gap = in.length() - target.getBbWidth() * 0.5 - 1.6;
                if (gap > 0.0) {
                    target.setDeltaMovement(in.normalize().scale(Math.min(gap, 3.5) * 0.454).add(0.0, 0.1, 0.0));
                    target.hurtMarked = true;
                }
            }
            sound(level, player, SoundEvents.TRIDENT_RIPTIDE_2.value(), 0.6F, 1.3F);
        } else if (t == ARTS_BLOWS[2]) {
            hitArc(level, player, cast, 4.4, 180.0, 1.2F, 0.7F, focus);
            sweepArc(level, player, forward, 2.8, 0.0, 360.0, 0.3);
            sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
            sound(level, player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6F, 1.6F);
        }
        if (!cast.struck && t >= ARTS_BLOWS[3] - 1 && (player.onGround() || t >= ARTS_BLOWS[3] + 3)) {
            cleave(level, player, cast, focus);
        }
    }

    /**
     * Whether the caster turns to their focus at this moment of a cast: all through Sword Arts but for the moment after
     * dashing through it and the leap, which goes the way it was begun; the Ground Slam till its dive; and all through
     * Blade Bending.
     */
    public static boolean facesFocus(Ability ability, int t) {
        return switch (ability) {
            case SWORD_ARTS -> (t < ARTS_DASH || t >= ARTS_TURN) && (t < ARTS_LEAP || t >= ARTS_BLOWS[3] + 2);
            case GROUND_SLAM -> t < SLAM_DIVE;
            case BLADE_BENDING, RETURNING_BLADE, RIPOSTE -> true;
            case COUNTER -> t >= Techniques.BLINK;
            case THOUSAND_CUTS -> t < Techniques.CUTS_FROM || t >= Techniques.CUTS_END;
        };
    }

    /** The cleave, landing with the caster: the focus driven into the ground, the ground cracking round them. */
    static void cleave(ServerLevel level, ServerPlayer player, Cast cast, @Nullable LivingEntity focus) {
        cast.struck = true;
        cast.blow = 3;
        Vec3 forward = cast.facing;
        if (focus != null && cast.juggled && focus.distanceTo(player) < 6.0F) {
            strike(level, player, cast, focus, 2.2F);
            focus.setDeltaMovement(forward.x * 0.3, 0.15, forward.z * 0.3);
            focus.hurtMarked = true;
        }
        hitArc(level, player, cast, 5.0, 45.0, 1.8F, 1.3F, null);
        for (LivingEntity target : hitArc(level, player, cast, 3.2, 180.0, 0.8F, 0.0F, null)) {
            // Thrown off their feet by the blow to the ground
            Vec3 away = flat(target.position().subtract(player.position()));
            away = away.lengthSqr() > 1.0E-4 ? away.normalize() : forward;
            target.setDeltaMovement(away.scale(0.8).add(0.0, 0.5, 0.0));
            target.hurtMarked = true;
        }
        Vec3 at = focus != null && cast.juggled && focus.distanceTo(player) < 6.0F
                ? focus.position() : player.position().add(forward.scale(1.8));
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, player.getY() - 0.2, at.z));
        ParticleOptions dust = ground.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < 9; i++) {
            Vec3 crack = player.position().add(forward.scale(0.6 + i * 0.5));
            level.sendParticles(dust, crack.x, crack.y + 0.1, crack.z, 6, 0.15, 0.1, 0.15, 0.12);
        }
        level.sendParticles(dust, at.x, player.getY() + 0.1, at.z, 40, 0.8, 0.2, 0.8, 0.2);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, player.getY() + 0.9, at.z, 3, 0.3, 0.5, 0.3, 0.0);
        level.sendParticles(ParticleTypes.CRIT, at.x, player.getY() + 0.8, at.z, 30, 0.6, 0.8, 0.6, 0.45);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, player.getY() + 0.2, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        sound(level, player, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.7F);
        sound(level, player, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 0.8F);
        sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.7F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Impact(player.getId(), at.x, player.getY(), at.z, level.getGameTime(), 3.0F, true));
    }

    /** The click of the sheathed blade, and every foe the form struck cut once more, all at once, where they stand. */
    static void sheathe(ServerLevel level, ServerPlayer player, Cast cast, float power) {
        sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 1.5F);
        sound(level, player, SoundEvents.ANVIL_LAND, 0.25F, 2.0F);
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * power * flowPower(cast.flow);
        boolean any = false;
        for (int id : cast.marked) {
            if (!(level.getEntity(id) instanceof LivingEntity target) || !target.isAlive()
                    || target.distanceTo(player) > 24.0F) {
                continue;
            }
            target.invulnerableTime = 0;
            if (target.hurt(player.damageSources().playerAttack(player), damage)) {
                any = true;
                target.setDeltaMovement(target.getDeltaMovement().multiply(0.2, 1.0, 0.2));
                target.hurtMarked = true;
                // Cut through from both sides at once
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 2,
                        0.3, 0.3, 0.3, 0.0);
                level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.5), target.getZ(), 16, 0.3, 0.5,
                        0.3, 0.5);
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY(0.6), target.getZ(), 6,
                        0.2, 0.2, 0.2, 0.2);
            }
        }
        if (any) {
            sound(level, player, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 0.6F);
            sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        }
    }

    /**
     * The form's focus this tick: the one it was aimed at while it stands, else, at the start of each blow, the next
     * nearest, of which the clients are told.
     */
    @Nullable
    static LivingEntity focus(ServerLevel level, ServerPlayer player, Cast cast, int t) {
        if (cast.focus >= 0 && level.getEntity(cast.focus) instanceof LivingEntity living && living.isAlive()
                && living.distanceTo(player) < ARTS_SEEK + 6.0) {
            return living;
        }
        boolean seeking = t == ARTS_DASH - 1 || t == ARTS_TURN || t == ARTS_HOP || t == ARTS_BLOWS[3] + 8;
        int before = cast.focus;
        cast.focus = -1;
        cast.juggled = false;
        LivingEntity next = seeking ? seek(player, cast) : null;
        if (next != null) {
            cast.focus = next.getId();
        }
        if (cast.focus != before) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Focus(player.getId(), cast.focus));
        }
        return next;
    }

    /** The foe the form is best aimed at: the nearest before the caster, else the nearest at all, close by. */
    @Nullable
    static LivingEntity seek(ServerPlayer player, Cast cast) {
        Vec3 forward = cast.facing.lengthSqr() > 0.0 ? cast.facing : flatLook(player);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(ARTS_SEEK, 4.0, ARTS_SEEK), entity -> foe(player, entity))) {
            Vec3 to = flat(target.position().subtract(player.position()));
            double distance = to.length();
            double ahead = distance > 1.0E-3 ? to.scale(1.0 / distance).dot(forward) : 1.0;
            if (distance > ARTS_SEEK || (ahead < 0.2 && distance > ARTS_NEAR * 0.6)) {
                continue;
            }
            // The nearer and the more before them the better
            double score = distance * (1.6 - ahead);
            if (score < bestScore) {
                bestScore = score;
                best = target;
            }
        }
        return best;
    }

    /** The foes close about the caster. */
    static List<LivingEntity> near(ServerLevel level, ServerPlayer player) {
        return level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(ARTS_NEAR, 3.0, ARTS_NEAR),
                entity -> foe(player, entity) && entity.distanceTo(player) <= ARTS_NEAR);
    }

    /** Whether the form may strike something: what lives, but not the caster, nor stands, nor the caster's pets. */
    static boolean foe(ServerPlayer player, Entity entity) {
        return entity != player && entity instanceof LivingEntity living && living.isAlive() && !entity.isSpectator()
                && !(entity instanceof ArmorStand)
                && !(entity instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwner() == player);
    }

    /** Draws something toward a point in the air, against its fall. */
    static void hold(LivingEntity target, Vec3 aim, double grip) {
        Vec3 to = aim.subtract(target.position());
        target.setDeltaMovement(to.scale(grip).add(0.0, 0.08, 0.0));
        target.fallDistance = 0.0F;
        target.hurtMarked = true;
    }

    /** The flat way from the caster to a target, or the given way when it stands right on them. */
    static Vec3 toward(Entity from, Entity to, Vec3 otherwise) {
        Vec3 way = flat(to.position().subtract(from.position()));
        return way.lengthSqr() > 0.09 ? way.normalize() : otherwise;
    }

    static Vec3 flat(Vec3 vector) {
        return new Vec3(vector.x, 0.0, vector.z);
    }

    /** One blow to one foe, remembered for the sheathing. */
    static boolean strike(ServerLevel level, ServerPlayer player, Cast cast, LivingEntity target, float power) {
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * power * flowPower(cast.flow);
        target.invulnerableTime = 0;
        Vec3 motion = target.getDeltaMovement();
        if (!target.hurt(player.damageSources().playerAttack(player), damage)) {
            return false;
        }
        if (cast.ability == Ability.COUNTER || cast.ability == Ability.THOUSAND_CUTS) {
            // These place their foes themselves: none of the blow's own knockback
            target.setDeltaMovement(motion);
            target.hurtMarked = true;
        }
        cast.marked.add(target.getId());
        long sheathe = switch (cast.ability) {
            case SWORD_ARTS -> ARTS_SHEATHE;
            case COUNTER -> Techniques.COUNTER_SHEATHE;
            case THOUSAND_CUTS -> Techniques.CUTS_SHEATHE;
            default -> -1;
        };
        if (sheathe >= 0 && cast.blow >= 0) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Mark(player.getId(), target.getId(),
                    cast.blow, level.getGameTime(), cast.start + sheathe));
        }
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 8, 0.3, 0.3, 0.3, 0.3);
        return true;
    }

    /**
     * Strikes every foe within reach before the caster, up to the given angle either side of their facing, and the
     * given focus wherever it is if it is within reach; returns those struck.
     */
    static List<LivingEntity> hitArc(ServerLevel level, ServerPlayer player, Cast cast, double reach,
                                             double halfAngle, float power, float knock, @Nullable LivingEntity focus) {
        List<LivingEntity> struck = new ArrayList<>();
        Vec3 forward = cast.facing;
        double cos = Math.cos(Math.toRadians(halfAngle));
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach),
                entity -> foe(player, entity))) {
            Vec3 to = target.position().subtract(player.position());
            Vec3 flat = flat(to);
            double distance = flat.length() - target.getBbWidth() * 0.5;
            if (distance > reach || Math.abs(to.y) > 3.5) {
                continue;
            }
            if (target != focus && halfAngle < 180.0 && flat.lengthSqr() > 1.0E-4 && flat.normalize().dot(forward) < cos) {
                continue;
            }
            if (strike(level, player, cast, target, power)) {
                if (knock > 0.0F) {
                    Vec3 away = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : forward;
                    target.knockback(knock, -away.x, -away.z);
                }
                struck.add(target);
            }
        }
        return struck;
    }

    /** Sweep marks round the player from one angle to another, in degrees from the way given, positive leftward. */
    static void sweepArc(ServerLevel level, ServerPlayer player, Vec3 forward, double radius, double from,
                                 double to, double rise) {
        float yaw = (float) Math.atan2(-forward.x, forward.z);
        int steps = (int) Math.max(3, Math.abs(to - from) / 30.0);
        for (int i = 0; i <= steps; i++) {
            double angle = Math.toRadians(Mth.lerp(i / (double) steps, from, to));
            double a = yaw + angle;
            Vec3 at = player.position().add(-Math.sin(a) * radius, 1.0 + rise, Math.cos(a) * radius);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // Ground Slam

    static void slam(ServerLevel level, ServerPlayer player, Cast cast, int t) {
        LivingEntity focus = cast.focus >= 0 && level.getEntity(cast.focus) instanceof LivingEntity living
                && living.isAlive() ? living : null;
        if (focus != null && t < SLAM_DIVE) {
            // Coming down where the focus is, wherever it goes
            cast.landing = focus.position();
            cast.facing = toward(player, focus, cast.facing);
        }
        player.fallDistance = 0.0F;
        Vec3 feet = player.position();
        if (t == 0) {
            // The foes about where they will land, lit up, marked for it
            for (LivingEntity target : around(level, player, cast.landing, SLAM_REACH + 1.0)) {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, SLAM_HIT + 10, 0, false, false));
            }
            sound(level, player, SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1.0F, 0.6F);
            push(player, Vec3.ZERO, 0.0);
        }
        if (t < SLAM_LEAP) {
            // The blade dragged back along the ground, the ground breaking under the stance
            Vec3 tip = feet.add(cast.facing.scale(-1.2)).add(-cast.facing.z * 0.6, 0.0, cast.facing.x * 0.6);
            BlockState ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.2, feet.z));
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), tip.x, tip.y + 0.1, tip.z, 4,
                        0.2, 0.05, 0.2, 0.05);
            }
            if (t == 3) {
                sound(level, player, SoundEvents.GRINDSTONE_USE, 0.7F, 0.6F);
            }
        }
        if (t == SLAM_LEAP) {
            push(player, Vec3.ZERO, 1.05);
            sound(level, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.5F);
            sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 0.35F, 1.8F);
            level.sendParticles(ParticleTypes.CLOUD, feet.x, feet.y + 0.1, feet.z, 20, 0.7, 0.05, 0.7, 0.08);
        }
        if (t > SLAM_LEAP && t < SLAM_DIVE) {
            // Through the air over the landing
            Vec3 to = flat(cast.landing.subtract(feet));
            Vec3 motion = player.getDeltaMovement();
            double up = t >= SLAM_HANG ? 0.02 : motion.y;
            player.setDeltaMovement(to.x * 0.16, up, to.z * 0.16);
            player.hurtMarked = true;
        }
        if (t >= SLAM_HANG && t < SLAM_DIVE + 1) {
            // At the top, the foes below lifted off their feet and drawn in under the caster
            for (LivingEntity target : around(level, player, cast.landing, SLAM_REACH + 1.0)) {
                Vec3 out = flat(target.position().subtract(cast.landing));
                out = out.lengthSqr() > 1.0E-4 ? out.normalize() : cast.facing;
                hold(target, cast.landing.add(out.scale(1.6 + target.getBbWidth() * 0.5)).add(0.0, 0.9, 0.0), 0.3);
            }
            if (t == SLAM_HANG) {
                sound(level, player, SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.8F, 0.6F);
            }
        }
        if (t == SLAM_DIVE) {
            Vec3 to = flat(cast.landing.subtract(feet));
            player.setDeltaMovement(to.x * 0.5, -2.8, to.z * 0.5);
            player.hurtMarked = true;
            sound(level, player, SoundEvents.TRIDENT_THROW.value(), 1.0F, 0.5F);
        }
        if (!cast.struck && t > SLAM_DIVE && (player.onGround() || t >= SLAM_DIVE + 6)) {
            cast.struck = true;
            cast.hitAt = t;
            impact(level, player, cast);
        }
        if (cast.struck && t == cast.hitAt + SLAM_AFTER) {
            aftershock(level, player, cast);
        }
        if (cast.struck && t == cast.hitAt + SLAM_WRENCH) {
            // The blade torn back out of the ground
            BlockState ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.2, feet.z));
            Vec3 tip = feet.add(cast.facing.scale(1.0));
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), tip.x, tip.y + 0.2, tip.z, 20,
                        0.2, 0.2, 0.2, 0.2);
            }
            sound(level, player, SoundEvents.GRAVEL_BREAK, 1.0F, 0.6F);
            sound(level, player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 0.7F);
        }
    }

    static void impact(ServerLevel level, ServerPlayer player, Cast cast) {
        Vec3 at = player.position();
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.2, at.z));
        for (LivingEntity target : around(level, player, at, SLAM_REACH)) {
            Vec3 to = flat(target.position().subtract(at));
            double distance = to.length();
            float falloff = (float) Math.max(0.35, 1.0 - distance / (SLAM_REACH + 1.0));
            if (strike(level, player, cast, target, 1.7F * falloff)) {
                // Thrown up off the ground, and out
                Vec3 away = distance > 1.0E-3 ? to.scale(1.0 / distance) : cast.facing;
                target.setDeltaMovement(away.scale(0.3 + 0.35 * falloff).add(0.0, 0.5 + 0.25 * falloff, 0.0));
                target.hurtMarked = true;
            }
        }
        ParticleOptions dust = ground.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int ring = 1; ring <= 6; ring++) {
            int points = ring * 10;
            for (int i = 0; i < points; i++) {
                double a = Mth.TWO_PI * i / points;
                level.sendParticles(dust, at.x + Math.cos(a) * ring, at.y + 0.1, at.z + Math.sin(a) * ring, 3, 0.2, 0.3,
                        0.2, 0.15);
            }
        }
        // Cracks running out along the ground
        for (int ray = 0; ray < 10; ray++) {
            double a = Mth.TWO_PI * ray / 10 + level.random.nextDouble() * 0.4;
            for (double r = 1.0; r < SLAM_REACH + 1.5; r += 0.5) {
                double bend = Math.sin(r * 1.7 + ray) * 0.15;
                level.sendParticles(dust, at.x + Math.cos(a + bend) * r, at.y + 0.05, at.z + Math.sin(a + bend) * r, 2,
                        0.05, 0.05, 0.05, 0.02);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 2, 0.6, 0.1, 0.6, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 16, 2.5, 0.1, 2.5, 0.1);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.5, at.z, 30, 1.5, 0.3, 1.5, 0.5);
        sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.9F);
        sound(level, player, SoundEvents.ANVIL_LAND, 1.0F, 0.5F);
        sound(level, player, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.6F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Impact(player.getId(), at.x, at.y, at.z, level.getGameTime(), (float) SLAM_REACH, true));
    }

    /** The ground erupting a second time, further out, and those still in the air brought down hard. */
    static void aftershock(ServerLevel level, ServerPlayer player, Cast cast) {
        Vec3 at = player.position();
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.2, at.z));
        ParticleOptions dust = ground.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, ground);
        // Reaching up to those thrown high by the landing
        for (LivingEntity target : around(level, player, at, SLAM_AFTER_REACH, 10.0)) {
            boolean aloft = !target.onGround();
            if (strike(level, player, cast, target, aloft ? 1.1F : 0.6F)) {
                Vec3 away = flat(target.position().subtract(at));
                away = away.lengthSqr() > 1.0E-4 ? away.normalize() : cast.facing;
                target.setDeltaMovement(aloft ? new Vec3(away.x * 0.2, -1.6, away.z * 0.2)
                        : away.scale(0.5).add(0.0, 0.45, 0.0));
                target.hurtMarked = true;
            }
        }
        for (double radius : new double[]{4.5, SLAM_AFTER_REACH - 1.0}) {
            int points = (int) (radius * 5);
            for (int i = 0; i < points; i++) {
                double a = Mth.TWO_PI * i / points;
                double x = at.x + Math.cos(a) * radius;
                double z = at.z + Math.sin(a) * radius;
                // Columns of broken ground thrown up
                level.sendParticles(dust, x, at.y + 0.1, z, 8, 0.15, 0.6, 0.15, 0.3);
            }
        }
        sound(level, player, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.6F);
        sound(level, player, SoundEvents.ANVIL_LAND, 0.6F, 0.35F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Impact(player.getId(), at.x, at.y, at.z, level.getGameTime(), (float) SLAM_AFTER_REACH, false));
    }

    /** The foes about a point, within the given distance of it across the ground. */
    static List<LivingEntity> around(ServerLevel level, ServerPlayer player, Vec3 at, double reach) {
        return around(level, player, at, reach, 4.0);
    }

    /** The foes about a point, within the given distance of it across the ground and the given height above or below. */
    static List<LivingEntity> around(ServerLevel level, ServerPlayer player, Vec3 at, double reach,
                                             double height) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, height, reach),
                entity -> foe(player, entity) && flat(entity.position().subtract(at)).length() <= reach);
    }

    // Blade Bending

    static void bending(ServerLevel level, ServerPlayer player, Cast cast, int t) {
        LivingEntity target = cast.focus >= 0 && level.getEntity(cast.focus) instanceof LivingEntity living
                && living.isAlive() ? living : null;
        if (t == 0) {
            sound(level, player, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8F, 1.4F);
            sound(level, player, SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, 0.7F);
        }
        if (t == BENDING_PUSH && target != null) {
            // The palm's blow: the foe struck back, and those close by it, to be caged where they land
            Vec3 from = player.position();
            Vec3 way = toward(player, target, cast.facing);
            for (LivingEntity struck : around(level, player, target.position(), 2.5)) {
                Vec3 off = flat(struck.position().subtract(from));
                Vec3 away = struck == target || off.lengthSqr() < 1.0E-4 ? way : off.normalize();
                double strength = struck == target ? 1.25 : 0.8;
                if (struck.getMaxHealth() > BladeStorm.BOSS) {
                    strength *= 0.3;
                }
                struck.setDeltaMovement(away.scale(strength).add(0.0, 0.32, 0.0));
                struck.hurtMarked = true;
            }
            Vec3 hand = player.getEyePosition().add(way.scale(0.8)).add(0.0, -0.3, 0.0);
            for (int i = 0; i < 12; i++) {
                Vec3 at = hand.lerp(target.position().add(0.0, target.getBbHeight() * 0.5, 0.0), i / 12.0);
                level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.02);
            }
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 1, 0.0,
                    0.0, 0.0, 0.0);
            sound(level, player, SoundEvents.WIND_CHARGE_BURST.value(), 1.0F, 0.8F);
            sound(level, target, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.6F);
        }
        if (t == BENDING_CALL && target != null) {
            level.addFreshEntity(new BladeStorm(level, player, target, player.getMainHandItem().copyWithCount(1)));
        }
        if (t == BENDING_BURST - 8) {
            // The fist closing
            sound(level, player, SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.0F, 0.6F);
        }
    }

    // Shared

    static Vec3 flatLook(Entity entity) {
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    static void push(ServerPlayer player, Vec3 along, double up) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * 0.3 + along.x, up != 0.0 ? up : motion.y, motion.z * 0.3 + along.z);
        player.hurtMarked = true;
    }

    static void sound(ServerLevel level, Entity at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    public record Request(int ability) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(id("ability_cast"));
        static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
                Request::ability, Request::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Casting(int entity, int ability, long start, int focus) implements CustomPacketPayload {
        static final Type<Casting> TYPE = new Type<>(id("ability_casting"));
        static final StreamCodec<ByteBuf, Casting> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
                Casting::entity, ByteBufCodecs.VAR_INT, Casting::ability, ByteBufCodecs.VAR_LONG, Casting::start,
                ByteBufCodecs.VAR_INT, Casting::focus, Casting::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Sword Arts: a cut left on a foe, by which blow and when, glowing on it till the caster's blade is sheathed at the
     * given time.
     */
    public record Mark(int caster, int target, int blow, long time, long sheathe) implements CustomPacketPayload {
        static final Type<Mark> TYPE = new Type<>(id("ability_mark"));
        static final StreamCodec<ByteBuf, Mark> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Mark::caster,
                ByteBufCodecs.VAR_INT, Mark::target, ByteBufCodecs.VAR_INT, Mark::blow, ByteBufCodecs.VAR_LONG,
                Mark::time, ByteBufCodecs.VAR_LONG, Mark::sheathe, Mark::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Sword Arts: a new foe for the form, its last one fallen. */
    public record Focus(int entity, int target) implements CustomPacketPayload {
        static final Type<Focus> TYPE = new Type<>(id("ability_focus"));
        static final StreamCodec<ByteBuf, Focus> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Focus::entity,
                ByteBufCodecs.VAR_INT, Focus::target, Focus::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Blade Flow: its caster's Flow, and the ticks left till it runs out. */
    public record Flow(int count, long until) implements CustomPacketPayload {
        static final Type<Flow> TYPE = new Type<>(id("ability_flow"));
        static final StreamCodec<ByteBuf, Flow> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Flow::count,
                ByteBufCodecs.VAR_LONG, Flow::until, Flow::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** How many ticks till an ability can be cast again. */
    public record Cooldown(int ability, long readyAt) implements CustomPacketPayload {
        static final Type<Cooldown> TYPE = new Type<>(id("ability_cooldown"));
        static final StreamCodec<ByteBuf, Cooldown> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
                Cooldown::ability, ByteBufCodecs.VAR_LONG, Cooldown::readyAt, Cooldown::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Where and when a blow struck the ground, for its shockwave ring and the shake of the ground: how far the ring
     * rolls, and whether it was the blow itself or an aftershock of it.
     */
    public record Impact(int entity, double x, double y, double z, long time, float reach, boolean main)
            implements CustomPacketPayload {
        static final Type<Impact> TYPE = new Type<>(id("ability_impact"));
        static final StreamCodec<ByteBuf, Impact> CODEC = StreamCodec.of((buffer, impact) -> {
            ByteBufCodecs.VAR_INT.encode(buffer, impact.entity());
            buffer.writeDouble(impact.x());
            buffer.writeDouble(impact.y());
            buffer.writeDouble(impact.z());
            ByteBufCodecs.VAR_LONG.encode(buffer, impact.time());
            buffer.writeFloat(impact.reach());
            buffer.writeBoolean(impact.main());
        }, buffer -> new Impact(ByteBufCodecs.VAR_INT.decode(buffer), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), ByteBufCodecs.VAR_LONG.decode(buffer), buffer.readFloat(), buffer.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, path);
    }
}
