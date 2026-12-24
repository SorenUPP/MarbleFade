package com.example.marblefadegolem.skills.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The client side of the skill tree: a button at the top left of the inventory that opens it. */
public final class SkillsClient {
    private static final int SIZE = 20;

    private SkillsClient() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (event.getScreen() instanceof InventoryScreen inventory) {
                event.addListener(new Open(inventory));
            }
        });
    }

    /** Sits just above the top left corner of the inventory, following it when the recipe book pushes it aside. */
    private static final class Open extends Button {
        private static final ItemStack ICON = new ItemStack(Items.EXPERIENCE_BOTTLE);
        private final InventoryScreen inventory;

        Open(InventoryScreen inventory) {
            super(inventory.getGuiLeft(), inventory.getGuiTop() - SIZE - 2, SIZE, SIZE, Component.empty(),
                    button -> Minecraft.getInstance().setScreen(new SkillTreeScreen()), DEFAULT_NARRATION);
            this.inventory = inventory;
            this.setTooltip(Tooltip.create(Component.literal("Skill Tree")));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            this.setX(this.inventory.getGuiLeft());
            this.setY(this.inventory.getGuiTop() - SIZE - 2);
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            graphics.renderItem(ICON, this.getX() + 2, this.getY() + 2);
        }
    }
}
