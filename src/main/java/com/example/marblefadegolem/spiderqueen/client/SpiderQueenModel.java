package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.spiderqueen.entity.SpiderQueen;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The game's own spider boxes on its own skin, but leaner: a slimmer back tipped upwards, and four legs a side standing
 * next to each other.
 */
public class SpiderQueenModel extends HierarchicalModel<SpiderQueen> {
    private static final int LEG_PAIRS = 4;
    /** How thick her back is beside a spider's. */
    private static final float BACK = 0.9F;
    /** How far her back tips up at rest, in radians. */
    private static final float TIP = 0.45F;

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart back;
    /** Front to back. */
    private final ModelPart[] rightLegs = new ModelPart[LEG_PAIRS];
    private final ModelPart[] leftLegs = new ModelPart[LEG_PAIRS];

    public SpiderQueenModel() {
        this.root = build().bakeRoot();
        this.head = this.root.getChild("head");
        this.back = this.root.getChild("back");
        for (int i = 0; i < LEG_PAIRS; i++) {
            this.rightLegs[i] = this.root.getChild("right_leg" + i);
            this.leftLegs[i] = this.root.getChild("left_leg" + i);
        }
    }

    /** The same boxes and the same places on the skin as the game's spider. */
    private static LayerDefinition build() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        parts.addOrReplaceChild("head", CubeListBuilder.create().texOffs(32, 4).addBox(-4, -4, -8, 8, 8, 8),
                PartPose.offset(0, 15, -3));
        parts.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(0, 0).addBox(-3, -3, -3, 6, 6, 6),
                PartPose.offset(0, 15, 0));
        // Hinged where it meets the neck, so that it tips up from there
        parts.addOrReplaceChild("back", CubeListBuilder.create().texOffs(0, 12).addBox(-5, -4, 0, 10, 8, 12),
                PartPose.offset(0, 15, 2));
        CubeListBuilder right = CubeListBuilder.create().texOffs(18, 0).addBox(-15, -1, -1, 16, 2, 2);
        CubeListBuilder left = CubeListBuilder.create().texOffs(18, 0).mirror().addBox(-1, -1, -1, 16, 2, 2);
        for (int i = 0; i < LEG_PAIRS; i++) {
            float z = -3.0F + 2 * i;
            parts.addOrReplaceChild("right_leg" + i, right, PartPose.offset(-4, 15, z));
            parts.addOrReplaceChild("left_leg" + i, left, PartPose.offset(4, 15, z));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(SpiderQueen queen, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        float partialTick = ageInTicks - queen.tickCount;
        // Which way the legs step: backwards while she draws back facing her prey
        Vec3 motion = queen.getDeltaMovement();
        float heading = motion.x * -Mth.sin(queen.yBodyRot * Mth.DEG_TO_RAD)
                + motion.z * Mth.cos(queen.yBodyRot * Mth.DEG_TO_RAD) < -0.02 ? -1.0F : 1.0F;
        // Rises to the spit and snaps down after it
        float aim = queen.aiming() > 0 ? Mth.clamp((20 - queen.aiming() + partialTick) / 14.0F, 0.0F, 1.0F) : 0.0F;
        float brood = queen.brooding() > 0
                ? Mth.sin(Mth.PI * Mth.clamp((15 - queen.brooding() + partialTick) / 15.0F, 0.0F, 1.0F)) : 0.0F;

        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD - 0.35F * aim;
        this.back.xScale = this.back.yScale = BACK;
        this.back.xRot = TIP + 0.3F * aim - 0.2F * brood;

        for (int i = 0; i < LEG_PAIRS; i++) {
            // 1 for the front pair down to -1 for the hind pair: they splay only a little
            float along = 1.0F - 2.0F * i / (LEG_PAIRS - 1);
            float spread = along * 0.42F;
            for (int side = -1; side <= 1; side += 2) {
                // side is -1 for her right, as in the game's models
                ModelPart leg = side < 0 ? this.rightLegs[i] : this.leftLegs[i];
                float phase = limbSwing * 0.9F * heading + ((i + (side < 0 ? 0 : 1)) % 2) * Mth.PI;
                float swing = Mth.cos(phase) * 0.17F * limbSwingAmount;
                float lift = Math.max(0.0F, -Mth.sin(phase)) * 0.35F * limbSwingAmount;
                leg.yRot = side * spread + side * swing;
                leg.zRot = side * (0.65F - lift - (i == 0 ? 0.6F * aim : 0.0F));
            }
        }
    }

    /** Reared back a little as she spits. */
    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
        poseStack.pushPose();
        // The raised head tells how far along the spit is
        float tip = Math.min(0.0F, this.head.xRot) * 0.4F;
        poseStack.translate(0.0F, 15 / 16.0F, 0.0F);
        poseStack.mulPose(com.mojang.math.Axis.XP.rotation(tip));
        poseStack.translate(0.0F, -15 / 16.0F, 0.0F);
        super.renderToBuffer(poseStack, consumer, light, overlay, color);
        poseStack.popPose();
    }
}
