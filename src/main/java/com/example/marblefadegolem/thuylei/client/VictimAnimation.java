package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.Reaction;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiDragon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * How a player's body takes Thuy Lei's air combo: thrown back and flailing on the way up, snapped round by each kick,
 * flat on their back on the way down, sprawled where they land and then up again. The whole body is turned as the
 * player is drawn, and the limbs are posed over the ordinary ones.
 */
public final class VictimAnimation {
    /** A combo that never finished is forgotten after this long. */
    private static final int GIVE_UP = 100;
    /** Ticks spent on the ground, and how many of the last of them are getting up. */
    private static final float DOWN = 24.0F;
    private static final float RISING = 10.0F;
    /** How long a kick's jolt takes to die away. */
    private static final float JOLT = 7.0F;
    /** Where the body turns, up from the feet, in blocks, and how far that drops when lying down. */
    private static final float MIDDLE = 0.95F;
    private static final float LIE = 0.78F;

    /** Matched with each push so the pop after drawing is never one too many. */
    private static boolean turned;

    private VictimAnimation() {
    }

    /** What the body is doing at a moment: how far the pose holds, the turns of the whole of it, and the limbs. */
    private static final class Pose {
        float weight;
        float pitch;
        float roll;
        float twist;
        float drop;
        float head;
        float armX;
        float armSpread;
        float legX;
        float kick;
        float legSpread;
    }

    private static Pose pose(Player player, float partialTick) {
        Reaction.Taken taken = Reaction.SHOWN.get(player.getId());
        if (taken == null) {
            return null;
        }
        long now = player.level().getGameTime();
        float age = now - taken.since() + partialTick;
        float flight = now - taken.launched() + partialTick;
        // Down without the landing being heard of, or far too long gone
        if (flight > GIVE_UP && !player.isPassenger() || taken.stage() == Reaction.LANDED && age > DOWN
                || taken.stage() != Reaction.LANDED && flight > 15.0F && player.onGround() && !player.isPassenger()) {
            Reaction.SHOWN.remove(player.getId());
            return null;
        }
        Pose pose = new Pose();
        pose.weight = 1.0F;
        float wave = Mth.sin(flight * 0.9F);
        if (taken.stage() == Reaction.LAUNCHED) {
            // Bent back over the kick, then drifting, limbs loose
            float thrown = ease(flight / 4.0F);
            pose.pitch = -1.15F * thrown + Mth.sin(flight * 0.17F) * 0.2F;
            pose.head = -0.75F * thrown;
            pose.armX = -2.5F * thrown + wave * 0.25F;
            pose.armSpread = 0.7F + Mth.sin(flight * 0.6F) * 0.2F;
            pose.legX = -0.35F * thrown;
            pose.kick = wave * 0.3F;
            pose.legSpread = 0.22F;
        } else if (taken.stage() == Reaction.HELD) {
            // Flat on their back across the jaws, head and legs hanging out either side and struggling
            pose.pitch = -Mth.HALF_PI;
            pose.head = -0.55F + Mth.sin(age * 0.35F) * 0.12F;
            pose.armX = -2.6F + Mth.sin(age * 0.8F) * 0.3F;
            pose.armSpread = 0.3F;
            pose.legX = 0.45F;
            pose.kick = Mth.sin(age * 0.9F) * 0.3F;
            pose.legSpread = 0.1F;
        } else if (taken.stage() == Reaction.SUSPENDED) {
            // Hung upright, arms dragged wide, shaking against it
            float shake = Mth.sin(age * 2.6F) * 0.05F;
            pose.pitch = -0.2F + shake;
            pose.head = -0.45F;
            pose.armX = shake * 2.0F;
            pose.armSpread = 1.6F + shake;
            pose.legX = 0.12F;
            pose.kick = Mth.sin(age * 0.5F) * 0.12F;
            pose.legSpread = 0.14F;
        } else if (taken.stage() == Reaction.SLAMMED) {
            // Driven down on their back, everything left trailing above
            float hit = ease(age / 3.0F);
            pose.pitch = Mth.lerp(hit, -1.15F, -1.75F);
            pose.head = Mth.lerp(hit, -0.75F, 0.55F);
            pose.armX = Mth.lerp(hit, -2.5F, -1.75F) + Mth.sin(age * 2.2F) * 0.15F;
            pose.armSpread = 0.35F;
            pose.legX = Mth.lerp(hit, -0.35F, -1.25F);
            pose.kick = Mth.sin(age * 2.0F) * 0.12F;
            pose.legSpread = 0.2F;
        } else {
            // Sprawled, with one bounce, then pushing back up
            float up = ease((age - (DOWN - RISING)) / RISING);
            float bounce = age < 8.0F ? Mth.sin(age / 8.0F * Mth.PI) : 0.0F;
            pose.pitch = -Mth.HALF_PI * (1.0F - up) - 0.25F * bounce;
            pose.drop = LIE * (1.0F - up) - 0.3F * bounce;
            pose.head = 0.25F * bounce;
            pose.armX = -0.2F - bounce * 0.9F;
            pose.armSpread = 1.35F - up * 0.9F;
            pose.legX = -bounce * 0.7F;
            pose.legSpread = 0.3F;
            pose.weight = 1.0F - ease((age - (DOWN - 4.0F)) / 4.0F);
        }
        float since = now - taken.struck() + partialTick;
        if (taken.stage() == Reaction.LAUNCHED && since < JOLT) {
            // Snapped round by the kick, and settling
            float jolt = (1.0F - since / JOLT) * ease(since + 0.4F);
            pose.roll += taken.side() * 0.95F * jolt;
            pose.twist += taken.side() * 0.8F * jolt;
            pose.pitch += 0.55F * jolt;
            pose.head += taken.side() * 0.3F * jolt + 0.6F * jolt;
            pose.armX += 1.6F * jolt;
            pose.armSpread += 0.5F * jolt;
            pose.kick += 0.7F * jolt;
        }
        return pose;
    }

