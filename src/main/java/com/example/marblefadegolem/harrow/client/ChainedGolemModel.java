package com.example.marblefadegolem.harrow.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.harrow.entity.ChainedGolem;
import com.example.marblefadegolem.harrow.entity.HarrowAttacks;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.List;
import static com.example.marblefadegolem.harrow.entity.HarrowAttacks.*;

/**
 * Draws the design exported from models/harrow/chainedgolem.bbmodel: a slow, heavy trudge with the arms hanging, and pupils
 * that stay on whoever is looking, like a guardian's eye. Also poses his attacks.
 */
public class ChainedGolemModel extends EntityModel<ChainedGolem> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/harrow/chainedgolem.json");

    /** How the arms are held forward while the sword is out and no move is under way. */
    private static final float HOLD = -0.5F;
    /** How far to each side of his middle the two fists close round the hilt, in blocks. */
    private static final float HILT = 3.2F / 16;

    /** The middle of the right fist at rest, in blocks, from the geometry. */
    private static final Vector3f FIST = new Vector3f(-12.75F, 17.1F, -13.5F).div(16);

    private final QuadPart body;
    private final QuadPart head;
    private final QuadPart rightArm;
    private final QuadPart leftArm;
    private final QuadPart rightLeg;
    private final QuadPart leftLeg;
    private final QuadPart pupils;
    /** The long crystal on its back, until he tears it off. */
    private final QuadPart backShard;
    private boolean shardOnBack = true;
    /** Everything above the hips tipping forward, and turning. */
    private float lean;
    private float twist;
    /** 0 with the sword in the right hand alone, 1 with both on the hilt. */
    private float bothHands;

    public ChainedGolemModel(ResourceManager resources) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(GEOMETRY)) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Chained Golem geometry", e);
        }
        this.body = QuadPart.read(json.getAsJsonObject("body"));
        this.head = QuadPart.read(json.getAsJsonObject("head"));
        this.rightArm = QuadPart.read(json.getAsJsonObject("right_arm"));
        this.leftArm = QuadPart.read(json.getAsJsonObject("left_arm"));
        this.rightLeg = QuadPart.read(json.getAsJsonObject("right_leg"));
        this.leftLeg = QuadPart.read(json.getAsJsonObject("left_leg"));
        this.pupils = QuadPart.read(json.getAsJsonObject("pupils"));
        this.backShard = QuadPart.read(json.getAsJsonObject("back_shard"));
    }

    @Override
    public void setupAnim(ChainedGolem golem, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        float walk = Mth.clamp(limbSwingAmount * 2.5F, 0.0F, 1.0F);
        float phase = limbSwing * Mth.TWO_PI / 16.0F;
        float step = Mth.sin(phase);
        float breath = Mth.sin(ageInTicks * 0.05F);

        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        this.rightLeg.xRot = walk * -0.4F * step;
        this.leftLeg.xRot = walk * 0.4F * step;
        this.rightLeg.lift = walk * 1.5F * Math.max(0.0F, Mth.cos(phase));
        this.leftLeg.lift = walk * 1.5F * Math.max(0.0F, -Mth.cos(phase));
        this.rightArm.xRot = walk * 0.25F * step;
        this.leftArm.xRot = walk * -0.25F * step;
        this.rightArm.zRot = 0.08F + 0.02F * breath;
        this.leftArm.zRot = -this.rightArm.zRot;

        this.lean = 0.0F;
        this.twist = 0.0F;
        this.rightArm.yRot = 0.0F;
        this.leftArm.yRot = 0.0F;
        this.shardOnBack = !golem.hasSword(ageInTicks - golem.tickCount);
        float partialTick = ageInTicks - golem.tickCount;
        this.bothHands = !golem.hasSword(partialTick) ? 0.0F
                : golem.getMove() != HarrowAttacks.Move.SCREAM ? 1.0F
                : track(golem.getMoveTick() + partialTick, SCREAM_DRAW + 6, 0, 62, 1);
        this.rightArm.aim.identity();
        this.leftArm.aim.identity();
        if (golem.hasSword(partialTick) && golem.getMove() == HarrowAttacks.Move.NONE) {
            this.rightArm.xRot = HOLD + walk * 0.06F * step;
            this.leftArm.xRot = this.rightArm.xRot;
        }
        this.attack(golem, partialTick, ageInTicks);
        if (this.bothHands > 0.0F && golem.isAlive()) {
            this.closeOnHilt(this.rightArm, -1.0F);
            this.closeOnHilt(this.leftArm, 1.0F);
        }

        this.lookAtViewer(golem, ageInTicks - golem.tickCount);
    }

    /**
     * Poses as tracks of tick and angle pairs. A negative xRot raises an arm forward and on over the head; a
     * positive lean bows him.
     */
    private void attack(ChainedGolem golem, float partialTick, float ageInTicks) {
        if (!golem.isAlive()) {
            return;
        }
        float t = golem.getMoveTick() + partialTick;
        switch (golem.getMove()) {
            case COMBO -> {
                // Right: drawn back, driven straight out. Left: wound out wide, swept across.
                this.rightArm.xRot = track(t, 0, 0, 6, 0.7F, COMBO_PUNCH, -1.7F, 13, -1.6F, 20, 0);
                this.leftArm.xRot = track(t, 0, 0, 11, 0, 16, -1.4F, 23, -1.4F, 32, 0);
                this.leftArm.yRot = track(t, 11, 0, 16, -1.5F, COMBO_SWEEP + 2, 1.0F, 25, 1.0F, 32, 0);
                this.twist = track(t, 0, 0, 6, 0.35F, COMBO_PUNCH, -0.4F, 16, -0.5F, COMBO_SWEEP + 2, 0.45F, 32, 0);
                this.lean = track(t, 0, 0, 6, -0.05F, COMBO_PUNCH, 0.25F, 14, 0.05F, COMBO_SWEEP, 0.2F, 32, 0);
            }
            case CRYSTAL -> {
                // Reaches over his shoulder, hauls the crystal overhead with both hands, brings it down
                this.rightArm.xRot = track(t, 0, 0, CRYSTAL_GRAB, -3.9F, 14, -3.9F, 22, -3.0F,
                        CRYSTAL_IMPACT, -0.55F, 36, -0.55F, 46, 0);
                this.leftArm.xRot = track(t, 0, 0, 14, -0.4F, 22, -3.0F, CRYSTAL_IMPACT, -0.55F, 36, -0.55F, 46, 0);
                this.lean = track(t, 0, 0, CRYSTAL_GRAB, 0.2F, 23, -0.2F, CRYSTAL_IMPACT, 0.55F, 36, 0.55F, 46, 0);
                this.twist = track(t, 0, 0, CRYSTAL_GRAB, -0.3F, 20, 0, 46, 0);
            }
            case SCREAM -> {
                // Right: over the shoulder for the shard, up, and down. Left joins it on the hilt
                this.rightArm.xRot = track(t, 0, 0, 8, -0.5F, 30, -0.5F, SCREAM_DRAW, -3.9F, 49, -3.9F,
                        62, -2.8F, SCREAM_IMPACT - 4, -3.0F, SCREAM_IMPACT, -1.2F, 82, -1.2F, 92, HOLD);
                this.leftArm.xRot = track(t, 0, 0, 8, -0.5F, 50, -0.5F, 62, -2.8F, SCREAM_IMPACT - 4, -3.0F,
                        SCREAM_IMPACT, -1.2F, 82, -1.2F, 92, HOLD);
                // Flung wide while he screams
                this.rightArm.zRot += track(t, 0, 0, 8, 1.1F, 30, 1.1F, 40, 0, 92, 0);
                this.leftArm.zRot = -this.rightArm.zRot;
                this.lean = track(t, 0, 0, 8, -0.3F, 30, -0.3F, SCREAM_DRAW, 0.25F, 62, -0.25F,
                        SCREAM_IMPACT - 4, -0.25F, SCREAM_IMPACT, 0.65F, 82, 0.65F, 92, 0);
                this.head.xRot = track(t, 0, this.head.xRot, 8, -0.6F, 30, -0.6F, 40, 0, 92, this.head.xRot);
                if (t < 34) {
                    this.head.yRot += Mth.sin(ageInTicks * 2.6F) * 0.18F;
                    this.twist = Mth.sin(ageInTicks * 3.3F) * 0.05F;
                }
            }
            case CLEAVE -> {
                // Chop from overhead, then drag the blade back across from the far side
                float arms = track(t, 0, HOLD, 7, -3.0F, CLEAVE_CHOP, -0.7F, 15, -0.7F, 19, -1.4F,
                        26, -1.4F, 34, HOLD);
                this.rightArm.xRot = arms;
                this.leftArm.xRot = arms;
                this.lean = track(t, 0, 0, 7, -0.2F, CLEAVE_CHOP, 0.45F, 15, 0.45F, 20, 0.15F, 34, 0);
                this.twist = track(t, 0, 0, 7, 0.25F, CLEAVE_CHOP, -0.2F, 19, -1.1F, CLEAVE_BACKHAND + 2, 1.0F,
                        27, 1.0F, 34, 0);
            }
            case SWIPE -> {
                // Wind far round to the right, then swing through to the left
                float arms = track(t, 0, HOLD, 9, -1.4F, 20, -1.4F, 30, HOLD);
                this.rightArm.xRot = arms;
                this.leftArm.xRot = arms;
                this.twist = track(t, 0, 0, 9, 1.4F, 11, 1.4F, SWIPE_HIT + 2, -1.3F, 21, -1.3F, 30, 0);
                this.lean = track(t, 0, 0, 9, 0.1F, SWIPE_HIT, 0.25F, 30, 0);
            }
            case SPIN -> {
                // Coil, then hold the sword out at arm's length while the whole body turns
                float arms = track(t, 0, HOLD, SPIN_START - 2, -1.4F, SPIN_END + 2, -1.4F, 36, HOLD);
                this.rightArm.xRot = arms;
                this.leftArm.xRot = arms;
                this.twist = track(t, 0, 0, SPIN_START - 2, 1.1F, SPIN_START, 1.1F, SPIN_START + 5, -0.5F,
                        SPIN_END, -0.5F, 36, 0);
                this.lean = track(t, 0, 0, SPIN_START - 2, 0.2F, SPIN_END, 0.25F, 36, 0);
                float stance = track(t, 0, 0, SPIN_START, 1, SPIN_END, 1, 36, 0);
                this.rightLeg.xRot = -0.45F * stance;
                this.leftLeg.xRot = 0.45F * stance;
                this.rightLeg.lift = 0.0F;
                this.leftLeg.lift = 0.0F;
            }
            case PLUNGE -> {
                // Both hands raise the sword high, then drive it into the ground
                float arms = track(t, 0, HOLD, 12, -3.0F, 18, -3.1F, PLUNGE_IMPACT, -1.2F, 32, -1.2F, 42, HOLD);
                this.rightArm.xRot = arms;
                this.leftArm.xRot = arms;
                this.lean = track(t, 0, 0, 12, -0.3F, 18, -0.3F, PLUNGE_IMPACT, 0.65F, 32, 0.65F, 42, 0);
            }
            default -> {
            }
        }
    }

    /**
     * How the sword sits in the fist: 0 carries the blade along the fist's own up, a quarter turn points it forward.
     */
    float swordGrip(ChainedGolem golem, float partialTick) {
        float rest = 1.4F;
        float t = golem.getMoveTick() + partialTick;
        return switch (golem.getMove()) {
            case SCREAM -> track(t, SCREAM_DRAW, 0.7F, 62, 2.3F, SCREAM_IMPACT, 2.75F, 82, 2.75F, 92, rest);
            case CLEAVE -> track(t, 0, rest, 7, 2.1F, 15, 2.1F, 19, 2.9F, 27, 2.9F, 34, rest);
            case SWIPE -> track(t, 0, rest, 9, 2.9F, 21, 2.9F, 30, rest);
            case PLUNGE -> track(t, 0, rest, 12, 2.1F, 18, 2.1F, PLUNGE_IMPACT, 2.75F, 32, 2.75F, 42, rest);
            case SPIN -> track(t, 0, rest, SPIN_START - 2, 2.9F, SPIN_END + 2, 2.9F, 36, rest);
            default -> rest;
        };
    }

    /** Turns the blade on its own length: a quarter turn leads a chop with the edge, none leads a sideways sweep. */
    float swordRoll(ChainedGolem golem, float partialTick) {
        float edge = Mth.HALF_PI;
        float t = golem.getMoveTick() + partialTick;
        return switch (golem.getMove()) {
            case CLEAVE -> track(t, 14, edge, 19, 0, 27, 0, 34, edge);
            case SWIPE -> track(t, 0, edge, 9, 0, 21, 0, 30, edge);
            case SPIN -> track(t, 0, edge, SPIN_START - 2, 0, SPIN_END + 2, 0, 36, edge);
            default -> edge;
        };
    }

    /** How far round the whole of him has turned in the spin, in degrees. */
    static float spinAngle(ChainedGolem golem, float partialTick) {
        if (golem.getMove() != HarrowAttacks.Move.SPIN || !golem.isAlive()) {
            return 0.0F;
        }
        return track(golem.getMoveTick() + partialTick, SPIN_START, 0, SPIN_END, 360);
    }

    /** Eases between keys given as tick, value, tick, value and so on, holding the ends. */
    private static float track(float tick, float... keys) {
        if (tick <= keys[0]) {
            return keys[1];
        }
        for (int i = 2; i < keys.length; i += 2) {
            if (tick <= keys[i]) {
                float share = (tick - keys[i - 2]) / (keys[i] - keys[i - 2]);
                return Mth.lerp(share * share * (3 - 2 * share), keys[i - 1], keys[i + 1]);
            }
        }
        return keys[keys.length - 1];
    }

    /** Turns the pose stack about the hips, for everything above them. */
    private void bow(PoseStack poseStack) {
        Vector3f hips = this.rightLeg.pivot;
        poseStack.translate(0.0F, hips.y, hips.z);
        poseStack.mulPose(new Quaternionf().rotationZYX(0.0F, this.twist, this.lean));
        poseStack.translate(0.0F, -hips.y, -hips.z);
    }

    /**
     * Turns an arm in toward his middle so its fist meets the hilt, keeping the way it was raised. side is -1 for
     * the right arm and 1 for the left.
     */
    private void closeOnHilt(QuadPart arm, float side) {
        arm.yRot = 0.0F;
        arm.zRot *= 1.0F - this.bothHands;
        Vector3f fist = new Vector3f(-side * FIST.x, FIST.y, FIST.z);
        Vector3f from = arm.moved(fist).sub(arm.pivot);
        float across = side * HILT - arm.pivot.x;
        // The arm cannot stretch, so what it gains sideways it gives up in reach
        float along = (float) Math.sqrt((from.lengthSquared() - across * across)
                / (from.y * from.y + from.z * from.z));
        Vector3f to = new Vector3f(across, from.y * along, from.z * along);
        arm.aim.identity().slerp(new Quaternionf().rotationTo(from, to), this.bothHands);
    }

    /**
     * Moves the pose stack to where the hilt is held, turned as the arms are raised: in the right fist, or between
     * the two.
     */
    void followHilt(PoseStack poseStack) {
        this.bow(poseStack);
        Vector3f hilt = this.rightArm.moved(FIST);
        poseStack.translate(Mth.lerp(this.bothHands, hilt.x, 0.0F), hilt.y, hilt.z);
        poseStack.mulPose(new Quaternionf().rotationX(this.rightArm.xRot));
    }

    /** Moves the pose stack into the right fist, following the arm. */
    void followHand(PoseStack poseStack) {
        this.bow(poseStack);
        this.rightArm.follow(poseStack);
        poseStack.translate(FIST.x, FIST.y, FIST.z);
    }

    /** Slides the pupils toward the camera, as far as the sockets allow. */
    private void lookAtViewer(ChainedGolem golem, float partialTick) {
        this.pupils.xRot = this.head.xRot;
        this.pupils.yRot = this.head.yRot;
        this.pupils.shiftX = 0.0F;
        this.pupils.shiftY = 0.0F;
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null || !golem.isAlive()) {
            return;
        }
        Vec3 to = viewer.getEyePosition(partialTick).subtract(golem.getEyePosition(partialTick));
        float yaw = (float) Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG - 90.0F;
        float turn = Mth.wrapDegrees(yaw - Mth.rotLerp(partialTick, golem.yHeadRotO, golem.yHeadRot));
        double rise = Math.atan2(to.y, to.horizontalDistance());
        // Model x grows toward the golem's left and y grows downwards
        this.pupils.shiftX = -Mth.clamp(turn / 40.0F, -1.0F, 1.0F) * 0.9F;
        this.pupils.shiftY = -Mth.clamp((float) rise * 1.6F, -1.0F, 1.0F) * 0.6F;
    }

    /** Where the eye on one side is, after moving the pose stack with the head. */
    Vector3f followEye(PoseStack poseStack, int side) {
        this.bow(poseStack);
        this.head.follow(poseStack);
        return this.pupils.middle(side);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, int color) {
        this.rightLeg.render(poseStack, consumer, packedLight, packedOverlay, color);
        this.leftLeg.render(poseStack, consumer, packedLight, packedOverlay, color);
        poseStack.pushPose();
        this.bow(poseStack);
        for (QuadPart part : List.of(this.body, this.head, this.rightArm, this.leftArm, this.pupils)) {
            part.render(poseStack, consumer, packedLight, packedOverlay, color);
        }
        if (this.shardOnBack) {
            this.backShard.render(poseStack, consumer, packedLight, packedOverlay, color);
        }
        poseStack.popPose();
    }
}
