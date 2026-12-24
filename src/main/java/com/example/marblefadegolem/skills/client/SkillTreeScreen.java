package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.skills.Branch;
import com.example.marblefadegolem.skills.Skill;
import com.example.marblefadegolem.skills.Skills;
import com.example.marblefadegolem.skills.ability.Ability;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The skill tree, laid out like the advancements screen: a tab for each branch along the top, the branch's tree on the
 * face of a block beneath, each skill in an advancement frame joined to the one it grows from, and beside it a page on
 * the chosen skill, with what it does, what it costs, the key it is cast with and a button to unlock it. Along the
 * bottom, how far through the branch the player is and the levels they have to spend.
 */
public class SkillTreeScreen extends Screen {
    private static final int WIDTH = 404;
    private static final int HEIGHT = 210;
    /** The tree, on the left. */
    private static final int TREE_X = 8;
    private static final int TREE_Y = 20;
    private static final int TREE_W = 214;
    private static final int TREE_H = 164;
    /** The page on the chosen skill, on the right. */
    private static final int PAGE_X = 228;
    private static final int PAGE_Y = 20;
    private static final int PAGE_W = 168;
    private static final int PAGE_H = 164;
    private static final int NODE = 26;
    private static final int COLUMN_GAP = 66;
    private static final int TIER_GAP = 52;
    private static final int TAB_W = 28;
    private static final int TAB_H = 32;

    private static final int GOLD = 0xFFFFD24A;
    private static final int GREEN = 0xFF7CFC6A;
    private static final int TEXT = 0xFF404040;
    private static final int PALE = 0xFFE0DCE8;
    private static final int DIM = 0xFF8C8898;

    private static final ResourceLocation XP_BACK = ResourceLocation.withDefaultNamespace("hud/experience_bar_background");
    private static final ResourceLocation XP_FILL = ResourceLocation.withDefaultNamespace("hud/experience_bar_progress");

    /** The branch shown, and the skill chosen in each, kept while the game runs. */
    private static Branch shown = Branch.SWORD;
    private static final Map<Branch, String> CHOSEN = new EnumMap<>(Branch.class);

    private int left;
    private int top;
    private Button unlock;
    /** Ticks since the screen opened, or the branch was changed, for the tree to grow in. */
    private int age;
    private int opened;
    /** How far down the chosen skill's description is scrolled, in lines. */
    private int scroll;
    /** The skills the player had last tick, to see which are new. */
    private final Set<String> had = new HashSet<>(Skills.known());
    private final List<Spark> sparks = new ArrayList<>();
    /** Each skill just unlocked, and when, for the flare about it. */
    private final Map<String, Integer> flares = new java.util.HashMap<>();
    private final RandomSource random = RandomSource.create();

    /** A spark thrown off a skill being unlocked. */
    private static final class Spark {
        float x;
        float y;
        float lastX;
        float lastY;
        float vx;
        float vy;
        int life;
        final int maxLife;
        final int colour;

        Spark(float x, float y, float vx, float vy, int life, int colour) {
            this.x = this.lastX = x;
            this.y = this.lastY = y;
            this.vx = vx;
            this.vy = vy;
            this.life = this.maxLife = life;
            this.colour = colour;
        }
    }

