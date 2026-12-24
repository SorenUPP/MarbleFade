package com.example.marblefadegolem.skills;

import net.minecraft.world.item.Item;

import javax.annotation.Nullable;

/**
 * One skill in the tree: what it is called and does, the experience levels it costs, the skill it grows from, if any,
 * where it sits in its branch's tree, by column and by tier from the top, and the ability it lets its owner cast, if
 * any, by its place in {@link com.example.marblefadegolem.skills.ability.Ability}.
 */
public record Skill(String id, Branch branch, String name, String description, int cost, @Nullable String parent,
                    int column, int tier, Item icon, int ability) {
    /** A skill that works on its own, with nothing to cast. */
    public Skill(String id, Branch branch, String name, String description, int cost, @Nullable String parent,
                 int column, int tier, Item icon) {
        this(id, branch, name, description, cost, parent, column, tier, icon, -1);
    }
}
