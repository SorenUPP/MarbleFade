package com.example.marblefadegolem.shared.client;

import com.example.marblefadegolem.rodovia.item.BladeOfRodovia;
import com.example.marblefadegolem.shared.entity.RelicDrop;
import com.example.marblefadegolem.shared.registry.ModRegistries;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Draws a dropped weapon large and whole: turning end over end in the air, then the blade standing point down in
 * the ground and the breastplate upright on its hem.
 */
public class RelicDropRenderer extends EntityRenderer<RelicDrop> {
    private final ItemRenderer items;

    private RelicDropRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemRenderer();
        this.shadowRadius = 0.35F;
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ModRegistries.RELIC_DROP.get(), RelicDropRenderer::new));
    }

    @Override
    public void render(RelicDrop drop, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack stack = drop.getItem();
        boolean blade = stack.getItem() instanceof BladeOfRodovia;
        float spin = Mth.lerp(partial, drop.spinBefore, drop.spin);
        float settled = Mth.lerp(partial, drop.settledBefore, drop.settled);
        // Point down and leaning for the blade, upright and leaning a little for the breastplate
        float rest = blade ? 192.0F : -7.0F;
        float roll = spin + Mth.wrapDegrees(rest - spin) * settled * settled * (3.0F - 2.0F * settled);
        // A quiver that dies away as it lands
        roll += Mth.sin((drop.tickCount + partial) * 1.9F) * 7.0F * settled * (1.0F - settled);
        pose.pushPose();
        // The middle of it, high enough that the blade's point is just in the ground and the plate's hem just on it
        pose.translate(0.0F, blade ? 0.86F : 0.5F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees((drop.tickCount + partial) * 1.1F + drop.getId() * 47.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        float scale = blade ? 0.7F : 1.1F;
        pose.scale(scale, scale, scale);
        this.items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers,
                drop.level(), drop.getId());
        pose.popPose();
        super.render(drop, yaw, partial, pose, buffers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(RelicDrop drop) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
