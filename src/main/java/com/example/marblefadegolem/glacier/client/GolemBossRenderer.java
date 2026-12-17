package com.example.marblefadegolem.glacier.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.glacier.entity.BarrageFormation;
import com.example.marblefadegolem.glacier.entity.GolemBoss;
import com.example.marblefadegolem.glacier.registry.GlacierRegistry;
import com.example.marblefadegolem.shared.client.IceSpikes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class GolemBossRenderer extends MobRenderer<GolemBoss, EntityModel<GolemBoss>> {
    private static final RenderType BEAM = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/guardian_beam.png"));
    private static final float BEAM_HALF_WIDTH = 0.12F;
    /** Ticks. */
    private static final float STOMP_SPIKES_LAST = 24.0F;

    private final ResourceLocation texture;
    /** Each twin's normal and MarbleFade looks. */
    private EntityModel<GolemBoss> calmModel;
    private EntityModel<GolemBoss> rageModel;
    private ResourceLocation rageTexture;

    private GolemBossRenderer(EntityRendererProvider.Context context, EntityModel<GolemBoss> model, String name) {
        super(context, model, 1.0F);
        this.texture = texture(name);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/glacier/" + name + ".png");
    }

    public static GolemBossRenderer glacier(EntityRendererProvider.Context context) {
        GolemBossRenderer renderer =
                new GolemBossRenderer(context, new GlacierModel(context.getResourceManager(), false), "glacier");
        renderer.calmModel = renderer.model;
        renderer.rageModel = new GlacierModel(context.getResourceManager(), true);
        renderer.rageTexture = texture("glacier_rage");
        renderer.addLayer(new GlowLayer(renderer, "glacier_glow", "glacier_rage_glow"));
        renderer.addLayer(new RageFlames(renderer));
        return renderer;
    }

    public static GolemBossRenderer ember(EntityRendererProvider.Context context) {
        GolemBossRenderer renderer =
                new GolemBossRenderer(context, new EmberModel(context.getResourceManager(), false), "ember");
        renderer.calmModel = renderer.model;
        renderer.rageModel = new EmberModel(context.getResourceManager(), true);
        renderer.rageTexture = texture("ember_rage");
        renderer.addLayer(new GlowLayer(renderer, "ember_glow", "ember_rage_glow"));
        return renderer;
    }

    /** Redraws the eyes or lava at full brightness so they glow in the dark. */
    private static class GlowLayer extends EyesLayer<GolemBoss, EntityModel<GolemBoss>> {
        private final RenderType calm;
        private final RenderType rage;

        GlowLayer(RenderLayerParent<GolemBoss, EntityModel<GolemBoss>> parent, String calm, String rage) {
            super(parent);
            this.calm = RenderType.eyes(texture(calm));
            this.rage = RenderType.eyes(texture(rage));
        }

        @Override
        public RenderType renderType() {
            return this.calm;
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, GolemBoss golem,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            this.getParentModel().renderToBuffer(poseStack, buffer.getBuffer(golem.isEnraged() ? this.rage : this.calm),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(GolemBoss golem) {
        return golem.isEnraged() ? this.rageTexture : this.texture;
    }

    /** Whitens and flickers as the light builds up inside. */
    @Override
    protected float getWhiteOverlayProgress(GolemBoss golem, float partialTick) {
        float show = golem.getShowProgress(partialTick);
        float pulse = 0.75F + 0.25F * Mth.sin((golem.tickCount + partialTick) * 0.9F);
        return Math.max(show * show, golem.getBarrageCharge(partialTick) * 0.55F) * pulse;
    }

    /** Keep drawing the beam when the golem itself is just off screen. */
    @Override
    public boolean shouldRender(GolemBoss golem, Frustum frustum, double camX, double camY, double camZ) {
        return super.shouldRender(golem, frustum, camX, camY, camZ) || golem.getGazeTarget() != null
                || golem.getStompAge(0.0F) < STOMP_SPIKES_LAST || golem.getShowProgress(0.0F) > 0.0F || golem.getBarrageTick() > 0
                || golem.getSlamTick() > 0 && golem.isSlamLanded();
    }

    /**
     * The fused golem's death is the light show below, not the usual topple and red flash.
     * Light bursts from the chest while transforming, dying, or charging the barrage.
     * From the chest.
     * Left standing where the foot came down, though the golem has dashed on.
     * Ember's and MarbleFade's.
     * Point the local Y axis at the target.
     * Two crossed quads.
     */
    @Override
    public void render(GolemBoss golem, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (this.rageModel != null) {
            this.model = golem.isEnraged() ? this.rageModel : this.calmModel;
        }
        int deathTime = golem.deathTime;
        if (golem.isEnraged()) {
            golem.deathTime = 0;
        }
        super.render(golem, entityYaw, partialTick, poseStack, buffer, packedLight);
        golem.deathTime = deathTime;
        float charge = golem.getBarrageCharge(partialTick);
        float show = Math.max(golem.getShowProgress(partialTick), charge > 0.0F ? 0.15F + 0.45F * charge : 0.0F);
        if (show > 0.0F) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 2.1F, 0.0F);
            LightRays.render(poseStack, buffer, show);
            poseStack.popPose();
        }
        if ((golem.getType() == GlacierRegistry.GLACIER.get() || golem.isEnraged()) && golem.getSlamTick() > 0
                && golem.isSlamLanded()) {
            IceSpikes.render(golem, partialTick, poseStack, buffer, packedLight);
        }
        float stomp = golem.getStompAge(partialTick);
        if (stomp < STOMP_SPIKES_LAST) {
            Vector3f spot = golem.getStompSpot().subtract(golem.getPosition(partialTick)).toVector3f();
            IceSpikes.render(spot, stomp, STOMP_SPIKES_LAST, 1.25F, false, poseStack, buffer, packedLight);
        }
        if (golem.getType() == GlacierRegistry.EMBER.get() && !golem.isEnraged() && golem.isAlive() && !golem.isInvisible()) {
            CrownFlame.render(poseStack, buffer);
        }
        if (golem.isAlive() && !golem.isInvisible()) {
            this.renderChargingSpear(golem, partialTick, poseStack, buffer);
            this.renderBarrage(golem, partialTick, poseStack, buffer);
        }
        LivingEntity target = golem.getGazeTarget();
        if (target == null || !golem.isAlive()) {
            return;
        }

        float eyeHeight = golem.getEyeHeight();
        Vec3 eye = golem.getPosition(partialTick).add(0.0, eyeHeight, 0.0);
        Vec3 aim = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.5, 0.0);
        Vec3 line = aim.subtract(eye);
        float length = (float) line.length();
        Vec3 direction = line.normalize();

        poseStack.pushPose();
        poseStack.translate(0.0F, eyeHeight, 0.0F);
        poseStack.mulPose(Axis.YP.rotation((float) (Math.PI / 2 - Math.atan2(direction.z, direction.x))));
        poseStack.mulPose(Axis.XP.rotation((float) Math.acos(direction.y)));

        float scroll = -((golem.tickCount + partialTick) * 0.1F % 1.0F);
        VertexConsumer consumer = buffer.getBuffer(BEAM);
        PoseStack.Pose pose = poseStack.last();
        quad(consumer, pose, BEAM_HALF_WIDTH, 0.0F, length, scroll);
        quad(consumer, pose, 0.0F, BEAM_HALF_WIDTH, length, scroll);
        poseStack.popPose();
    }

    /**
     * The spear over Ember's shoulder, growing until it is thrown.
     *
     * A fan of them, pointed at the sky.
     * One for each target.
     */
    private void renderChargingSpear(GolemBoss golem, float partialTick, PoseStack poseStack, MultiBufferSource buffer) {
        float tick = golem.getCastTick() + partialTick;
        if (golem.getCastTick() == 0 || golem.getCastTick() > GolemBoss.CAST_THROW_TICK) {
            return;
        }
        float yaw = Mth.rotLerp(partialTick, golem.yBodyRotO, golem.yBodyRot);
        if (golem.isMortar()) {
            for (int i = 0; i < GolemBoss.MORTAR_SPEARS; i++) {
                Vec3 spear = GolemBoss.mortarOffset(yaw, i);
                Vec3 aim = GolemBoss.mortarAim(yaw, i);
                poseStack.pushPose();
                poseStack.translate(spear.x, spear.y, spear.z);
                poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(aim.x, aim.z)));
                poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(aim.y)));
                CinderSpear.draw(poseStack, buffer, Math.min(1.0F, tick / GolemBoss.CAST_THROW_TICK), tick + i * 7);
                poseStack.popPose();
            }
            return;
        }
        for (int i = 0; i < golem.getSpearCount(); i++) {
            Vec3 spear = golem.spearPosition(yaw, i);
            poseStack.pushPose();
            poseStack.translate(spear.x, spear.y, spear.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
            CinderSpear.draw(poseStack, buffer, Math.min(1.0F, tick / GolemBoss.CAST_THROW_TICK), tick + i * 7);
            poseStack.popPose();
        }
    }

    /**
     * MarbleFade's formation of spears: unfolding from the middle outwards as it charges, then emptying the
     * same way as the spears leave. Many more hang there than are thrown.
     *
     * All unfolded by two thirds of the way.
     * A ripple running outwards.
     */
    private void renderBarrage(GolemBoss golem, float partialTick, PoseStack poseStack, MultiBufferSource buffer) {
        int barrage = golem.getBarrageTick();
        if (barrage < GolemBoss.BARRAGE_CHARGE) {
            return;
        }
        float tick = barrage + partialTick;
        float charge = Math.min(1.0F,
                (tick - GolemBoss.BARRAGE_CHARGE) / (GolemBoss.BARRAGE_THROW - GolemBoss.BARRAGE_CHARGE));
        float yaw = Mth.rotLerp(partialTick, golem.yBodyRotO, golem.yBodyRot);
        int gone = BarrageFormation.formationIndex(GolemBoss.spearsThrown(barrage));
        int shown = Math.min(BarrageFormation.FORMATION_SPEARS, (int) (charge * 1.5F * BarrageFormation.FORMATION_SPEARS) + 1);
        for (int i = gone; i < shown; i++) {
            Vec3 spear = BarrageFormation.formationOffset(yaw, golem.getBarragePitch(), i);
            Vec3 aim = BarrageFormation.formationAim(yaw, golem.getBarragePitch(), i);
            boolean middle = i < BarrageFormation.PENTAGON_SPEARS;
            float pulse = 1.0F + 0.12F * Mth.sin(tick * 0.4F - i * 0.2F);
            poseStack.pushPose();
            poseStack.translate(spear.x, spear.y, spear.z);
            poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(aim.x, aim.z)));
            poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(aim.y)));
            CinderSpear.drawSmall(poseStack, buffer, (middle ? 0.24F : 0.3F) * pulse, middle);
            poseStack.popPose();
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, float x, float z, float length, float v) {
        float end = v + length * 2.5F;
        vertex(consumer, pose, -x, length, -z, 0.0F, end);
        vertex(consumer, pose, -x, 0.0F, -z, 0.0F, v);
        vertex(consumer, pose, x, 0.0F, z, 0.5F, v);
        vertex(consumer, pose, x, length, z, 0.5F, end);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        consumer.addVertex(pose, x, y, z)
                .setColor(150, 225, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
