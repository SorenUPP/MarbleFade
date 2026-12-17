package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.glacier.entity.CinderBolt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** Draws the thrown spear, pointing the way it flies. */
public class CinderBoltRenderer extends EntityRenderer<CinderBolt> {
    public CinderBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(CinderBolt bolt, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Vec3 flight = bolt.getDeltaMovement().normalize();
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.25F, 0.0F);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(flight.x, flight.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(flight.y)));
        CinderSpear.draw(poseStack, buffer, 1.0F, bolt.tickCount + partialTick);
        poseStack.popPose();
        super.render(bolt, yaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(CinderBolt bolt) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
