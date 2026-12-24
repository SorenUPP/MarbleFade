package com.example.marblefadegolem.devarrow;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import javax.annotation.Nullable;

/** A black arrow for testing: whatever it strikes takes {@link #DAMAGE}, however fast it flew. */
public class DevArrow extends AbstractArrow {
    public static final int DAMAGE = 99999;

    public DevArrow(EntityType<? extends DevArrow> type, Level level) {
        super(type, level);
    }

    public DevArrow(Level level, LivingEntity owner, ItemStack pickup, @Nullable ItemStack weapon) {
        super(DevArrowRegistry.DEV_ARROW_ENTITY.get(), owner, level, pickup, weapon);
    }

    public DevArrow(Level level, double x, double y, double z, ItemStack pickup, @Nullable ItemStack weapon) {
        super(DevArrowRegistry.DEV_ARROW_ENTITY.get(), x, y, z, level, pickup, weapon);
    }

    /** The game multiplies base damage by speed and rounds up, so the base is set to land on exactly the damage. */
    @Override
    protected void onHitEntity(EntityHitResult result) {
        float speed = (float) this.getDeltaMovement().length();
        this.setBaseDamage((DAMAGE - 0.5) / Math.max(speed, 1.0E-4F));
        this.setCritArrow(false);
        super.onHitEntity(result);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(DevArrowRegistry.DEV_ARROW.get());
    }
}
