package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.BarParts;
import com.example.marblefadegolem.thuylei.potential.TruePotential;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * In the dragon's shape a player's hearts give way to a small, blocky bar of its own at the foot of the screen, where
 * the hotbar would be: the dragon's eye in a square bronze medallion, burning brighter as their health runs low, and
 * crimson health in cubes, one for every tenth, that drains after each blow, flashes as it heals, and shows what
 * absorbs harm in gold over it.
 */
public class SerpentHealthBar {
    /** Drawn one texture pixel to one screen pixel. Must match tools/thuylei/make_serpent_hud.py. */
    private static final ResourceLocation BACK = BarParts.Theme.texture("thuylei", "serpent_back");
    private static final ResourceLocation FILL = BarParts.Theme.texture("thuylei", "serpent_fill");
    private static final ResourceLocation FRONT = BarParts.Theme.texture("thuylei", "serpent_front");
    private static final ResourceLocation EYE = BarParts.Theme.texture("thuylei", "serpent_eye");
    private static final ResourceLocation ARMOR = ResourceLocation.withDefaultNamespace("hud/armor_full");
    private static final int WIDTH = 120;
    private static final int HEIGHT = 13;
    private static final int BAR_X = 13;
    private static final int BAR_Y = 4;
    private static final int BAR_WIDTH = 100;
    private static final int BAR_HEIGHT = 5;
    /** How far up from the foot of the screen its foot sits. */
    private static final int RAISE = 6;
    private static final float LOW = 0.3F;
    private static final int TRAIL = 0xFFC89A78;
    private static final int GOLD = 0xFFF2C14E;

    private static float lastHealth = -1.0F;
    private static long healedAt;

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(VanillaGuiLayers.PLAYER_HEALTH,
                ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "serpent_health"), SerpentHealthBar::render));
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.gameMode == null
                || !minecraft.gameMode.canHurtPlayer() || !TruePotential.shifted(player)) {
            lastHealth = -1.0F;
            return;
        }
        long now = Util.getMillis();
        float max = Math.max(1.0F, player.getMaxHealth());
        float health = Mth.clamp(player.getHealth() / max, 0.0F, 1.0F);
        if (lastHealth >= 0.0F && player.getHealth() > lastHealth + 0.01F) {
            healedAt = now;
        }
        lastHealth = player.getHealth();
        float trail = BarParts.updateTrail(player.getUUID(), health, now);
        int x = graphics.guiWidth() / 2 - WIDTH / 2;
        int y = graphics.guiHeight() - RAISE - HEIGHT;
        int barX = x + BAR_X;
        int barY = y + BAR_Y;
        float time = player.tickCount + delta.getGameTimeDeltaPartialTick(false);
        boolean low = health <= LOW;

        RenderSystem.enableBlend();
        graphics.blit(BACK, x, y, WIDTH, HEIGHT, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        // What a blow has just taken off drains away after it
        int filled = Mth.ceil(health * BAR_WIDTH);
        int trailed = Mth.ceil(trail * BAR_WIDTH);
        if (trailed > filled) {
            graphics.fill(barX + filled, barY, barX + trailed, barY + BAR_HEIGHT, TRAIL);
        }
        if (filled > 0) {
            int width = BAR_X + filled;
            graphics.blit(FILL, x, y, width, HEIGHT, 0.0F, 0.0F, width, HEIGHT, WIDTH, HEIGHT);
            // Low, it throbs
            if (low) {
                int alpha = (int) (70 + 60 * Mth.sin(time * 0.35F));
                graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, alpha << 24 | 0xFF2020);
            }
            // Healing, it flashes
            float flash = 1.0F - (now - healedAt) / 350.0F;
            if (flash > 0.0F) {
                graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, (int) (flash * 120) << 24 | 0xFFE6C8);
            }
        }
        // What absorbs harm, in gold along the top
        float absorbing = Mth.clamp(player.getAbsorptionAmount() / max, 0.0F, 1.0F);
        if (absorbing > 0.0F) {
            graphics.fill(barX, barY, barX + Mth.ceil(absorbing * BAR_WIDTH), barY + 2, GOLD);
        }
        graphics.blit(FRONT, x, y, WIDTH, HEIGHT, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        // The eye smoulders, and burns once health runs low
        float glow = low ? 0.75F + 0.25F * Mth.sin(time * 0.5F) : 0.8F + 0.2F * Mth.sin(time * 0.08F);
        graphics.setColor(1.0F, 1.0F, 1.0F, glow);
        graphics.blit(EYE, x, y, WIDTH, HEIGHT, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        // Their health just over the bar, in the game's plain shadowed letters
        Font font = minecraft.font;
        String text = Mth.ceil(player.getHealth()) + " / " + Mth.ceil(player.getMaxHealth());
        int textY = y - font.lineHeight - 1;
        int textX = barX + BAR_WIDTH / 2 - font.width(text) / 2;
        graphics.drawString(font, text, textX, textY, low ? 0xFFFF5555 : 0xFFFFFFFF, true);
        int armour = player.getArmorValue();
        if (armour > 0) {
            int ax = textX + font.width(text) + 8;
            graphics.blitSprite(ARMOR, ax, textY - 1, 9, 9);
            graphics.drawString(font, String.valueOf(armour), ax + 11, textY, 0xFFFFFFFF, true);
        }
        RenderSystem.disableBlend();
    }
}
