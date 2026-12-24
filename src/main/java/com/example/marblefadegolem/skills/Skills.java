package com.example.marblefadegolem.skills;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The skill tree: every skill there is, which a player has unlocked, kept with them through death, and the unlocking
 * of a new one, paid for in experience levels once the skill it grows from is theirs.
 */
public final class Skills {
    private static final Map<String, Skill> ALL = new LinkedHashMap<>();

    // Sword mastery: abilities, each cast with a sword in hand
    public static final Skill SWORD_ARTS = add(new Skill("sword_arts", Branch.SWORD, "Sword Arts",
            "A full sword form on the nearest foe: dash through it, cut it up into the air, spin, leap after it and "
                    + "cleave it into the ground. Every cut left on a foe opens again as you sheathe.", 20,
            null, 1, 0, Items.IRON_SWORD, 0));
    public static final Skill GROUND_SLAM = add(new Skill("sword_slam", Branch.SWORD, "Ground Slam",
            "Both hands on the hilt: leap high over your foes, drag them in under you and drive the blade into the "
                    + "ground among them. The ground erupts a second time, slamming down anything still in the air.",
            25, "sword_arts", 0, 1, Items.ANVIL, 1));
    public static final Skill RETURNING_BLADE = add(new Skill("sword_return", Branch.SWORD, "Returning Blade",
            "Hurl a spinning copy of your sword at a foe. It cuts through everything in its path, grinds in place, "
                    + "then flies back to your hand, dragging lighter foes back along with it.",
            25, "sword_arts", 1, 1, Items.TRIDENT, 3));
    public static final Skill RIPOSTE = add(new Skill("sword_riposte", Branch.SWORD, "Riposte",
            "Take a guard stance. The first blow that comes is turned aside: you vanish behind the attacker, cut it "
                    + "apart, throw it up and strike it back down.",
            25, "sword_arts", 2, 1, Items.SHIELD, 4));
    public static final Skill BLADE_FLOW = add(new Skill("sword_flow", Branch.SWORD, "Blade Flow",
            "Chain different sword abilities within 4 seconds of each other to build Flow, up to 5. Each step adds "
                    + "10% damage and cuts the next cooldown by 8%. At full Flow every other cooldown drops by 3 "
                    + "seconds.",
            30, "sword_slam", 0, 2, Items.BLAZE_POWDER));
    public static final Skill BLADE_BENDING = add(new Skill("sword_bending", Branch.SWORD, "Blade Bending",
            "Strike the foe you look at back with your palm and cage it in falling blades. Rings of blades close "
                    + "in on it, then plunge in and burst, the shards flying on into every foe near.", 30,
            "sword_return", 1, 2, Items.NETHERITE_SWORD, 2));
    public static final Skill THOUSAND_CUTS = add(new Skill("sword_cuts", Branch.SWORD, "Thousand Cuts",
            "Time all but stops for the foes around you. Flash from one to the next, eight cuts in a breath, then "
                    + "sheathe your blade and every cut bursts open at once.", 30,
            "sword_riposte", 2, 2, Items.ECHO_SHARD, 6));

    // Movement
    public static final Skill FLEET_FOOT = add(new Skill("move_fleet", Branch.MOVEMENT, "Fleet Foot",
            "+10% movement speed.", 5, null, 1, 0, Items.LEATHER_BOOTS));
    public static final Skill SPRING_STEP = add(new Skill("move_spring", Branch.MOVEMENT, "Spring Step",
            "Jump about a block higher.", 10, "move_fleet", 0, 1, Items.RABBIT_FOOT));
    public static final Skill FEATHER_FALL = add(new Skill("move_feather", Branch.MOVEMENT, "Feather Fall",
            "Fall 4 blocks further unhurt, and take half the damage of a fall.", 10, "move_fleet", 2, 1,
            Items.FEATHER));
    public static final Skill WINDRUNNER = add(new Skill("move_wind", Branch.MOVEMENT, "Windrunner",
            "+15% more movement speed, and step up full blocks.", 20, "move_spring", 0, 2, Items.PHANTOM_MEMBRANE));

    // Archery
    public static final Skill STEADY_AIM = add(new Skill("arch_steady", Branch.ARCHERY, "Steady Aim",
            "Your arrows deal 15% more damage.", 5, null, 1, 0, Items.ARROW));
    public static final Skill HUNTERS_MARK = add(new Skill("arch_mark", Branch.ARCHERY, "Hunter's Mark",
            "What your arrows strike glows for 5 seconds.", 10, "arch_steady", 0, 1, Items.SPECTRAL_ARROW));
    public static final Skill QUIVER_SAVER = add(new Skill("arch_quiver", Branch.ARCHERY, "Quiver Saver",
            "Arrows that strike have a 30% chance to come back to you.", 10, "arch_steady", 2, 1, Items.FLINT));
    public static final Skill DEADEYE = add(new Skill("arch_deadeye", Branch.ARCHERY, "Deadeye",
            "Your arrows deal 30% more damage on top.", 20, "arch_mark", 0, 2, Items.CROSSBOW));

