package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.skills.ability.ThrownBlade;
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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Iterator;

/**
 * The Returning Blade: the caster's sword lying flat and spinning like a saw, a disc of light where its edge turns, and
 * a ribbon of light behind it along the way it came.
 */
public class ThrownBladeRenderer extends EntityRenderer<ThrownBlade> {
    private static final int EDGE = 0xBFD8FF;
    private static final int CORE = 0xFFFFFF;
    private final ItemRenderer items;

    public ThrownBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(ThrownBlade blade, Frustum frustum, double x, double y, double z) {
        return blade.distanceToSqr(x, y, z) < 96.0 * 96.0;
    }

    @Override
    public void render(ThrownBlade blade, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light) {
        float age = blade.tickCount + partialTick;
        ItemStack weapon = blade.weapon().copy();
        weapon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        float spin = age * blade.spin();
        // Tilted a little toward the way it goes, as a thrown disc does
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
        poseStack.scale(1.5F, 1.5F, 1.5F);
        this.items.renderStatic(weapon, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, blade.level(), blade.getId());
        poseStack.popPose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        this.disc(consumer, poseStack.last().pose(), age);
        this.trail(blade, consumer, poseStack.last().pose(), partialTick);
    }

    /** The blur of the turning edge: a thin bright ring, flickering. */
    private void disc(VertexConsumer consumer, Matrix4f matrix, float age) {
        int sides = 32;
        float radius = 0.95F;
        int alpha = (int) (110 + 40 * Mth.sin(age * 2.1F));
        for (int i = 0; i < sides; i++) {
            float a0 = Mth.TWO_PI * i / sides;
            float a1 = Mth.TWO_PI * (i + 1) / sides;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            quad(consumer, matrix, c0 * 0.55F, s0 * 0.55F, c1 * 0.55F, s1 * 0.55F, c1 * radius, s1 * radius,
                    c0 * radius, s0 * radius, EDGE, 0, CORE, alpha);
            quad(consumer, matrix, c0 * radius, s0 * radius, c1 * radius, s1 * radius, c1 * (radius + 0.12F),
                    s1 * (radius + 0.12F), c0 * (radius + 0.12F), s0 * (radius + 0.12F), CORE, alpha, EDGE, 0);
        }
    }

    /** A flat ribbon along where it has been, as wide as its disc, fading behind it. */
    private void trail(ThrownBlade blade, VertexConsumer consumer, Matrix4f matrix, float partialTick) {
        if (blade.trail.size() < 2) {
            return;
        }
        Vec3 here = blade.getPosition(partialTick);
        Vec3 last = Vec3.ZERO;
        int n = 0;
        int count = blade.trail.size();
        for (Iterator<Vec3> it = blade.trail.iterator(); it.hasNext(); n++) {
            Vec3 point = it.next().subtract(here);
            if (n > 0) {
                Vec3 along = point.subtract(last);
                Vec3 across = new Vec3(-along.z, 0.0, along.x);
                if (across.lengthSqr() < 1.0E-6) {
                    last = point;
                    continue;
                }
                across = across.normalize().scale(0.8);
                int a0 = (int) (150 * (1.0F - (n - 1) / (float) count));
                int a1 = (int) (150 * (1.0F - n / (float) count));
                Vec3[] corners = {last.subtract(across), point.subtract(across), point.add(across), last.add(across)};
                int[] colours = {a0 << 24 | EDGE, a1 << 24 | EDGE, a1 << 24 | EDGE, a0 << 24 | EDGE};
                for (int side = 0; side < 2; side++) {
                    for (int i = 0; i < 4; i++) {
                        int j = side == 0 ? i : 3 - i;
                        consumer.addVertex(matrix, (float) corners[j].x, (float) corners[j].y, (float) corners[j].z)
                                .setColor(colours[j]);
                    }
                }
            }
            last = point;
        }
    }

    /** A flat band between two edges, the first in one colour and alpha, the second in another, from both sides. */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1,
                             float x2, float z2, float x3, float z3, int first, int firstAlpha, int second,
                             int secondAlpha) {
        int a = firstAlpha << 24 | first;
        int b = secondAlpha << 24 | second;
        float[][] corners = {{x0, z0}, {x1, z1}, {x2, z2}, {x3, z3}};
        int[] colours = {a, a, b, b};
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) {
                int j = side == 0 ? i : 3 - i;
                consumer.addVertex(matrix, corners[j][0], 0.0F, corners[j][1]).setColor(colours[j]);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownBlade blade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
