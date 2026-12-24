package com.example.marblefadegolem.skills;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The paths a player can grow along, each a tree of its own in the skill tree. */
public enum Branch {
    SWORD("Sword Mastery", "The way of the blade: sword forms, thrown blades, counters and combos.", Items.IRON_SWORD,
            0xFFD8D8E0, "deepslate_tiles"),
    MOVEMENT("Movement", "Fleet of foot: run faster, leap higher, land softer.", Items.FEATHER, 0xFF8FE3A8,
            "moss_block"),
    ARCHERY("Archery", "Every arrow true: deadlier shots that mark their prey.", Items.BOW, 0xFFE8C07A,
            "spruce_planks"),
    MAGIC("Magic", "Arcane study: learn faster, ward off spells, mend.", Items.ENCHANTED_BOOK, 0xFFB48CFF,
            "amethyst_block"),
    DARKNESS("Darkness Bending", "Bend the dark: see in it, hide in it, strike from it.", Items.ECHO_SHARD, 0xFF6E5BD8,
            "obsidian");

    private final String title;
    private final String description;
    private final Item icon;
    private final int colour;
    private final String background;

    Branch(String title, String description, Item icon, int colour, String background) {
        this.title = title;
        this.description = description;
        this.icon = icon;
        this.colour = colour;
        this.background = background;
    }

    /** The block whose face its tree is laid out on in the skill tree, as the name of its texture. */
    public String background() {
        return this.background;
    }

    public String title() {
        return this.title;
    }

    public String description() {
        return this.description;
    }

    public Item icon() {
        return this.icon;
    }

    /** Its colour in the skill tree, as ARGB. */
    public int colour() {
        return this.colour;
    }
}
