package com.example.marblefadegolem.glacier.mixin;

import com.example.marblefadegolem.glacier.client.StrikeAnimation;
import com.example.marblefadegolem.thuylei.client.VictimAnimation;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game offers no event between posing a player's model and drawing it, so the air strike's pose, the one for
 * taking Thuy Lei's air combo, and those of the sword abilities, are added here.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void marblefadegolem$airStrike(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci) {
        // The first person's bare hand is posed with everything at nothing, and is left alone
        if (ageInTicks != 0.0F) {
            StrikeAnimation.apply((PlayerModel<?>) (Object) this, entity, limbSwingAmount, ageInTicks, headPitch);
            VictimAnimation.apply((PlayerModel<?>) (Object) this, entity, ageInTicks);
            com.example.marblefadegolem.skills.client.SwordPose.apply((PlayerModel<?>) (Object) this, entity, ageInTicks);
        }
    }
}
