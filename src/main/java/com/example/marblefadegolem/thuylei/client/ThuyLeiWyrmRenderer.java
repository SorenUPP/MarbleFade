package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** The great dragon: its serpent body, posed for each of its moves, and the shockwave of its roar. */
public class ThuyLeiWyrmRenderer extends EntityRenderer<ThuyLeiWyrm> {
    private static final double HEAD = ThuyLeiWyrm.HEAD;

    private final SerpentModel model;

    public ThuyLeiWyrmRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = SerpentModel.load(context.getResourceManager());
    }

    @Override
    public ResourceLocation getTextureLocation(ThuyLeiWyrm dragon) {
        return SerpentModel.TEXTURE;
    }

    @Override
    public boolean shouldRender(ThuyLeiWyrm dragon, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ThuyLeiWyrm dragon, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int light) {
        this.model.render(new Pose(dragon), partialTick, poseStack, buffer, light);
        this.shockwave(dragon, partialTick, dragon.getPosition(partialTick), poseStack, buffer);
        super.render(dragon, yaw, partialTick, poseStack, buffer, light);
    }

    /** The dragon as its body is drawn: what it does in each of its moves. */
    private record Pose(ThuyLeiWyrm dragon) implements SerpentBody {
        @Override
        public float size() {
            return SerpentModel.SIZE;
        }

        @Override
        public Vec3 origin(float partialTick) {
            return this.dragon.getPosition(partialTick);
        }

        @Override
        public Vec3 along(double arc, float partialTick) {
            return this.dragon.along(arc, partialTick);
        }

        @Override
        public Vec3 heading(float partialTick) {
            return this.dragon.heading(partialTick);
        }

        @Override
        public float age(float partialTick) {
            return this.dragon.tickCount + partialTick;
        }

        @Override
        public float cycle(float partialTick) {
            return this.dragon.wingPhase(partialTick);
        }

        @Override
        public float climb() {
            return this.dragon.climb();
        }

        @Override
        public float glide() {
            return this.dragon.glide();
        }

        @Override
        public float dive() {
            return this.dragon.dive();
        }

        @Override
        public float grounded() {
            return this.dragon.grounded();
        }

        @Override
        public float seated() {
            return this.dragon.seated();
        }

        @Override
        public float flare() {
            return this.dragon.flare();
        }

        @Override
        public float gape(float partialTick) {
            return ThuyLeiWyrmRenderer.gape(this.dragon, partialTick);
        }

        @Override
        public float rear(float partialTick) {
            return ThuyLeiWyrmRenderer.rear(this.dragon, partialTick);
        }

        @Override
        public float glow(float partialTick) {
            return ThuyLeiWyrmRenderer.glowFlare(this.dragon, this.age(partialTick), partialTick);
        }

        @Override
        @Nullable
        public Vec3 lookAt(float partialTick) {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            return player == null ? null : player.getEyePosition(partialTick);
        }

        @Override
        public Level level() {
            return this.dragon.level();
        }
    }

    /** How far its glow flares past its slow pulse: as it gathers its roar, throws its bolts and breathes. */
    private static float glowFlare(ThuyLeiWyrm dragon, float age, float partialTick) {
        float t = dragon.moveTicks(partialTick);
        return switch (dragon.move()) {
            case ThuyLeiWyrm.ROAR -> t < ThuyLeiWyrm.ROAR_AT ? t / ThuyLeiWyrm.ROAR_AT
                    : Mth.clamp(1.0F - (t - ThuyLeiWyrm.ROAR_AT - 12.0F) / 14.0F, 0.0F, 1.0F);
            case ThuyLeiWyrm.BOLTS -> 0.5F + 0.5F * gape(dragon, partialTick);
            case ThuyLeiWyrm.SKY -> 0.8F + 0.2F * Mth.sin(age * 1.7F);
            case ThuyLeiWyrm.STORM_SPIN -> 0.5F;
            case ThuyLeiWyrm.BREATH_FIRE -> 0.7F + 0.3F * Mth.sin(age * 1.3F);
            default -> 0.0F;
        };
    }

    /** How wide its jaws are thrown open for its moves, from shut to as wide as they go. */
    private static float gape(ThuyLeiWyrm dragon, float partialTick) {
        float t = dragon.moveTicks(partialTick);
        switch (dragon.move()) {
            case ThuyLeiWyrm.ROAR -> {
                if (t < ThuyLeiWyrm.ROAR_AT) {
                    return 0.35F * t / ThuyLeiWyrm.ROAR_AT;
                }
                return Mth.clamp(1.0F - (t - ThuyLeiWyrm.ROAR_AT - 18.0F) / 8.0F, 0.0F, 1.0F);
            }
            case ThuyLeiWyrm.BOLTS -> {
                float open = 0.0F;
                for (int shot : ThuyLeiWyrm.BOLT_SHOTS) {
                    float from = t - (shot - 8);
                    if (from > 0.0F && from < 14.0F) {
                        open = Math.max(open, from < 8.0F ? from / 8.0F : 1.0F - (from - 8.0F) / 6.0F);
                    }
                }
                return open;
            }
            case ThuyLeiWyrm.BREATH_FIRE -> {
                return Mth.clamp(t / 12.0F, 0.0F, 1.0F) * Mth.clamp((ThuyLeiWyrm.BREATH_TIME - t) / 8.0F, 0.0F, 1.0F);
            }
            case ThuyLeiWyrm.SKY -> {
                return Mth.clamp((t - 6.0F) / 8.0F, 0.0F, 1.0F)
                        * Mth.clamp((ThuyLeiWyrm.SKY_TIME - t) / 10.0F, 0.0F, 1.0F);
            }
            default -> {
                return 0.0F;
            }
        }
    }

    /** How far its head is thrown back, to roar or to breathe into the sky, in radians up. */
    private static float rear(ThuyLeiWyrm dragon, float partialTick) {
        float t = dragon.moveTicks(partialTick);
        if (dragon.move() == ThuyLeiWyrm.ROAR) {
            return 0.45F * Mth.clamp((t - ThuyLeiWyrm.ROAR_AT + 10.0F) / 8.0F, 0.0F, 1.0F)
                    * Mth.clamp((ThuyLeiWyrm.ROAR_AT + 26.0F - t) / 8.0F, 0.0F, 1.0F);
        }
        if (dragon.move() == ThuyLeiWyrm.SKY) {
            return 1.25F * Mth.clamp(t / 12.0F, 0.0F, 1.0F) * Mth.clamp((ThuyLeiWyrm.SKY_TIME - t) / 12.0F, 0.0F, 1.0F);
        }
        return 0.0F;
    }

    /**
     * The red shockwave of its roar: rings of crimson light thrown out from its jaws, one flat at its height, two
     * leaning above and below it, and one racing across the ground.
     */
    private void shockwave(ThuyLeiWyrm dragon, float partialTick, Vec3 origin, PoseStack poseStack,
                           MultiBufferSource buffer) {
        float t = dragon.moveTicks(partialTick) - ThuyLeiWyrm.ROAR_AT;
        if (dragon.move() != ThuyLeiWyrm.ROAR || t < 0.0F || t > 16.0F) {
            return;
        }
        float spread = t / 16.0F;
        float radius = (float) ThuyLeiWyrm.ROAR_REACH * (1.0F - (1.0F - spread) * (1.0F - spread));
        float alpha = 0.55F * (1.0F - spread);
        Vec3 centre = dragon.along(-HEAD - 2.0, partialTick).subtract(origin);
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        var matrix = poseStack.last().pose();
        ring(consumer, matrix, centre, radius, 0.0F, 2.2F, alpha);
        ring(consumer, matrix, centre, radius * 0.87F, radius * 0.5F, 1.6F, alpha * 0.7F);
        ring(consumer, matrix, centre, radius * 0.87F, -radius * 0.5F, 1.6F, alpha * 0.7F);
        var level = dragon.level();
        int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                (int) Math.floor(origin.x + centre.x), (int) Math.floor(origin.z + centre.z));
        float down = (float) (ground + 0.3 - origin.y - centre.y);
        if (down < 0.0F) {
            ring(consumer, matrix, centre, radius, down, 3.0F, alpha);
        }
    }

    private static void ring(VertexConsumer consumer, org.joml.Matrix4f matrix, Vec3 centre, float radius, float up,
                             float width, float alpha) {
        int sides = 72;
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides;
            float a1 = (i + 1) * Mth.TWO_PI / sides;
            float inner0 = radius - width;
            float x = (float) centre.x;
            float y = (float) centre.y + up;
            float z = (float) centre.z;
            float[][] quad = {
                    {x + Mth.cos(a0) * Math.max(0.0F, inner0), z + Mth.sin(a0) * Math.max(0.0F, inner0)},
                    {x + Mth.cos(a0) * radius, z + Mth.sin(a0) * radius},
                    {x + Mth.cos(a1) * radius, z + Mth.sin(a1) * radius},
                    {x + Mth.cos(a1) * Math.max(0.0F, inner0), z + Mth.sin(a1) * Math.max(0.0F, inner0)}};
            for (int k = 0; k < 4; k++) {
                consumer.addVertex(matrix, quad[k][0], y, quad[k][1]).setColor(1.0F, 0.1F, 0.14F, k == 1 || k == 2
                        ? alpha : alpha * 0.25F);
            }
            for (int k = 3; k >= 0; k--) {
                consumer.addVertex(matrix, quad[k][0], y, quad[k][1]).setColor(1.0F, 0.1F, 0.14F, k == 1 || k == 2
                        ? alpha : alpha * 0.25F);
            }
        }
    }

}