    // Magic
    public static final Skill ARCANE_WISDOM = add(new Skill("magic_wisdom", Branch.MAGIC, "Arcane Wisdom",
            "Gain 20% more experience.", 5, null, 1, 0, Items.EXPERIENCE_BOTTLE));
    public static final Skill ARCANE_WARD = add(new Skill("magic_ward", Branch.MAGIC, "Arcane Ward",
            "Take 25% less damage from magic.", 10, "magic_wisdom", 0, 1, Items.AMETHYST_SHARD));
    public static final Skill MENDING_AURA = add(new Skill("magic_mending", Branch.MAGIC, "Mending Aura",
            "Slowly heal: half a heart every 10 seconds.", 10, "magic_wisdom", 2, 1, Items.GLISTERING_MELON_SLICE));
    public static final Skill ARCHMAGE = add(new Skill("magic_archmage", Branch.MAGIC, "Archmage",
            "Gain 30% more experience on top, and take a further 25% less magic damage.", 20, "magic_ward", 0, 2,
            Items.NETHER_STAR));

    // Darkness bending
    public static final Skill SHADOW_SIGHT = add(new Skill("dark_sight", Branch.DARKNESS, "Shadow Sight",
            "See in the dark while standing in it.", 5, null, 1, 0, Items.ENDER_EYE));
    public static final Skill SHADOW_VEIL = add(new Skill("dark_veil", Branch.DARKNESS, "Shadow Veil",
            "Turn invisible while sneaking in the dark.", 10, "dark_sight", 0, 1, Items.BLACK_DYE));
    public static final Skill UMBRAL_STRIKE = add(new Skill("dark_strike", Branch.DARKNESS, "Umbral Strike",
            "Melee blows struck in the dark deal 30% more damage.", 10, "dark_sight", 2, 1, Items.WITHER_ROSE));
    public static final Skill NIGHT_STALKER = add(new Skill("dark_stalker", Branch.DARKNESS, "Night Stalker",
            "Move 20% faster in the dark.", 20, "dark_strike", 2, 2, Items.SCULK));

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MarbleFadeGolem.MODID);
    /** The ids of the skills a player has unlocked, kept with them when they die. */
    public static final Supplier<AttachmentType<List<String>>> UNLOCKED = ATTACHMENTS.register("skills",
            () -> AttachmentType.<List<String>>builder(() -> new ArrayList<>())
                    .serialize(Codec.STRING.listOf()).copyOnDeath().build());

    /** On the client: the skills its own player has, as the server last told it. */
    private static List<String> known = List.of();

    private Skills() {
    }

    private static Skill add(Skill skill) {
        ALL.put(skill.id(), skill);
        return skill;
    }

    public static List<Skill> all() {
        return List.copyOf(ALL.values());
    }

    @Nullable
    public static Skill get(String id) {
        return ALL.get(id);
    }

    /** Whether the player has the skill: on the client, only its own player is known. */
    public static boolean has(Player player, Skill skill) {
        List<String> owned = player.level().isClientSide ? known : player.getData(UNLOCKED);
        return owned.contains(skill.id());
    }

    /** The skills its own player has, on the client. */
    public static List<String> known() {
        return Collections.unmodifiableList(known);
    }

    /** Whether the skill can be unlocked now: not had yet, and the skill it grows from had. */
    public static boolean open(Player player, Skill skill) {
        if (has(player, skill)) {
            return false;
        }
        Skill parent = skill.parent() == null ? null : get(skill.parent());
        return parent == null || has(player, parent);
    }

    /** Whether the player can pay for it: creative players unlock for free. */
    public static boolean affords(Player player, Skill skill) {
        return player.getAbilities().instabuild || player.experienceLevel >= skill.cost();
    }

    private static void unlock(ServerPlayer player, String id) {
        Skill skill = get(id);
        if (skill == null || !open(player, skill) || !affords(player, skill)) {
            return;
        }
        if (!player.getAbilities().instabuild) {
            player.giveExperienceLevels(-skill.cost());
        }
        List<String> owned = new ArrayList<>(player.getData(UNLOCKED));
        owned.add(skill.id());
        player.setData(UNLOCKED, owned);
        SkillEffects.refresh(player);
        sync(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP,
                SoundSource.PLAYERS, 0.8F, 1.3F);
    }

    /** Tells the player's client which skills it has. */
    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new Known(List.copyOf(player.getData(UNLOCKED))));
    }

    /** Asks the server to unlock a skill. */
    public static void request(Skill skill) {
        PacketDistributor.sendToServer(new Unlock(skill.id()));
    }

    public record Unlock(String id) implements CustomPacketPayload {
        static final Type<Unlock> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
                "skill_unlock"));
        static final StreamCodec<ByteBuf, Unlock> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Unlock::id,
                Unlock::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Known(List<String> ids) implements CustomPacketPayload {
        static final Type<Known> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
                "skills_known"));
        static final StreamCodec<ByteBuf, Known> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Known::ids, Known::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar network = event.registrar("1");
            network.playToServer(Unlock.TYPE, Unlock.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    unlock(player, payload.id());
                }
            });
            network.playToClient(Known.TYPE, Known.CODEC, (payload, context) -> known = List.copyOf(payload.ids()));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                sync(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                sync(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                sync(player);
            }
        });
        SkillEffects.register();
        com.example.marblefadegolem.skills.ability.Abilities.register(modEventBus);
    }
}
