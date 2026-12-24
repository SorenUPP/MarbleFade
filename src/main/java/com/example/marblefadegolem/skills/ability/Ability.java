package com.example.marblefadegolem.skills.ability;

import com.example.marblefadegolem.skills.Skill;
import com.example.marblefadegolem.skills.Skills;

import java.util.function.Supplier;

/** The abilities a skill can give, cast with a key of their own: how long each takes, and how long until the next. */
public enum Ability {
    /**
     * A sword form: a low stance with the hand on the hilt, a drawing cut that dashes through, a rising cut, a spinning
     * cut, a leaping flip into an overhead cleave, and the blade flicked clean and sheathed.
     */
    SWORD_ARTS(() -> Skills.SWORD_ARTS, 56, 200, true),
    /**
     * Both hands on the hilt, the blade dragged back, a leap high over the foes, drawing them in under it, and the
     * sword slammed into the ground among them, the ground erupting again after.
     */
    GROUND_SLAM(() -> Skills.GROUND_SLAM, 50, 240, true),
    /**
     * A foe bound in blades called up round it, closing on it till the caster's fist closes and they plunge in and
     * burst, flying on into the foes about it.
     */
    BLADE_BENDING(() -> Skills.BLADE_BENDING, 48, 260, true),
    /** A spinning copy of the sword hurled out through the foes, grinding where it stops and flying back to the hand. */
    RETURNING_BLADE(() -> Skills.RETURNING_BLADE, 36, 160, true),
    /** A guard held a moment, every blow that comes in it turned into the counter below. */
    RIPOSTE(() -> Skills.RIPOSTE, 26, 220, true),
    /**
     * The riposte's counter, not cast but struck from the guard: behind the attacker in a blink, three cuts, thrown up
     * and cut down out of the air, and the cuts opening as the blade is sheathed.
     */
    COUNTER(() -> Skills.RIPOSTE, 44, 0, false),
    /** The foes round the caster all but stopped, cut one after another from every side, and burst at once. */
    THOUSAND_CUTS(() -> Skills.THOUSAND_CUTS, 58, 360, true);

    private final Supplier<Skill> skill;
    private final int duration;
    private final int cooldown;
    private final boolean keyed;

    Ability(Supplier<Skill> skill, int duration, int cooldown, boolean keyed) {
        this.skill = skill;
        this.duration = duration;
        this.cooldown = cooldown;
        this.keyed = keyed;
    }

    public Skill skill() {
        return this.skill.get();
    }

    /** How many ticks casting it takes, during which nothing else can be cast. */
    public int duration() {
        return this.duration;
    }

    /** Ticks from casting it until it can be cast again. */
    public int cooldown() {
        return this.cooldown;
    }

    /** Whether it has a key of its own to be cast with, rather than coming out of another. */
    public boolean keyed() {
        return this.keyed;
    }

    public static Ability byId(int id) {
        Ability[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
