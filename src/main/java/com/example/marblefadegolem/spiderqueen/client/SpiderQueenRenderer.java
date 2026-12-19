package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.spiderqueen.entity.SpiderQueen;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

/** A spider's skin and eyes, drawn at twice a spider's size. */
public class SpiderQueenRenderer extends MobRenderer<SpiderQueen, SpiderQueenModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/spider/spider.png");
    private static final RenderType EYES =
            RenderType.eyes(ResourceLocation.withDefaultNamespace("textures/entity/spider_eyes.png"));
    private static final float SIZE = 2.0F;

    public SpiderQueenRenderer(EntityRendererProvider.Context context) {
        super(context, new SpiderQueenModel(), 0.8F * SIZE);
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return EYES;
            }
        });
    }

    @Override
    protected void scale(SpiderQueen queen, PoseStack poseStack, float partialTick) {
        poseStack.scale(SIZE, SIZE, SIZE);
    }

    /** A spider dies on its back. */
    @Override
    protected float getFlipDegrees(SpiderQueen queen) {
        return 180.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(SpiderQueen queen) {
        return TEXTURE;
    }
}
