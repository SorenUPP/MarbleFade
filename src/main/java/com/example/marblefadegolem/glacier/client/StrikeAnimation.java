package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.item.AirStrike;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** Lays the strike's pose over a player's ordinary one. Armour follows, as it copies the player's model. */
public final class StrikeAnimation {
    /** How long a charge that was let go takes to relax. */
    private static final float RELAX = 6.0F;

    private StrikeAnimation() {
    }

    public static void apply(PlayerModel<?> model, LivingEntity player, float limbSwingAmount, float ageInTicks, float headPitch) {
        int id = player.getId();
        float partial = ageInTicks - player.tickCount;
        long now = player.level().getGameTime();
        float[] pose = new float[StrikePose.SIZE];
        float weight;
        Long began = AirStrike.SHOWN.get(id);
        AirStrike.Charge charge = AirStrike.CHARGING.get(id);
        if (began != null) {
            weight = StrikePose.striking(now - began + partial, pose);
        } else if (charge != null) {
            if (charge.released() < 0) {
                float tick = now - charge.began() + partial;
                // One whose end was never heard of
                if (tick > AirStrike.HOLD + 20) {
                    return;
                }
                weight = StrikePose.holding(tick, pose);
            } else {
                float fading = 1.0F - (now - charge.released() + partial) / RELAX;
                if (fading <= 0.0F) {
                    AirStrike.CHARGING.remove(id);
                    return;
                }
                weight = StrikePose.holding(charge.released() - charge.began(), pose) * fading;
            }
        } else {
            return;
        }
        // Someone walking while they charge keeps their stride
        float legs = weight * (1.0F - Math.min(1.0F, limbSwingAmount * 2.5F));
        float crouch = pose[StrikePose.CROUCH] * weight;
        // Sinking, as a sneaking player's parts do
        model.head.y += 4.2F * crouch;
        model.body.y += 3.2F * crouch;
        model.rightArm.y += 3.2F * crouch;
        model.leftArm.y += 3.2F * crouch;
        model.rightLeg.z += 4.0F * crouch;
        model.leftLeg.z += 4.0F * crouch;

        model.head.xRot += pose[StrikePose.HEAD] * weight;
        model.body.xRot = Mth.lerp(weight, model.body.xRot, pose[StrikePose.BODY]);
        model.body.yRot = Mth.lerp(weight, model.body.yRot, pose[StrikePose.TWIST]);
        float aimed = -Mth.HALF_PI + headPitch * Mth.DEG_TO_RAD;
        float thrown = Mth.lerp(pose[StrikePose.AIMING], pose[StrikePose.RIGHT_ARM_X], aimed);
        turn(model.rightArm, weight, thrown, 0.0F, pose[StrikePose.RIGHT_ARM_Z]);
        turn(model.leftArm, weight, pose[StrikePose.LEFT_ARM_X], 0.0F, pose[StrikePose.LEFT_ARM_Z]);
        turn(model.rightLeg, legs, pose[StrikePose.RIGHT_LEG_X], 0.0F, pose[StrikePose.LEG_SPREAD]);
        turn(model.leftLeg, legs, pose[StrikePose.LEFT_LEG_X], 0.0F, -pose[StrikePose.LEG_SPREAD]);

        // The second layer of the skin was copied before any of this
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void turn(ModelPart part, float weight, float x, float y, float z) {
        part.xRot = Mth.lerp(weight, part.xRot, x);
        part.yRot = Mth.lerp(weight, part.yRot, y);
        part.zRot = Mth.lerp(weight, part.zRot, z);
    }
}
