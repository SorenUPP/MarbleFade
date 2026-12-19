package com.example.marblefadegolem.spiderqueen.entity;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.spiderqueen.registry.SpiderQueenRegistry;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The web round someone who has been hit. While it lasts they can neither walk nor jump; they can still fight.
 * No block is placed: the hold is on the one wrapped, and comes off with the web.
 */
public class WebWrap extends Entity {
    public static final int DURATION = 60;
    private static final ResourceLocation HOLD =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "webbed");
    private static final List<Holder<Attribute>> HELD = List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH);
    private static final EntityDataAccessor<Integer> DATA_VICTIM =
            SynchedEntityData.defineId(WebWrap.class, EntityDataSerializers.INT);

    public WebWrap(EntityType<? extends WebWrap> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Wraps them, or starts the time over if they are wrapped already. */
    static void wrap(LivingEntity victim) {
        Level level = victim.level();
        for (WebWrap old : level.getEntitiesOfClass(WebWrap.class, victim.getBoundingBox().inflate(2.0),
                web -> web.victim() == victim)) {
            old.discard();
        }
        WebWrap web = new WebWrap(SpiderQueenRegistry.WEB_WRAP.get(), level);
        web.entityData.set(DATA_VICTIM, victim.getId());
        web.setPos(victim.position());
        level.addFreshEntity(web);
        for (Holder<Attribute> held : HELD) {
            AttributeInstance attribute = victim.getAttribute(held);
            if (attribute != null) {
                // Not saved with them, so nothing can leave them stuck for good
                attribute.addOrUpdateTransientModifier(
                        new AttributeModifier(HOLD, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        victim.setDeltaMovement(0.0, Math.min(0.0, victim.getDeltaMovement().y), 0.0);
        victim.hurtMarked = true;
    }

    public LivingEntity victim() {
        return this.level().getEntity(this.entityData.get(DATA_VICTIM)) instanceof LivingEntity living ? living : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_VICTIM, 0);
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity victim = this.victim();
        if (victim != null) {
            this.setPos(victim.position());
        }
        if (!this.level().isClientSide && (victim == null || !victim.isAlive() || this.tickCount >= DURATION)) {
            this.discard();
        }
    }

    /** However the web goes, the hold goes with it. */
    @Override
    public void remove(RemovalReason reason) {
        LivingEntity victim = this.victim();
        if (!this.level().isClientSide && victim != null) {
            for (Holder<Attribute> held : HELD) {
                AttributeInstance attribute = victim.getAttribute(held);
                if (attribute != null) {
                    attribute.removeModifier(HOLD);
                }
            }
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
