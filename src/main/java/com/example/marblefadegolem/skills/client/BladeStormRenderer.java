package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.skills.ability.BladeStorm;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/**
 * The prison of blades: a circle of light drawn on the ground where its foe came down, bars of the caster's sword
 * falling one after another and driven into the ground round it, rings of blades inside wheeling round the foe and
 * closing in, every tip on it, trembling at the last; then bars and rings torn up and driven in together, a flash of
 * the burst, and blades flying on from it into each foe about.
 */
public class BladeStormRenderer extends EntityRenderer<BladeStorm> {
    /** The colours of the light the blades are called up with, at its edge and its heart. */
    private static final int GLOW = 0xB070FF;
    private static final int CORE = 0xF0E0FF;
    private final ItemRenderer items;

    public BladeStormRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(BladeStorm storm, Frustum frustum, double x, double y, double z) {
        // Its seekers and circle reach well beyond its own small box
        return storm.distanceToSqr(x, y, z) < 96.0 * 96.0;
    }

    @Override
    public void render(BladeStorm storm, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light) {
        float age = storm.tickCount + partialTick;
        // Called up by the art, not drawn from a sheath: each blade shimmers
        ItemStack weapon = storm.weapon().copy();
        weapon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (age >= BladeStorm.BURST) {
            this.seekers(storm, weapon, age, partialTick, poseStack, buffer);
            this.flash(storm, age, poseStack, buffer);
            return;
        }
        if (age < BladeStorm.ANCHOR) {
            return;
        }
        float plunge = ease((age - BladeStorm.PLUNGE) / (BladeStorm.BURST - BladeStorm.PLUNGE));
        float tremble = Mth.clamp((age - (BladeStorm.PLUNGE - 10)) / 10.0F, 0.0F, 1.0F) * (1.0F - plunge);
        this.circle(storm, age, poseStack, buffer);
        this.bars(storm, weapon, age, plunge, tremble, poseStack, buffer);
        this.rings(storm, weapon, age, partialTick, plunge, tremble, poseStack, buffer);
    }