    public SkillTreeScreen() {
        super(Component.literal("Skill Tree"));
    }

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = Math.max(TAB_H - 4, (this.height - HEIGHT) / 2 + 12);
        this.unlock = this.addRenderableWidget(Button.builder(Component.literal("Unlock"), button -> this.buy())
                .bounds(this.left + PAGE_X + 6, this.top + PAGE_Y + PAGE_H - 25, PAGE_W - 12, 20).build());
        this.refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Back to the inventory it was opened from. */
    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
        } else {
            super.onClose();
        }
    }

    @Override
    public void tick() {
        this.age++;
        LocalPlayer player = this.player();
        if (player == null) {
            return;
        }
        // Newly unlocked: a flare and sparks about it
        for (String id : Skills.known()) {
            if (this.had.add(id)) {
                Skill skill = Skills.get(id);
                if (skill != null && skill.branch() == shown) {
                    this.burst(skill);
                }
            }
        }
        for (Iterator<Spark> it = this.sparks.iterator(); it.hasNext(); ) {
            Spark spark = it.next();
            spark.lastX = spark.x;
            spark.lastY = spark.y;
            spark.x += spark.vx;
            spark.y += spark.vy;
            spark.vx *= 0.9F;
            spark.vy = spark.vy * 0.9F + 0.12F;
            if (--spark.life <= 0) {
                it.remove();
            }
        }
        this.flares.values().removeIf(at -> this.age - at > 20);
        this.refresh();
    }

    private void burst(Skill skill) {
        float x = this.nodeX(skill) + NODE / 2.0F;
        float y = this.nodeY(skill) + NODE / 2.0F;
        for (int i = 0; i < 40; i++) {
            float a = this.random.nextFloat() * Mth.TWO_PI;
            float speed = 1.5F + this.random.nextFloat() * 3.5F;
            int colour = this.random.nextInt(3) == 0 ? 0xFFFFFFFF : this.random.nextBoolean() ? GOLD : 0xFFFFA020;
            this.sparks.add(new Spark(x, y, Mth.cos(a) * speed, Mth.sin(a) * speed - 1.0F,
                    12 + this.random.nextInt(14), colour));
        }
        this.flares.put(skill.id(), this.age);
        if (this.minecraft != null && skill.tier() >= 2) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    1.0F, 0.6F));
        }
    }

    @Nullable
    private LocalPlayer player() {
        return this.minecraft == null ? null : this.minecraft.player;
    }

    @Nullable
    private Skill chosen() {
        String id = CHOSEN.get(shown);
        Skill skill = id == null ? null : Skills.get(id);
        return skill != null && skill.branch() == shown ? skill : null;
    }

    /** The unlock button, set to what can be done with the chosen skill. */
    private void refresh() {
        LocalPlayer player = this.player();
        Skill skill = this.chosen();
        if (this.unlock == null) {
            return;
        }
        if (player == null || skill == null) {
            this.unlock.visible = false;
            return;
        }
        this.unlock.visible = true;
        if (Skills.has(player, skill)) {
            this.unlock.active = false;
            this.unlock.setMessage(Component.literal("Unlocked").withStyle(ChatFormatting.GOLD));
        } else if (!Skills.open(player, skill)) {
            this.unlock.active = false;
            this.unlock.setMessage(Component.literal("Locked"));
        } else if (!Skills.affords(player, skill)) {
            this.unlock.active = false;
            this.unlock.setMessage(Component.literal("Need " + skill.cost() + " levels"));
        } else {
            this.unlock.active = true;
            this.unlock.setMessage(Component.literal("Unlock: " + skill.cost() + " levels")
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    private void buy() {
        LocalPlayer player = this.player();
        Skill skill = this.chosen();
        if (player != null && skill != null && Skills.open(player, skill) && Skills.affords(player, skill)) {
            Skills.request(skill);
        }
    }

    // Drawing

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        LocalPlayer player = this.player();
        if (player == null) {
            return;
        }
        float time = this.age + partialTick;
        // Rising into place as it opens
        float rise = (1.0F - ease(Math.min(1.0F, time / 5.0F))) * 12.0F;
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, rise, 0.0F);
        this.tabs(graphics, mouseX, mouseY, false);
        this.window(graphics, this.left, this.top, WIDTH, HEIGHT);
        this.tabs(graphics, mouseX, mouseY, true);
        List<Skill> skills = this.branchSkills();
        int owned = (int) skills.stream().filter(skill -> Skills.has(player, skill)).count();
        graphics.drawString(this.font, this.title, this.left + 8, this.top + 7, TEXT, false);
        Component progress = Component.literal(shown.title() + "  " + owned + "/" + skills.size());
        graphics.drawString(this.font, progress, this.left + WIDTH - 8 - this.font.width(progress), this.top + 7, TEXT,
                false);
        this.tree(graphics, player, skills, mouseX, mouseY, time);
        this.page(graphics, player, time);
        this.footer(graphics, player, owned, skills.size(), time);
        graphics.pose().popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        LocalPlayer player = this.player();
        if (player == null) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        for (Spark spark : this.sparks) {
            float x = Mth.lerp(partialTick, spark.lastX, spark.x);
            float y = Mth.lerp(partialTick, spark.lastY, spark.y);
            int alpha = (int) (255 * Mth.clamp(spark.life / (float) spark.maxLife * 1.5F, 0.0F, 1.0F));
            int colour = alpha << 24 | (spark.colour & 0xFFFFFF);
            int size = spark.life > spark.maxLife / 2 ? 2 : 1;
            graphics.fill((int) x, (int) y, (int) x + size, (int) y + size, colour);
        }
        graphics.pose().popPose();
        Skill hovered = this.nodeAt(mouseX, mouseY);
        if (hovered != null) {
            graphics.renderComponentTooltip(this.font, this.brief(player, hovered), mouseX, mouseY);
        } else {
            Branch tab = this.tabAt(mouseX, mouseY);
            if (tab != null) {
                List<Skill> skills = this.skillsOf(tab);
                int owned = (int) skills.stream().filter(skill -> Skills.has(player, skill)).count();
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal(tab.title()).withStyle(style -> style.withColor(tab.colour() & 0xFFFFFF)));
                lines.add(Component.literal(owned + " / " + skills.size() + " unlocked").withStyle(ChatFormatting.GRAY));
                graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            }
        }
    }

    /** A window in the game's own grey, bevelled light above and dark below, its corners rounded off. */
    private void window(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.fill(x + 2, y, x + w - 2, y + 1, 0xFF000000);
        graphics.fill(x + 2, y + h - 1, x + w - 2, y + h, 0xFF000000);
        graphics.fill(x, y + 2, x + 1, y + h - 2, 0xFF000000);
        graphics.fill(x + w - 1, y + 2, x + w, y + h - 2, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + 2, y + 2, 0xFF000000);
        graphics.fill(x + w - 2, y + 1, x + w - 1, y + 2, 0xFF000000);
        graphics.fill(x + 1, y + h - 2, x + 2, y + h - 1, 0xFF000000);
        graphics.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, 0xFF000000);
        graphics.fill(x + 1, y + 2, x + w - 1, y + h - 2, 0xFFC6C6C6);
        graphics.fill(x + 2, y + 1, x + w - 2, y + h - 1, 0xFFC6C6C6);
        graphics.fill(x + 2, y + 2, x + w - 3, y + 4, 0xFFFFFFFF);
        graphics.fill(x + 2, y + 2, x + 4, y + h - 3, 0xFFFFFFFF);
        graphics.fill(x + 3, y + h - 4, x + w - 2, y + h - 2, 0xFF555555);
        graphics.fill(x + w - 4, y + 3, x + w - 2, y + h - 2, 0xFF555555);
    }

    /** A hollow sunk into the window, dark above and light below. */
    private static void inset(GuiGraphics graphics, int x, int y, int w, int h, int fill) {
        graphics.fill(x - 1, y - 1, x + w, y, 0xFF373737);
        graphics.fill(x - 1, y - 1, x, y + h, 0xFF373737);
        graphics.fill(x, y + h, x + w + 1, y + h + 1, 0xFFFFFFFF);
        graphics.fill(x + w, y, x + w + 1, y + h + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + w, y + h, fill);
    }

    private void tabs(GuiGraphics graphics, int mouseX, int mouseY, boolean selected) {
        Branch[] branches = Branch.values();
        for (Branch branch : branches) {
            if ((branch == shown) != selected) {
                continue;
            }
            int x = this.tabX(branch);
            int y = this.top - TAB_H + 4;
            String place = branch.ordinal() == 0 ? "left" : branch.ordinal() == branches.length - 1 ? "right" : "middle";
            ResourceLocation sprite = ResourceLocation.withDefaultNamespace("advancements/tab_above_" + place
                    + (selected ? "_selected" : ""));
            graphics.blitSprite(sprite, x, y, TAB_W, TAB_H);
            boolean over = this.tabAt(mouseX, mouseY) == branch;
            graphics.renderItem(new ItemStack(branch.icon()), x + 6, y + 9 + (over && !selected ? -1 : 0));
        }
    }

    /** The branch's tree, on the face of its block. */
    private void tree(GuiGraphics graphics, LocalPlayer player, List<Skill> skills, int mouseX, int mouseY,
                      float time) {
        int x0 = this.left + TREE_X;
        int y0 = this.top + TREE_Y;
        inset(graphics, x0, y0, TREE_W, TREE_H, 0xFF000000);
        graphics.enableScissor(x0, y0, x0 + TREE_W, y0 + TREE_H);
        ResourceLocation block = ResourceLocation.withDefaultNamespace("textures/block/" + shown.background() + ".png");
        // Drifting slowly, the way the advancement backgrounds can be dragged
        int drift = (int) (time * 0.25F) % 16;
        for (int x = x0 - 16; x < x0 + TREE_W; x += 16) {
            for (int y = y0 - 16; y < y0 + TREE_H; y += 16) {
                graphics.blit(block, x + drift, y + drift, 0.0F, 0.0F, 16, 16, 16, 16);
            }
        }
        graphics.fill(x0, y0, x0 + TREE_W, y0 + TREE_H, 0xA8000000);
        graphics.fillGradient(x0, y0, x0 + TREE_W, y0 + 24, 0xC0000000, 0x00000000);
        graphics.fillGradient(x0, y0 + TREE_H - 24, x0 + TREE_W, y0 + TREE_H, 0x00000000, 0xC0000000);
        // The tiers down the side, numbered as the enchanting table numbers its levels
        int tiers = skills.stream().mapToInt(Skill::tier).max().orElse(0);
        for (int tier = 0; tier <= tiers && tier < 3; tier++) {
            int y = y0 + 18 + tier * TIER_GAP + 5;
            graphics.blitSprite(ResourceLocation.withDefaultNamespace("container/enchanting_table/level_" + (tier + 1)),
                    x0 + 5, y, 16, 16);
            graphics.fill(x0 + 24, y + 8, x0 + TREE_W - 6, y + 9, 0x18FFFFFF);
        }
        // The joins first, so the frames sit over them
        for (Skill skill : skills) {
            Skill parent = skill.parent() == null ? null : Skills.get(skill.parent());
            if (parent != null && parent.branch() == shown) {
                this.join(graphics, player, parent, skill, time);
            }
        }
        Skill chosen = this.chosen();
        for (Skill skill : skills) {
            this.node(graphics, player, skill, skill == chosen, this.nodeAt(mouseX, mouseY) == skill, time);
        }
        graphics.disableScissor();
    }

    /**
     * A join from a skill down to one it leads to, the way the advancements screen joins them: a black line with a
     * bright one down its middle, white where the way is open, gold where both are had, a spark running down it.
     */
    private void join(GuiGraphics graphics, LocalPlayer player, Skill parent, Skill child, float time) {
        int x0 = this.nodeX(parent) + NODE / 2;
        int y0 = this.nodeY(parent) + NODE - 3;
        int x1 = this.nodeX(child) + NODE / 2;
        int y1 = this.nodeY(child) + 3;
        int mid = (y0 + y1) / 2;
        boolean had = Skills.has(player, child);
        boolean open = Skills.has(player, parent);
        int inner = had ? GOLD : open ? 0xFFFFFFFF : 0xFF4A4A52;
        for (int pass = 0; pass < 2; pass++) {
            int w = pass == 0 ? 2 : 0;
            int colour = pass == 0 ? 0xFF000000 : inner;
            graphics.fill(x0 - w, y0, x0 + 1 + w, mid + 1 + w, colour);
            graphics.fill(Math.min(x0, x1) - w, mid - w, Math.max(x0, x1) + 1 + w, mid + 1 + w, colour);
            graphics.fill(x1 - w, mid - w, x1 + 1 + w, y1, colour);
        }
        if (had || open) {
            // A light running down it
            int length = (mid - y0) + Math.abs(x1 - x0) + (y1 - mid);
            float k = ((time * (had ? 1.6F : 1.0F) + (x0 * 7 + x1 * 3)) % (length + 30.0F)) - 15.0F;
            for (int trail = 0; trail < 6; trail++) {
                float d = k - trail * 1.5F;
                if (d < 0.0F || d > length) {
                    continue;
                }
                int px;
                int py;
                if (d < mid - y0) {
                    px = x0;
                    py = (int) (y0 + d);
                } else if (d < mid - y0 + Math.abs(x1 - x0)) {
                    px = (int) (x0 + Math.signum(x1 - x0) * (d - (mid - y0)));
                    py = mid;
                } else {
                    px = x1;
                    py = (int) (mid + d - (mid - y0) - Math.abs(x1 - x0));
                }
                int alpha = 255 - trail * 40;
                graphics.fill(px - 1, py - 1, px + 2, py + 2, alpha << 24 | (had ? 0xFFF4B0 : 0xD8F0FF));
            }
        }
    }

    /** A skill in its frame: plain for the first tier, rounded for the second, spiked for the third. */
    private void node(GuiGraphics graphics, LocalPlayer player, Skill skill, boolean chosen, boolean over,
                      float time) {
        int x = this.nodeX(skill);
        int y = this.nodeY(skill);
        // Growing in tier by tier as the tree opens
        float grow = ease((time - this.opened - skill.tier() * 3.0F) / 5.0F);
        if (grow <= 0.0F) {
            return;
        }
        boolean had = Skills.has(player, skill);
        boolean open = Skills.open(player, skill);
        boolean ready = open && Skills.affords(player, skill);
        graphics.pose().pushPose();
        float cx = x + NODE / 2.0F;
        float cy = y + NODE / 2.0F;
        float scale = grow * (over ? 1.08F : 1.0F);
        graphics.pose().translate(cx, cy, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.pose().translate(-cx, -cy, 0.0F);
        if (ready) {
            // Can be had now: a green light breathing behind it
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.25F);
            for (int ring = 3; ring >= 1; ring--) {
                int alpha = (int) ((40 + 50 * pulse) / ring);
                graphics.fill(x - ring * 2, y - ring * 2, x + NODE + ring * 2, y + NODE + ring * 2,
                        alpha << 24 | (GREEN & 0xFFFFFF));
            }
        }
        Integer flare = this.flares.get(skill.id());
        if (flare != null) {
            // Just unlocked: rings of light thrown out from it
            float k = (this.age - flare + (time - (int) time)) / 20.0F;
            for (int ring = 0; ring < 2; ring++) {
                float r = k - ring * 0.2F;
                if (r <= 0.0F || r >= 1.0F) {
                    continue;
                }
                int spread = (int) (2 + ease(r) * 26);
                int alpha = (int) (230 * (1.0F - r));
                outline(graphics, x - spread, y - spread, x + NODE + spread, y + NODE + spread,
                        alpha << 24 | 0xFFE890);
            }
        }
        String frame = switch (skill.tier()) {
            case 0 -> "task";
            case 1 -> "goal";
            default -> "challenge";
        };
        graphics.blitSprite(ResourceLocation.withDefaultNamespace("advancements/" + frame + "_frame_"
                + (had ? "obtained" : "unobtained")), x, y, NODE, NODE);
        graphics.renderItem(new ItemStack(skill.icon()), x + 5, y + 5);
        graphics.pose().translate(0.0F, 0.0F, 200.0F);
        if (!had && !open) {
            // Still locked behind the skill it grows from: darkened
            graphics.fill(x + 3, y + 3, x + NODE - 3, y + NODE - 3, 0xB0000000);
        }
        if (skill.ability() >= 0) {
            String key = AbilityClient.keyName(skill.ability());
            key = key.length() > 1 ? key.substring(0, 1) : key;
            graphics.drawString(this.font, key, x + NODE - this.font.width(key) - 1, y + NODE - 8,
                    had ? 0xFFFFE070 : 0xFFB0B0B0, true);
        }
        if (chosen) {
            // Chosen: corners closing in and out about it
            int gap = 2 + (int) (Mth.sin(time * 0.3F) * 1.5F + 1.5F);
            int c = 0xFFFFFFFF;
            int l = 5;
            int ax = x - gap;
            int ay = y - gap;
            int bx = x + NODE + gap;
            int by = y + NODE + gap;
            graphics.fill(ax, ay, ax + l, ay + 1, c);
            graphics.fill(ax, ay, ax + 1, ay + l, c);
            graphics.fill(bx - l, ay, bx, ay + 1, c);
            graphics.fill(bx - 1, ay, bx, ay + l, c);
            graphics.fill(ax, by - 1, ax + l, by, c);
            graphics.fill(ax, by - l, ax + 1, by, c);
            graphics.fill(bx - l, by - 1, bx, by, c);
            graphics.fill(bx - 1, by - l, bx, by, c);
        }
        graphics.pose().popPose();
    }

    /** The page on the chosen skill, or with none chosen, on the branch. */
    private void page(GuiGraphics graphics, LocalPlayer player, float time) {
        int x0 = this.left + PAGE_X;
        int y0 = this.top + PAGE_Y;
        inset(graphics, x0, y0, PAGE_W, PAGE_H, 0xFF17151D);
        graphics.fillGradient(x0, y0, x0 + PAGE_W, y0 + 36, (shown.colour() & 0xFFFFFF) | 0x30000000, 0x00000000);
        Skill skill = this.chosen();
        int textW = PAGE_W - 12;
        if (skill == null) {
            graphics.renderItem(new ItemStack(shown.icon()), x0 + 8, y0 + 8);
            graphics.drawString(this.font, Component.literal(shown.title()).withStyle(ChatFormatting.BOLD), x0 + 30,
                    y0 + 9, shown.colour(), true);
            graphics.drawString(this.font, "Branch", x0 + 30, y0 + 20, DIM, false);
            int y = y0 + 40;
            for (FormattedCharSequence line : this.font.split(Component.literal(shown.description()), textW)) {
                graphics.drawString(this.font, line, x0 + 6, y, PALE, false);
                y += 10;
            }
            y += 6;
            List<Skill> skills = this.branchSkills();
            int spent = skills.stream().filter(s -> Skills.has(player, s)).mapToInt(Skill::cost).sum();
            int abilities = (int) skills.stream().filter(s -> s.ability() >= 0).count();
            graphics.drawString(this.font, "Skills: " + skills.size() + "  (" + abilities + " abilities)", x0 + 6, y,
                    DIM, false);
            graphics.drawString(this.font, "Levels spent: " + spent, x0 + 6, y + 11, DIM, false);
            float blink = 0.5F + 0.5F * Mth.sin(time * 0.15F);
            int alpha = (int) (120 + 120 * blink);
            graphics.drawCenteredString(this.font, "Choose a skill in the tree", x0 + PAGE_W / 2,
                    y0 + PAGE_H - 16, alpha << 24 | 0xFFFF80);
            return;
        }
        boolean had = Skills.has(player, skill);
        boolean open = Skills.open(player, skill);
        boolean affords = Skills.affords(player, skill);
        // Its frame and icon, its name and what kind of skill it is
        String frame = skill.tier() == 0 ? "task" : skill.tier() == 1 ? "goal" : "challenge";
        graphics.blitSprite(ResourceLocation.withDefaultNamespace("advancements/" + frame + "_frame_"
                + (had ? "obtained" : "unobtained")), x0 + 4, y0 + 4, NODE, NODE);
        graphics.renderItem(new ItemStack(skill.icon()), x0 + 9, y0 + 9);
        graphics.drawString(this.font, Component.literal(skill.name()).withStyle(ChatFormatting.BOLD), x0 + 34,
                y0 + 7, had ? GOLD : 0xFFFFFFFF, true);
        String kind = (skill.ability() >= 0 ? "Ability" : skill.branch() == Branch.SWORD ? "Passive" : "Skill")
                + "  \u00b7  Tier " + roman(skill.tier() + 1);
        graphics.drawString(this.font, kind, x0 + 34, y0 + 18, DIM, false);
        Component state = had ? Component.literal("\u2714 Unlocked").withStyle(ChatFormatting.GOLD)
                : !open ? Component.literal("\u2716 Locked").withStyle(ChatFormatting.DARK_RED)
                : affords ? Component.literal("\u2726 Ready to unlock").withStyle(ChatFormatting.GREEN)
                : Component.literal("\u2726 Not enough levels").withStyle(ChatFormatting.GRAY);
        graphics.drawString(this.font, state, x0 + 6, y0 + 34, 0xFFFFFFFF, true);
        graphics.fill(x0 + 5, y0 + 45, x0 + PAGE_W - 5, y0 + 46, 0x40FFFFFF);
        // What it does, scrolling if it runs long
        List<FormattedCharSequence> lines = this.font.split(Component.literal(skill.description()), textW);
        int top = y0 + 50;
        int bottom = y0 + PAGE_H - 52;
        int shownLines = (bottom - top) / 10;
        this.scroll = Mth.clamp(this.scroll, 0, Math.max(0, lines.size() - shownLines));
        for (int i = 0; i < shownLines && i + this.scroll < lines.size(); i++) {
            graphics.drawString(this.font, lines.get(i + this.scroll), x0 + 6, top + i * 10, PALE, false);
        }
        if (lines.size() > shownLines) {
            // A bar showing where in it the page is
            int track = bottom - top;
            int thumb = Math.max(8, track * shownLines / lines.size());
            int at = top + (track - thumb) * this.scroll / Math.max(1, lines.size() - shownLines);
            graphics.fill(x0 + PAGE_W - 4, top, x0 + PAGE_W - 2, bottom, 0x30FFFFFF);
            graphics.fill(x0 + PAGE_W - 4, at, x0 + PAGE_W - 2, at + thumb, 0xA0FFFFFF);
        }
        // What it costs, how it is cast and what it needs
        graphics.fill(x0 + 5, bottom + 2, x0 + PAGE_W - 5, bottom + 3, 0x40FFFFFF);
        int row = bottom + 6;
        Ability ability = Ability.byId(skill.ability());
        if (ability != null) {
            graphics.drawString(this.font, Component.literal("Key ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(AbilityClient.keyName(skill.ability())).withStyle(ChatFormatting.YELLOW)),
                    x0 + 6, row, 0xFFFFFFFF, false);
            Component cooldown = Component.literal("Cooldown ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(seconds(ability.cooldown())).withStyle(ChatFormatting.AQUA));
            graphics.drawString(this.font, cooldown, x0 + PAGE_W - 6 - this.font.width(cooldown), row, 0xFFFFFFFF,
                    false);
        } else {
            graphics.drawString(this.font, Component.literal("Always active").withStyle(ChatFormatting.GRAY), x0 + 6,
                    row, 0xFFFFFFFF, false);
        }
        row += 11;
        Skill parent = skill.parent() == null ? null : Skills.get(skill.parent());
        Component needs = parent == null ? Component.literal("No requirement").withStyle(ChatFormatting.DARK_GRAY)
                : Component.literal((Skills.has(player, parent) ? "\u2714 " : "\u2716 ") + parent.name())
                .withStyle(Skills.has(player, parent) ? ChatFormatting.DARK_GREEN : ChatFormatting.RED);
        graphics.drawString(this.font, needs, x0 + 6, row, 0xFFFFFFFF, false);
        // The cost, beside an orb
        Component cost = Component.literal(String.valueOf(skill.cost()))
                .withStyle(had ? ChatFormatting.GOLD : affords ? ChatFormatting.GREEN : ChatFormatting.RED);
        int cw = this.font.width(cost);
        int ox = x0 + PAGE_W - 6 - cw - 11;
        orb(graphics, ox, row, time);
        graphics.drawString(this.font, cost, ox + 11, row, 0xFFFFFFFF, true);
    }

    private static void outline(GuiGraphics graphics, int x0, int y0, int x1, int y1, int colour) {
        graphics.fill(x0, y0, x1, y0 + 1, colour);
        graphics.fill(x0, y1 - 1, x1, y1, colour);
        graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, colour);
        graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, colour);
    }

    /** A little experience orb, gleaming. */
    private static void orb(GuiGraphics graphics, int x, int y, float time) {
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.3F);
        int light = 0xFF000000 | (int) Mth.lerp(pulse, 0xA0, 0xE0) << 16 | 0xFF << 8 | 0x40;
        graphics.fill(x + 2, y, x + 6, y + 8, 0xFF3A6A10);
        graphics.fill(x, y + 2, x + 8, y + 6, 0xFF3A6A10);
        graphics.fill(x + 1, y + 1, x + 7, y + 7, 0xFF3A6A10);
        graphics.fill(x + 2, y + 1, x + 6, y + 7, light);
        graphics.fill(x + 1, y + 2, x + 7, y + 6, light);
        graphics.fill(x + 2, y + 2, x + 4, y + 4, 0xFFFFFFC0);
    }

    /** How far through the branch they are, and their experience bar with the levels they have to spend. */
    private void footer(GuiGraphics graphics, LocalPlayer player, int owned, int total, float time) {
        int y = this.top + HEIGHT - 22;
        int x0 = this.left + TREE_X;
        graphics.drawString(this.font, "Mastery", x0, y, TEXT, false);
        int barX = x0 + this.font.width("Mastery") + 6;
        int barW = TREE_W - (barX - x0) - 30;
        inset(graphics, barX, y + 1, barW, 6, 0xFF2A2830);
        int fill = total == 0 ? 0 : barW * owned / total;
        if (fill > 0) {
            int colour = shown.colour();
            graphics.fill(barX, y + 1, barX + fill, y + 7, colour);
            graphics.fill(barX, y + 1, barX + fill, y + 3, 0x60FFFFFF);
            // A gleam running along it
            int gleam = (int) (time * 3.0F) % (barW + 40) - 20;
            if (gleam > 0 && gleam < fill) {
                graphics.fill(barX + gleam, y + 1, barX + Math.min(fill, gleam + 4), y + 7, 0x90FFFFFF);
            }
        }
        String count = owned + "/" + total;
        graphics.drawString(this.font, count, x0 + TREE_W - this.font.width(count), y, TEXT, false);
        // The experience bar, as over the hotbar
        int xpX = this.left + PAGE_X;
        int xpY = y + 3;
        graphics.blitSprite(XP_BACK, xpX, xpY, PAGE_W, 5);
        int progress = (int) (player.experienceProgress * PAGE_W);
        if (progress > 0) {
            graphics.enableScissor(xpX, xpY, xpX + progress, xpY + 5);
            graphics.blitSprite(XP_FILL, xpX, xpY, PAGE_W, 5);
            graphics.disableScissor();
        }
        String level = String.valueOf(player.experienceLevel);
        int lx = xpX + (PAGE_W - this.font.width(level)) / 2;
        int ly = xpY - 8;
        graphics.drawString(this.font, level, lx + 1, ly, 0xFF000000, false);
        graphics.drawString(this.font, level, lx - 1, ly, 0xFF000000, false);
        graphics.drawString(this.font, level, lx, ly + 1, 0xFF000000, false);
        graphics.drawString(this.font, level, lx, ly - 1, 0xFF000000, false);
        graphics.drawString(this.font, level, lx, ly, 0xFF80FF20, false);
        graphics.drawString(this.font, "Levels", xpX, ly, TEXT, false);
    }

    // Where things are

    private int tabX(Branch branch) {
        return this.left + 4 + branch.ordinal() * (TAB_W + 4);
    }

    @Nullable
    private Branch tabAt(double mouseX, double mouseY) {
        for (Branch branch : Branch.values()) {
            int x = this.tabX(branch);
            if (mouseX >= x && mouseX < x + TAB_W && mouseY >= this.top - TAB_H + 4 && mouseY < this.top) {
                return branch;
            }
        }
        return null;
    }

    private List<Skill> branchSkills() {
        return this.skillsOf(shown);
    }

    private List<Skill> skillsOf(Branch branch) {
        List<Skill> skills = new ArrayList<>();
        for (Skill skill : Skills.all()) {
            if (skill.branch() == branch) {
                skills.add(skill);
            }
        }
        return skills;
    }

    private int nodeX(Skill skill) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (Skill other : this.skillsOf(skill.branch())) {
            min = Math.min(min, other.column());
            max = Math.max(max, other.column());
        }
        float middle = (min + max) / 2.0F;
        return this.left + TREE_X + 12 + (TREE_W - 12) / 2 - NODE / 2 + Math.round((skill.column() - middle) * COLUMN_GAP);
    }

    private int nodeY(Skill skill) {
        return this.top + TREE_Y + 18 + skill.tier() * TIER_GAP;
    }

    @Nullable
    private Skill nodeAt(double mouseX, double mouseY) {
        if (mouseX < this.left + TREE_X || mouseX >= this.left + TREE_X + TREE_W || mouseY < this.top + TREE_Y
                || mouseY >= this.top + TREE_Y + TREE_H) {
            return null;
        }
        for (Skill skill : this.branchSkills()) {
            int x = this.nodeX(skill);
            int y = this.nodeY(skill);
            if (mouseX >= x && mouseX < x + NODE && mouseY >= y && mouseY < y + NODE) {
                return skill;
            }
        }
        return null;
    }

    /** The few lines shown on pointing at a skill. */
    private List<Component> brief(LocalPlayer player, Skill skill) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(skill.name()).withStyle(style -> style.withColor(
                Skills.has(player, skill) ? GOLD & 0xFFFFFF : 0xFFFFFF)));
        if (Skills.has(player, skill)) {
            lines.add(Component.literal("Unlocked").withStyle(ChatFormatting.GOLD));
        } else if (!Skills.open(player, skill)) {
            Skill parent = skill.parent() == null ? null : Skills.get(skill.parent());
            lines.add(Component.literal("Requires " + (parent == null ? "?" : parent.name()))
                    .withStyle(ChatFormatting.DARK_RED));
        } else {
            lines.add(Component.literal(skill.cost() + " levels")
                    .withStyle(Skills.affords(player, skill) ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        if (skill.ability() >= 0) {
            lines.add(Component.literal("Press " + AbilityClient.keyName(skill.ability()) + " with a sword")
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        return lines;
    }

    // Input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        LocalPlayer player = this.player();
        if (button != 0 || player == null) {
            return false;
        }
        Branch tab = this.tabAt(mouseX, mouseY);
        if (tab != null) {
            if (tab != shown) {
                this.show(tab);
            }
            return true;
        }
        Skill skill = this.nodeAt(mouseX, mouseY);
        if (skill != null) {
            if (this.chosen() == skill && Skills.open(player, skill) && Skills.affords(player, skill)) {
                // Clicked again once chosen: unlock it
                this.buy();
            } else {
                CHOSEN.put(shown, skill.id());
                this.scroll = 0;
                this.click(skill.tier() == 0 ? 1.2F : skill.tier() == 1 ? 1.35F : 1.5F);
            }
            this.refresh();
            return true;
        }
        if (mouseX >= this.left + TREE_X && mouseX < this.left + TREE_X + TREE_W && mouseY >= this.top + TREE_Y
                && mouseY < this.top + TREE_Y + TREE_H && CHOSEN.remove(shown) != null) {
            // Clicked on the bare tree: back to the branch's page
            this.click(0.8F);
            this.refresh();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= this.left + PAGE_X && mouseX < this.left + PAGE_X + PAGE_W) {
            this.scroll -= (int) Math.signum(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        Branch[] branches = Branch.values();
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            int step = keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1;
            this.show(branches[Math.floorMod(shown.ordinal() + step, branches.length)]);
            return true;
        }
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + branches.length) {
            this.show(branches[keyCode - GLFW.GLFW_KEY_1]);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void show(Branch branch) {
        shown = branch;
        this.opened = this.age;
        this.scroll = 0;
        this.sparks.clear();
        this.click(1.0F);
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
        }
        this.refresh();
    }

    private void click(float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
        }
    }

    private static String seconds(int ticks) {
        float s = ticks / 20.0F;
        return s == Math.floor(s) ? (int) s + "s" : String.format("%.1fs", s);
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> String.valueOf(n);
        };
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }
}
