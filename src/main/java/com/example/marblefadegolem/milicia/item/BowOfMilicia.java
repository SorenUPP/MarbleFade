package com.example.marblefadegolem.milicia.item;

import com.example.marblefadegolem.milicia.Homing;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import javax.annotation.Nullable;
import java.util.List;

/** A bow that locks onto whatever its holder aims at, and whose every arrow flies to it. */
public class BowOfMilicia extends BowItem {
    public BowOfMilicia(Properties properties) {
        super(properties);
    }

    @Override
    protected void shootProjectile(LivingEntity shooter, Projectile projectile, int index, float velocity,
                                   float inaccuracy, float angle, @Nullable LivingEntity target) {
        super.shootProjectile(shooter, projectile, index, velocity, inaccuracy, angle, target);
        if (shooter.level().isClientSide) {
            return;
        }
        Entity lock = Homing.find(shooter);
        if (lock != null) {
            Homing.track(projectile, lock);
            shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6F, 2.0F);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.marblefadegolem.bow_of_milicia.lock").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.marblefadegolem.bow_of_milicia.use").withStyle(ChatFormatting.GRAY));
    }
}
