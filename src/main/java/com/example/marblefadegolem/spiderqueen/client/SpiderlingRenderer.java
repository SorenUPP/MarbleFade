package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.spiderqueen.entity.Spiderling;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.SpiderEyesLayer;
import net.minecraft.resources.ResourceLocation;

/** The game's own spider and glowing eyes in a skin of this mod's, at the size of its kind. */
public class SpiderlingRenderer extends MobRenderer<Spiderling, SpiderModel<Spiderling>> {
    private final ResourceLocation texture;
    private final float size;

    public SpiderlingRenderer(EntityRendererProvider.Context context, String skin, float size) {
        super(context, new SpiderModel<>(context.bakeLayer(ModelLayers.SPIDER)), 0.8F * size);
        this.texture = Mesh.texture(skin);
        this.size = size;
        this.addLayer(new SpiderEyesLayer<>(this));
    }

    @Override
    protected void scale(Spiderling young, PoseStack poseStack, float partialTick) {
        poseStack.scale(this.size, this.size, this.size);
    }

    @Override
    protected float getFlipDegrees(Spiderling young) {
        return 180.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(Spiderling young) {
        return this.texture;
    }
}