    private static float ease(float share) {
        float t = Mth.clamp(share, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Turns the whole body about its middle. */
    public static void before(RenderPlayerEvent.Pre event) {
        turned = false;
        Player player = event.getEntity();
        float partialTick = event.getPartialTick();
        Pose pose = pose(player, partialTick);
        if (pose == null) {
            return;
        }
        PoseStack stack = event.getPoseStack();
        float yaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        stack.pushPose();
        turned = true;
        stack.translate(0.0F, MIDDLE - pose.drop, 0.0F);
        if (player.getVehicle() instanceof ThuyLeiDragon dragon) {
            // Lined up with the dragon's head, whichever way they themselves are looking
            Vec3 ahead = dragon.facing();
            stack.mulPose(Axis.YP.rotation((float) -Math.atan2(-ahead.x, ahead.z)));
            stack.mulPose(Axis.XP.rotation((float) -Math.asin(Mth.clamp(ahead.y, -1.0, 1.0))));
            stack.mulPose(Axis.YP.rotation(Mth.HALF_PI));
        } else {
            stack.mulPose(Axis.YP.rotationDegrees(-yaw));
            stack.mulPose(Axis.YP.rotation(pose.twist * pose.weight));
        }
        stack.mulPose(Axis.XP.rotation(pose.pitch * pose.weight));
        stack.mulPose(Axis.ZP.rotation(pose.roll * pose.weight));
        stack.mulPose(Axis.YP.rotationDegrees(yaw));
        stack.translate(0.0F, -MIDDLE, 0.0F);
    }

    public static void after(RenderPlayerEvent.Post event) {
        if (turned) {
            event.getPoseStack().popPose();
            turned = false;
        }
    }

    /** The limbs, added after the game has posed them. */
    public static void apply(PlayerModel<?> model, LivingEntity entity, float ageInTicks) {
        if (!(entity instanceof Player player)) {
            return;
        }
        Pose pose = pose(player, ageInTicks - player.tickCount);
        if (pose == null) {
            return;
        }
        float weight = pose.weight;
        model.head.xRot = Mth.lerp(weight, model.head.xRot, pose.head);
        model.body.xRot = Mth.lerp(weight, model.body.xRot, 0.0F);
        turn(model.rightArm, weight, pose.armX, pose.armSpread);
        turn(model.leftArm, weight, pose.armX + pose.kick * 0.6F, -pose.armSpread);
        turn(model.rightLeg, weight, pose.legX + pose.kick, pose.legSpread);
        turn(model.leftLeg, weight, pose.legX - pose.kick, -pose.legSpread);

        // The second layer of the skin was copied before any of this
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void turn(ModelPart part, float weight, float x, float z) {
        part.xRot = Mth.lerp(weight, part.xRot, x);
        part.yRot = Mth.lerp(weight, part.yRot, 0.0F);
        part.zRot = Mth.lerp(weight, part.zRot, z);
    }
}
