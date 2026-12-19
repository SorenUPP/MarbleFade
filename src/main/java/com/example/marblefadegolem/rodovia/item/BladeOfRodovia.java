package com.example.marblefadegolem.rodovia.item;

import net.minecraft.world.entity.Entity;
import com.example.marblefadegolem.shared.entity.RelicDrop;
import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.rodovia.entity.SeraphSpear;
import com.example.marblefadegolem.rodovia.registry.RodoviaRegistry;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Her own feather, made a sword. Its light side: held up with the use button, it calls her spears behind the bearer,
 * which fly at what stands in front, stunning and lifting it. Its dark side: the third blow on the same foe bleeds.
 */
public class BladeOfRodovia extends SwordItem {
    /** How long the use button is held before the spears come, and how long before they can come again. */
    public static final int CHARGE = 20;
    public static final int COOLDOWN = 300;
    private static final int SPEARS = 5;
    private static final double REACH = 24.0;
    /** How far off the way the bearer looks something may be and still count as in front, as a cosine. */
    private static final double IN_FRONT = Math.cos(Math.toRadians(45.0));
    /** Blows further apart than this do not add up. */
    private static final int FORGET = 100;
    private static final int BLEED_TICKS = 120;
    private static final String HITS = MarbleFadeGolem.MODID + ":blade_hits";

    public BladeOfRodovia(Properties properties) {
        super(Tiers.NETHERITE, properties.attributes(SwordItem.createAttributes(Tiers.NETHERITE, 5, -2.4F)));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide) {
            countBlow(target, attacker);
        }
        return true;
    }

    private void countBlow(LivingEntity target, LivingEntity attacker) {
        CompoundTag all = target.getPersistentData().getCompound(HITS);
        CompoundTag mine = all.getCompound(attacker.getStringUUID());
        long now = target.level().getGameTime();
        int blows = now - mine.getLong("At") > FORGET ? 1 : mine.getInt("Count") + 1;
        if (blows >= 3) {
            blows = 0;
            target.addEffect(new MobEffectInstance(RodoviaRegistry.BLEEDING, BLEED_TICKS), attacker);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.TRIDENT_RIPTIDE_1.value(),
                    SoundSource.PLAYERS, 0.8F, 1.6F);
        }
        mine.putInt("Count", blows);
        mine.putLong("At", now);
        all.put(attacker.getStringUUID(), mine);
        target.getPersistentData().put(HITS, all);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int held = this.getUseDuration(stack, user) - remaining;
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (held < CHARGE) {
            server.sendParticles(ParticleTypes.END_ROD, user.getX(), user.getY(1.1), user.getZ(), 2, 0.6, 0.4, 0.6, 0.0);
            return;
        }
        if (held == CHARGE) {
            boolean thrown = volley(server, user);
            if (user instanceof Player player) {
                if (thrown) {
                    player.getCooldowns().addCooldown(this, COOLDOWN);
                } else {
                    player.displayClientMessage(Component.translatable("message.marblefadegolem.no_foe"), true);
                }
            }
            user.stopUsingItem();
        }
    }

    /** Spears take shape behind the bearer and set off after what is in front. False if nothing is there. */
    public static boolean volley(ServerLevel level, LivingEntity user) {
        Vec3 eye = user.getEyePosition();
        Vec3 look = user.getLookAngle();
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(REACH), foe -> {
            Vec3 to = foe.getBoundingBox().getCenter().subtract(eye);
            return foe.isAlive() && foe.isPickable() && !SeraphSpear.isFriend(user, foe) && to.length() <= REACH
                    && to.normalize().dot(look) >= IN_FRONT && user.hasLineOfSight(foe);
        });
        if (foes.isEmpty()) {
            return false;
        }
        // Monsters first, and if there are any, animals and villagers are left be
        if (foes.stream().anyMatch(foe -> foe instanceof Enemy)) {
            foes.removeIf(foe -> !(foe instanceof Enemy));
        }
        foes.sort(Comparator.comparingDouble(foe -> foe.distanceToSqr(user)));
        Vec3 ahead = Vec3.directionFromRotation(0.0F, user.getYRot());
        Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
        for (int i = 0; i < SPEARS; i++) {
            double aside = i - (SPEARS - 1) / 2.0;
            Vec3 at = eye.add(ahead.scale(-1.6)).add(right.scale(aside * 0.9)).add(0.0, 1.3 - Math.abs(aside) * 0.3, 0.0);
            // Not inside a wall at the bearer's back
            HitResult wall = level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
            if (wall.getType() != HitResult.Type.MISS) {
                at = eye.add(wall.getLocation().subtract(eye).scale(0.7));
            }
            LivingEntity foe = foes.get(i % foes.size());
            Vec3 facing = foe.getBoundingBox().getCenter().subtract(at).normalize().add(0.0, 0.25, 0.0);
            level.addFreshEntity(SeraphSpear.fromBlade(user, at, facing, foe, 10 + 3 * i, level));
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 12, 0.1, 0.1, 0.1, 0.05);
        }
        level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 1.8F);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.marblefadegolem.blade_of_rodovia.light").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.marblefadegolem.blade_of_rodovia.dark").withStyle(ChatFormatting.DARK_RED));
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return true;
    }

    /** Dropped, it falls as a thing with weight. */
    @Override
    public Entity createEntity(Level level, Entity location, ItemStack stack) {
        return RelicDrop.from(level, location);
    }
}