    /** The bars, falling one after another round the prison, driven into the ground. */
    private void bars(BladeStorm storm, ItemStack weapon, float age, float plunge, float tremble, PoseStack poseStack,
                      MultiBufferSource buffer) {
        float radius = storm.radius();
        float size = 1.7F;
        // The blade's model reaches about 0.7 of its size from its middle to its tip: this sinks the tip in the ground
        float rest = 0.7F * size - 0.4F;
        float middle = storm.height() * 0.5F;
        for (int i = 0; i < BladeStorm.BARS; i++) {
            float from = BladeStorm.ANCHOR + i * BladeStorm.BAR_STEP;
            float fall = Mth.clamp((age - from) / BladeStorm.BAR_FALL, 0.0F, 1.0F);
            if (fall <= 0.0F) {
                continue;
            }
            float angle = Mth.TWO_PI * i / BladeStorm.BARS;
            // Down from high above, gathering speed; at the end torn up and driven in at the foe
            float y = Mth.lerp(plunge, Mth.lerp(fall * fall, 8.0F, rest), middle);
            float r = Mth.lerp(plunge, radius, 0.3F);
            float x = Mth.cos(angle) * r;
            float z = Mth.sin(angle) * r;
            if (tremble > 0.0F) {
                float seed = i * 5.1F;
                x += Mth.sin(age * 3.3F + seed) * 0.04F * tremble;
                z += Mth.cos(age * 2.9F + seed) * 0.04F * tremble;
            }
            poseStack.pushPose();
            poseStack.translate(x, y, z);
            poseStack.mulPose(Axis.YP.rotation(-angle));
            // Tipped in toward the foe as they are driven at it
            poseStack.mulPose(Axis.ZP.rotationDegrees(-80.0F * plunge));
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(225.0F));
            poseStack.scale(size, size, size);
            this.items.renderStatic(weapon, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    poseStack, buffer, storm.level(), storm.getId() * 31 + i);
            poseStack.popPose();
        }
    }

    /** The rings inside, called up one blade after another, wheeling round the foe and closing in on it. */
    private void rings(BladeStorm storm, ItemStack weapon, float age, float partialTick, float plunge, float tremble,
                       PoseStack poseStack, MultiBufferSource buffer) {
        float height = storm.height();
        float hug = storm.width() * 0.5F;
        float close = ease((age - BladeStorm.RINGS_FROM) / (BladeStorm.PLUNGE - BladeStorm.RINGS_FROM));
        // Centred on the foe, wherever in the prison it is held
        Vec3 offset = Vec3.ZERO;
        LivingEntity target = storm.target();
        if (target != null) {
            offset = target.getPosition(partialTick).subtract(storm.getPosition(partialTick));
        }
        float widest = Math.min(hug + 1.8F, storm.radius() - 0.3F);
        for (int ring = 0; ring < BladeStorm.RINGS; ring++) {
            float spin = (ring % 2 == 0 ? 1.0F : -1.0F) * age * (0.12F + 0.1F * close) + ring * 0.5F;
            for (int i = 0; i < BladeStorm.PER_RING; i++) {
                int n = ring * BladeStorm.PER_RING + i;
                float grown = ease((age - BladeStorm.RINGS_FROM - n * 0.7F) / 4.0F);
                if (grown <= 0.0F) {
                    continue;
                }
                float radius = Mth.lerp(plunge, Mth.lerp(close, widest, hug + 0.7F), hug * 0.3F);
                float angle = Mth.TWO_PI * i / BladeStorm.PER_RING + spin;
                float x = Mth.cos(angle) * radius;
                float z = Mth.sin(angle) * radius;
                float y = height * (0.2F + 0.32F * ring);
                if (tremble > 0.0F) {
                    float seed = n * 7.3F;
                    x += Mth.sin(age * 3.1F + seed) * 0.06F * tremble;
                    y += Mth.sin(age * 2.7F + seed * 1.3F) * 0.06F * tremble;
                    z += Mth.cos(age * 3.4F + seed) * 0.06F * tremble;
                }
                poseStack.pushPose();
                poseStack.translate(offset.x + x, offset.y + y, offset.z + z);
                // Tip toward its foe, tilted down a little toward its middle
                poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(-x, -z)));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F + 12.0F * (ring - 1)));
                poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
                float size = 1.15F * grown;
                poseStack.scale(size, size, size);
                this.items.renderStatic(weapon, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, storm.level(), storm.getId() + n);
                poseStack.popPose();
            }
        }
    }

    /** The circle of light on the ground under the prison, turning slowly, brightening as the end comes. */
    private void circle(BladeStorm storm, float age, PoseStack poseStack, MultiBufferSource buffer) {
        float in = ease((age - BladeStorm.ANCHOR) / 6.0F);
        float build = Mth.clamp((age - BladeStorm.ANCHOR) / (BladeStorm.BURST - BladeStorm.ANCHOR), 0.0F, 1.0F);
        float strength = in * (0.45F + 0.4F * build + 0.15F * Mth.sin(age * 0.6F));
        if (strength <= 0.0F) {
            return;
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.04F, 0.0F);
        Matrix4f matrix = poseStack.last().pose();
        float radius = storm.radius();
        int alpha = (int) (255 * Mth.clamp(strength, 0.0F, 1.0F));
        float turn = age * 0.03F;
        float inner = Math.max(0.4F, radius - 0.35F);
        ring(consumer, matrix, radius + 0.45F, 0.07F, alpha, 48);
        ring(consumer, matrix, radius + 0.25F, 0.03F, alpha / 2, 48);
        ring(consumer, matrix, inner, 0.05F, alpha, 36);
        // A six pointed star turning within, drawn as two triangles
        for (int triangle = 0; triangle < 2; triangle++) {
            for (int side = 0; side < 3; side++) {
                float a0 = turn + triangle * Mth.PI / 3.0F + side * Mth.TWO_PI / 3.0F;
                float a1 = a0 + Mth.TWO_PI / 3.0F;
                line(consumer, matrix, Mth.cos(a0) * inner, Mth.sin(a0) * inner, Mth.cos(a1) * inner,
                        Mth.sin(a1) * inner, 0.04F, alpha);
            }
        }
        // A mark under each bar, between the outer rings, turning the other way
        for (int i = 0; i < BladeStorm.BARS; i++) {
            float a = Mth.TWO_PI * i / BladeStorm.BARS - turn * 0.5F;
            float r0 = radius + 0.27F;
            float r1 = radius + 0.43F;
            line(consumer, matrix, Mth.cos(a) * r0, Mth.sin(a) * r0, Mth.cos(a) * r1, Mth.sin(a) * r1, 0.05F, alpha);
        }
        poseStack.popPose();
    }

    /** The flash of the burst: a ring of light thrown out level from the foe's middle. */
    private void flash(BladeStorm storm, float age, PoseStack poseStack, MultiBufferSource buffer) {
        float u = (age - BladeStorm.BURST) / 6.0F;
        if (u >= 1.0F) {
            return;
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        poseStack.translate(0.0F, storm.height() * 0.5F, 0.0F);
        float eased = 1.0F - (1.0F - u) * (1.0F - u);
        ring(consumer, poseStack.last().pose(), 0.5F + 5.0F * eased, 0.5F * (1.0F - u) + 0.05F,
                (int) (230 * (1.0F - u)), 40);
        poseStack.popPose();
    }

    /** The blades flying on from the burst, each into its own foe, a streak of light behind it. */
    private void seekers(BladeStorm storm, ItemStack weapon, float age, float partialTick, PoseStack poseStack,
                         MultiBufferSource buffer) {
        List<Entity> seeking = storm.seeking();
        Vec3 base = storm.getPosition(partialTick);
        Vec3 from = new Vec3(0.0, storm.height() * 0.5, 0.0);
        for (int i = 0; i < seeking.size(); i++) {
            Entity foe = seeking.get(i);
            // Each in flight for three ticks, arriving as its blow is struck
            float k = (age - (BladeStorm.BURST + 2 * i - 1)) / 3.0F;
            if (foe == null || k <= 0.0F || k >= 1.0F) {
                continue;
            }
            Vec3 to = foe.getPosition(partialTick).add(0.0, foe.getBbHeight() * 0.5, 0.0).subtract(base);
            Vec3 way = to.subtract(from);
            if (way.lengthSqr() < 1.0E-4) {
                continue;
            }
            way = way.normalize();
            Vec3 at = from.lerp(to, k);
            Vec3 tail = at.subtract(way.scale(Math.min(1.8, at.subtract(from).length())));
            Vec3 across = way.cross(new Vec3(0.0, 1.0, 0.0));
            across = across.lengthSqr() < 1.0E-4 ? new Vec3(0.12, 0.0, 0.0) : across.normalize().scale(0.12);
            VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
            Matrix4f matrix = poseStack.last().pose();
            streak(consumer, matrix, tail, at, across);
            streak(consumer, matrix, tail, at, new Vec3(0.0, 0.12, 0.0));
            poseStack.pushPose();
            poseStack.translate(at.x, at.y, at.z);
            poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - (float) Math.toDegrees(Math.asin(way.y))));
            poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
            poseStack.scale(1.2F, 1.2F, 1.2F);
            this.items.renderStatic(weapon, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    poseStack, buffer, storm.level(), storm.getId() * 17 + i);
            poseStack.popPose();
        }
    }

    /** A streak of light from its tail to its head, as wide as the given offset either side, bright at its head. */
    private static void streak(VertexConsumer consumer, Matrix4f matrix, Vec3 tail, Vec3 head, Vec3 across) {
        Vec3[] corners = {tail.subtract(across), head.subtract(across), head.add(across), tail.add(across)};
        int[] colours = {CORE, 0xC8000000 | CORE, 0xC8000000 | CORE, CORE};
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) {
                int j = side == 0 ? i : 3 - i;
                Vec3 p = corners[j];
                consumer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z).setColor(colours[j]);
            }
        }
    }

    /** A flat ring on the ground, of the given radius and half width, bright along its middle. */
    private static void ring(VertexConsumer consumer, Matrix4f matrix, float radius, float width, int alpha, int sides) {
        float in = Math.max(0.0F, radius - width);
        float out = radius + width;
        for (int i = 0; i < sides; i++) {
            float a0 = Mth.TWO_PI * i / sides;
            float a1 = Mth.TWO_PI * (i + 1) / sides;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            band(consumer, matrix, c0 * in, s0 * in, c1 * in, s1 * in, c1 * radius, s1 * radius, c0 * radius,
                    s0 * radius, GLOW, 0, CORE, alpha);
            band(consumer, matrix, c0 * radius, s0 * radius, c1 * radius, s1 * radius, c1 * out, s1 * out, c0 * out,
                    s0 * out, CORE, alpha, GLOW, 0);
        }
    }

    /** A flat line on the ground between two points, bright along its middle. */
    private static void line(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1,
                             float width, int alpha) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float length = Mth.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4F) {
            return;
        }
        float nx = -dz / length * width;
        float nz = dx / length * width;
        band(consumer, matrix, x0 - nx, z0 - nz, x1 - nx, z1 - nz, x1, z1, x0, z0, GLOW, 0, CORE, alpha);
        band(consumer, matrix, x0, z0, x1, z1, x1 + nx, z1 + nz, x0 + nx, z0 + nz, CORE, alpha, GLOW, 0);
    }

    /**
     * A flat band on the ground between two edges, the first (p0 to p1) in one colour and alpha, the second (p2 back
     * to p3) in another, drawn from both sides.
     */
    private static void band(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1,
                             float x2, float z2, float x3, float z3, int first, int alphaFirst, int second,
                             int alphaSecond) {
        int c0 = Mth.clamp(alphaFirst, 0, 255) << 24 | first;
        int c1 = Mth.clamp(alphaSecond, 0, 255) << 24 | second;
        consumer.addVertex(matrix, x0, 0.0F, z0).setColor(c0);
        consumer.addVertex(matrix, x1, 0.0F, z1).setColor(c0);
        consumer.addVertex(matrix, x2, 0.0F, z2).setColor(c1);
        consumer.addVertex(matrix, x3, 0.0F, z3).setColor(c1);
        consumer.addVertex(matrix, x3, 0.0F, z3).setColor(c1);
        consumer.addVertex(matrix, x2, 0.0F, z2).setColor(c1);
        consumer.addVertex(matrix, x1, 0.0F, z1).setColor(c0);
        consumer.addVertex(matrix, x0, 0.0F, z0).setColor(c0);
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    @Override
    public ResourceLocation getTextureLocation(BladeStorm storm) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
