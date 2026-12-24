package com.example.marblefadegolem.skills;

import com.example.marblefadegolem.MarbleFadeGolem;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

/** What each skill does for whoever has it. */
public final class SkillEffects {
    /** Light at or below this counts as the dark. */
    private static final int DARK = 6;

    /** A skill that changes one of the player's attributes for as long as they have it. */
    private record Boost(Skill skill, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "skill_" + this.skill.id() + "_"
                    + this.attribute.unwrapKey().map(key -> key.location().getPath()).orElse("attribute"));
        }
    }

    private static final List<Boost> BOOSTS = List.of(
            new Boost(Skills.FLEET_FOOT, Attributes.MOVEMENT_SPEED, 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            new Boost(Skills.SPRING_STEP, Attributes.JUMP_STRENGTH, 0.1, AttributeModifier.Operation.ADD_VALUE),
            new Boost(Skills.FEATHER_FALL, Attributes.SAFE_FALL_DISTANCE, 4.0, AttributeModifier.Operation.ADD_VALUE),
            new Boost(Skills.FEATHER_FALL, Attributes.FALL_DAMAGE_MULTIPLIER, -0.5,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
            new Boost(Skills.WINDRUNNER, Attributes.MOVEMENT_SPEED, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            new Boost(Skills.WINDRUNNER, Attributes.STEP_HEIGHT, 0.5, AttributeModifier.Operation.ADD_VALUE));

    /** Night Stalker's speed, on only while its owner stands in the dark. */
    private static final ResourceLocation STALKING = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
            "skill_dark_stalker_speed");

    private SkillEffects() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(SkillEffects::tick);
        NeoForge.EVENT_BUS.addListener(SkillEffects::damage);
        NeoForge.EVENT_BUS.addListener(SkillEffects::experience);
    }

    /** Puts on the attribute changes of the skills the player has, and takes off any they do not. */
    public static void refresh(ServerPlayer player) {
        for (Boost boost : BOOSTS) {
            AttributeInstance instance = player.getAttribute(boost.attribute());
            if (instance == null) {
                continue;
            }
            boolean has = Skills.has(player, boost.skill());
            boolean on = instance.hasModifier(boost.id());
            if (has && !on) {
                instance.addTransientModifier(new AttributeModifier(boost.id(), boost.amount(), boost.operation()));
            } else if (!has && on) {
                instance.removeModifier(boost.id());
            }
        }
    }

    private static boolean inDark(Player player) {
        return player.level().getMaxLocalRawBrightness(player.blockPosition()) <= DARK;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        // Attribute changes do not outlive death or a trip between worlds: put back any that went
        refresh(player);
        boolean dark = inDark(player);
        if (dark && Skills.has(player, Skills.SHADOW_SIGHT)) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, true));
        }
        if (dark && player.isShiftKeyDown() && Skills.has(player, Skills.SHADOW_VEIL)) {
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, true, false, true));
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean stalking = dark && Skills.has(player, Skills.NIGHT_STALKER);
            if (stalking && !speed.hasModifier(STALKING)) {
                speed.addTransientModifier(new AttributeModifier(STALKING, 0.2,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            } else if (!stalking && speed.hasModifier(STALKING)) {
                speed.removeModifier(STALKING);
            }
        }
        if (player.tickCount % 200 == 0 && Skills.has(player, Skills.MENDING_AURA)
                && player.getHealth() < player.getMaxHealth()) {
            player.heal(1.0F);
        }
    }

    private static void damage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        LivingEntity target = event.getEntity();
        // Struck: magic softened
        if (target instanceof ServerPlayer hurt && isMagic(source)) {
            float keep = 1.0F;
            if (Skills.has(hurt, Skills.ARCANE_WARD)) {
                keep -= 0.25F;
            }
            if (Skills.has(hurt, Skills.ARCHMAGE)) {
                keep -= 0.25F;
            }
            event.setAmount(event.getAmount() * keep);
        }
        if (!(source.getEntity() instanceof ServerPlayer player) || target == player) {
            return;
        }
        if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            float more = 1.0F;
            if (Skills.has(player, Skills.STEADY_AIM)) {
                more += 0.15F;
            }
            if (Skills.has(player, Skills.DEADEYE)) {
                more += 0.3F;
            }
            event.setAmount(event.getAmount() * more);
            if (Skills.has(player, Skills.HUNTERS_MARK)) {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0), player);
            }
            if (arrow instanceof Arrow && arrow.pickup == AbstractArrow.Pickup.ALLOWED
                    && Skills.has(player, Skills.QUIVER_SAVER) && player.getRandom().nextFloat() < 0.3F) {
                player.getInventory().add(new ItemStack(Items.ARROW));
            }
        } else if (source.getDirectEntity() == player) {
            float more = 1.0F;
            if (Skills.has(player, Skills.UMBRAL_STRIKE) && inDark(player)) {
                more += 0.3F;
            }
            event.setAmount(event.getAmount() * more);
        }
    }

    private static boolean isMagic(DamageSource source) {
        return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO);
    }

    private static void experience(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0 || event.getEntity().level().isClientSide) {
            return;
        }
        float more = 1.0F;
        if (Skills.has(event.getEntity(), Skills.ARCANE_WISDOM)) {
            more += 0.2F;
        }
        if (Skills.has(event.getEntity(), Skills.ARCHMAGE)) {
            more += 0.3F;
        }
        if (more > 1.0F) {
            event.setAmount(Math.round(event.getAmount() * more));
        }
    }
}
