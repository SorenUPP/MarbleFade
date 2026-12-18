package com.example.marblefadegolem.harrow.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.harrow.entity.ChainedGolem;
import com.example.marblefadegolem.harrow.entity.HarrowAttacks;
import com.example.marblefadegolem.shared.client.IceSpikes;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.WeakHashMap;

public class ChainedGolemRenderer extends MobRenderer<ChainedGolem, ChainedGolemModel> {
    private static final ResourceLocation TEXTURE = texture("chainedgolem");

    private static final ResourceLocation CORRUPT_TEXTURE = texture("chainedgolem_corrupt");

    public ChainedGolemRenderer(EntityRendererProvider.Context context) {
        super(context, new ChainedGolemModel(context.getResourceManager()), 1.0F);
        this.addLayer(new EyeHalo(this));
        this.addLayer(new HeldCrystal(this));
        this.addLayer(new HeldSword(this, context.getResourceManager()));
        RenderType glow = RenderType.eyes(texture("chainedgolem_glow"));
        RenderType corruptGlow = RenderType.eyes(texture("chainedgolem_corrupt_glow"));
        // The cold fire in the pumpkin glows in the dark; the dark pupils in front of it hide their part
        this.addLayer(new EyesLayer<ChainedGolem, ChainedGolemModel>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ChainedGolem golem,
                               float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                               float netHeadYaw, float headPitch) {
                this.getParentModel().renderToBuffer(poseStack,
                        buffer.getBuffer(golem.isCorrupted() ? corruptGlow : glow), LightTexture.FULL_SKY,
                        OverlayTexture.NO_OVERLAY);
            }

            @Override
            public RenderType renderType() {
                return glow;
            }
        });
    }

    /** The crystal torn from his back, carried in the right fist until it shatters. */
    private static class HeldCrystal extends RenderLayer<ChainedGolem, ChainedGolemModel> {
        HeldCrystal(ChainedGolemRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ChainedGolem golem,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            float tick = golem.getMoveTick() + partialTick;
            if (golem.isInvisible() || !golem.isAlive() || golem.getMove() != HarrowAttacks.Move.CRYSTAL
                    || tick < HarrowAttacks.CRYSTAL_GRAB || tick >= HarrowAttacks.CRYSTAL_IMPACT) {
                return;
            }
            Block core = golem.isCorrupted() ? Blocks.NETHER_WART_BLOCK : Blocks.BLUE_ICE;
            Block tips = golem.isCorrupted() ? Blocks.BLACKSTONE : Blocks.PACKED_ICE;
            poseStack.pushPose();
            this.getParentModel().followHand(poseStack);
            poseStack.mulPose(Axis.XP.rotationDegrees(70.0F));
            // Thick in the middle, pointed at both ends
            float[] width = {0.1F, 0.24F, 0.4F, 0.55F, 0.4F, 0.24F, 0.1F};
            float length = 0.24F;
            for (int i = 0; i < width.length; i++) {
                poseStack.pushPose();
                poseStack.translate(-width[i] / 2, (i - width.length / 2.0F) * length, -width[i] / 2);
                poseStack.scale(width[i], length, width[i]);
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                        (width[i] > 0.3F ? core : tips).defaultBlockState(), poseStack, buffer,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
            }
            poseStack.popPose();
        }
    }

    /** The shard from his back, grown into a great sword. Ice as he tears it off, then it darkens. */
    private static class HeldSword extends RenderLayer<ChainedGolem, ChainedGolemModel> {
        /** Where the hand closes, above the pommel, in pixels. Must match tools/harrow/make_harrow_sword.py. */
        private static final float GRIP = 7.0F;
        /** The model is drawn this much larger than it is built. */
        private static final float SCALE = 1.2F;
        /** Ticks to grow to full size, turning dark part of the way through. */
        private static final float GROW = 12.0F;
        private static final RenderType ICE = RenderType.entityCutoutNoCull(texture("harrowsword"));
        private static final RenderType DARK = RenderType.entityCutoutNoCull(texture("harrowsword_corrupt"));
        private static final RenderType ICE_GLOW = RenderType.eyes(texture("harrowsword_glow"));
        private static final RenderType DARK_GLOW = RenderType.eyes(texture("harrowsword_corrupt_glow"));

        /** A second, swollen copy of the blade, drawn faintly over it. */
        private static final RenderType AURA = RenderType.entityTranslucentEmissive(texture("harrowsword_corrupt"));
        /** Where the withering comes off the blade, in pixels above the pommel. */
        private static final float[] ROT = {17.0F, 25.0F, 33.0F, 41.0F, 47.0F};
        private static final ColorParticleOption SWIRL =
                ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF160C10);

        /** The last tick each Harrow's blade gave off particles, so they don't follow the frame rate. */
        private final Map<ChainedGolem, Integer> puffed = new WeakHashMap<>();
        private final QuadPart blade;

        HeldSword(ChainedGolemRenderer parent, ResourceManager resources) {
            super(parent);
            ResourceLocation geometry =
                    ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "mesh/harrow/harrowsword.json");
            try (Reader reader = resources.openAsReader(geometry)) {
                this.blade = QuadPart.read(GsonHelper.parse(reader).getAsJsonObject("body"));
            } catch (IOException e) {
                throw new UncheckedIOException("Missing Harrow sword geometry", e);
            }
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ChainedGolem golem,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (golem.isInvisible() || !golem.hasSword(partialTick)) {
                return;
            }
            float drawn = golem.getMove() == HarrowAttacks.Move.SCREAM
                    ? golem.getMoveTick() + partialTick - HarrowAttacks.SCREAM_DRAW : GROW;
            float size = Mth.clamp(0.35F + 0.65F * drawn / GROW, 0.35F, 1.0F);
            boolean dark = drawn >= GROW * 0.6F;

            poseStack.pushPose();
            this.getParentModel().followHilt(poseStack);
            poseStack.mulPose(Axis.XP.rotation(this.getParentModel().swordGrip(golem, partialTick)));
            poseStack.mulPose(Axis.YP.rotation(this.getParentModel().swordRoll(golem, partialTick)));
            poseStack.scale(size * SCALE, size * SCALE, size * SCALE);
            // The model stands with its pommel on the ground at y = 24 pixels
            poseStack.translate(0.0F, -(24.0F - GRIP) / 16.0F, 0.0F);
            this.blade.render(poseStack, buffer.getBuffer(dark ? DARK : ICE), packedLight,
                    OverlayTexture.NO_OVERLAY, -1);
            this.blade.render(poseStack, buffer.getBuffer(dark ? DARK_GLOW : ICE_GLOW), LightTexture.FULL_SKY,
                    OverlayTexture.NO_OVERLAY, -1);
            if (dark) {
                this.wither(golem, poseStack, buffer, ageInTicks);
            }
            poseStack.popPose();
        }

        /** A black shroud breathing around the blade, shedding the smoke and dark swirls of the wither. */
        private void wither(ChainedGolem golem, PoseStack poseStack, MultiBufferSource buffer, float ageInTicks) {
            float breath = Mth.sin(ageInTicks * 0.2F);
            poseStack.pushPose();
            poseStack.scale(1.25F + 0.1F * breath, 1.0F, 2.2F + 0.4F * breath);
            this.blade.render(poseStack, buffer.getBuffer(AURA), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    (int) (120 + 40 * breath) << 24 | 0x1A0A0E);
            poseStack.popPose();

            Integer last = this.puffed.put(golem, golem.tickCount);
            if (last != null && last == golem.tickCount) {
                return;
            }
            // The pose stack is relative to the camera, so this gives the blade's place in the world
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            RandomSource random = golem.getRandom();
            for (float along : ROT) {
                Vector3f at = poseStack.last().pose().transformPosition(
                        new Vector3f((random.nextFloat() - 0.5F) * 0.5F, (24.0F - along) / 16.0F, 0.0F));
                double x = camera.x + at.x;
                double y = camera.y + at.y;
                double z = camera.z + at.z;
                golem.level().addParticle(SWIRL, x, y, z, 0.0, 0.0, 0.0);
                if (random.nextInt(3) == 0) {
                    golem.level().addParticle(ParticleTypes.SMOKE, x, y, z, 0.0, 0.01, 0.0);
                }
            }
        }
    }

    /** The spin turns all of him, sword and all. */
    @Override
    protected void setupRotations(ChainedGolem golem, PoseStack poseStack, float bob, float yBodyRot,
                                  float partialTick, float scale) {
        super.setupRotations(golem, poseStack, bob, yBodyRot, partialTick, scale);
        poseStack.mulPose(Axis.YP.rotationDegrees(ChainedGolemModel.spinAngle(golem, partialTick)));
    }

    /** Spikes burst out of the ground where a slam lands. */
    @Override
    public void render(ChainedGolem golem, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        super.render(golem, entityYaw, partialTick, poseStack, buffer, packedLight);
        HarrowAttacks.Move move = golem.getMove();
        int impact = move.impact;
        if (impact < 0 || !golem.isAlive()) {
            return;
        }
        float age = golem.getMoveTick() + partialTick - impact;
        float scale = move.radius * 0.23F;
        Vector3f centre = HarrowAttacks.slamOffset(move, golem.yBodyRot).toVector3f();
        if (golem.isCorrupted()) {
            IceSpikes.renderDark(centre, age, move.length - impact, scale, poseStack, buffer, packedLight);
        } else {
            IceSpikes.render(centre, age, move.length - impact, scale, false, poseStack, buffer, packedLight);
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/harrow/" + name + ".png");
    }

    /** A soft pulsing light around each eye. */
    private static class EyeHalo extends RenderLayer<ChainedGolem, ChainedGolemModel> {
        private static final RenderType HALO = RenderType.entityTranslucentEmissive(texture("chainedgolem_halo"));
        private static final RenderType CORRUPT_HALO =
                RenderType.entityTranslucentEmissive(texture("chainedgolem_corrupt_halo"));
        private static final float RADIUS = 3.2F / 16.0F;
        /** How far in front of the pupil, clear of the pumpkin's skin. */
        private static final float OUT = 2.2F / 16.0F;

        EyeHalo(ChainedGolemRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ChainedGolem golem,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            if (golem.isInvisible() || !golem.isAlive()) {
                return;
            }
            RenderType halo = golem.isCorrupted() ? CORRUPT_HALO : HALO;
            int alpha = (int) (200 + 55 * Mth.sin(ageInTicks * 0.12F));
            VertexConsumer consumer = buffer.getBuffer(halo);
            for (int side = -1; side <= 1; side += 2) {
                poseStack.pushPose();
                Vector3f eye = this.getParentModel().followEye(poseStack, side);
                PoseStack.Pose pose = poseStack.last();
                for (int corner = 0; corner < 4; corner++) {
                    float u = corner == 0 || corner == 1 ? 0.0F : 1.0F;
                    float v = corner == 1 || corner == 2 ? 1.0F : 0.0F;
                    consumer.addVertex(pose, eye.x + (u * 2 - 1) * RADIUS, eye.y + (v * 2 - 1) * RADIUS, eye.z - OUT)
                            .setColor(255, 255, 255, alpha)
                            .setUv(u, v)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);
                }
                poseStack.popPose();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ChainedGolem golem) {
        return golem.isCorrupted() ? CORRUPT_TEXTURE : TEXTURE;
    }
}
