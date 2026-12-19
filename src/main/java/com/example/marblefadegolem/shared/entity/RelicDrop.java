package com.example.marblefadegolem.shared.entity;

import com.example.marblefadegolem.rodovia.item.BladeOfRodovia;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One of this mod's weapons lying in the world: thrown, it tumbles; landing, it rings, bounces and comes to rest.
 * In every other way it is an ordinary dropped item.
 */
public class RelicDrop extends ItemEntity {
    /** Falling no faster than this, it simply lands. */
    private static final double BOUNCES_ABOVE = 0.22;
    /** How high what was not thrown by anyone, a boss's spoils above all, is tossed. */
    private static final double TOSS = 0.5;

    /** The client's picture of it: how far it has turned over, and how far it has settled from that into its rest. */
    public float spin, spinBefore, settled, settledBefore;

    public RelicDrop(EntityType<? extends RelicDrop> type, Level level) {
        super(type, level);
    }

    /** Takes the place of a plain dropped item, with everything it had. */
    public static RelicDrop from(Level level, Entity plain) {
        RelicDrop drop = new RelicDrop(ModRegistries.RELIC_DROP.get(), level);
        CompoundTag tag = plain.saveWithoutId(new CompoundTag());
        tag.remove("UUID");
        drop.load(tag);
        Vec3 motion = plain.getDeltaMovement();
        boolean thrown = plain instanceof ItemEntity item && item.getOwner() != null;
        drop.setDeltaMovement(thrown ? motion : new Vec3(motion.x, Math.max(motion.y, TOSS), motion.z));
        return drop;
    }

    /**
     * The game flies a copy of a picked up item to whoever took it, and its own would be a plain dropped item of
     * this type, which the renderer for this type cannot draw.
     */
    @Override
    public ItemEntity copy() {
        RelicDrop copy = new RelicDrop(ModRegistries.RELIC_DROP.get(), this.level());
        copy.setItem(this.getItem().copy());
        copy.copyPosition(this);
        copy.tickCount = this.tickCount;
        copy.spin = copy.spinBefore = this.spin;
        copy.settled = copy.settledBefore = this.settled;
        return copy;
    }

    private boolean isBlade() {
        return this.getItem().getItem() instanceof BladeOfRodovia;
    }

    @Override
    public void tick() {
        Vec3 before = this.getDeltaMovement();
        boolean wasDown = this.onGround();
        super.tick();
        if (this.isRemoved()) {
            return;
        }
        if (!wasDown && this.onGround() && before.y < -BOUNCES_ABOVE) {
            this.setDeltaMovement(before.x * 0.6, -before.y * 0.42, before.z * 0.6);
            this.setOnGround(false);
            this.hasImpulse = true;
            this.landed((float) Math.min(1.0, -before.y));
        }
        if (this.level().isClientSide) {
            this.spinBefore = this.spin;
            this.settledBefore = this.settled;
            if (this.onGround() || this.isInWater() || this.isInLava()) {
                this.settled = Math.min(1.0F, this.settled + 0.16F);
            } else {
                this.spin += this.isBlade() ? 31.0F : 19.0F;
                this.settled = 0.0F;
            }
        }
    }

    private void landed(float force) {
        boolean blade = this.isBlade();
        if (!this.level().isClientSide) {
            SoundEvent sound = blade ? SoundEvents.TRIDENT_HIT_GROUND : SoundEvents.ARMOR_EQUIP_NETHERITE.value();
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL,
                    0.4F + force, blade ? 1.3F : 0.7F);
            return;
        }
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24;
            this.level().addParticle(blade ? ParticleTypes.END_ROD : ParticleTypes.FLAME, this.getX(), this.getY() + 0.1,
                    this.getZ(), Math.cos(angle) * 0.14 * force, 0.04, Math.sin(angle) * 0.14 * force);
        }
    }
}
