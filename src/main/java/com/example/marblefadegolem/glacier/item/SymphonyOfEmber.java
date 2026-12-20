package com.example.marblefadegolem.glacier.item;

import net.minecraft.world.level.Level;
import com.example.marblefadegolem.shared.entity.RelicDrop;
import com.example.marblefadegolem.MarbleFadeGolem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A black dragon's breastplate, wings and all. Its wearer can call down the barrage, see {@link AirStrike}. */
public class SymphonyOfEmber extends ArmorItem {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "textures/entity/glacier/symphony.png");

    public SymphonyOfEmber(Holder<ArmorMaterial> material, Properties properties) {
        super(material, ArmorItem.Type.CHESTPLATE, properties);
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer,
            boolean innerModel) {
        return TEXTURE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.marblefadegolem.symphony_of_ember.hint").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return true;
    }

    /** Dropped, it falls as a thing with weight. */
    @Override
    public Entity createEntity(Level level, Entity location, ItemStack stack) {
        return RelicDrop.from(level, location);
    }
}
