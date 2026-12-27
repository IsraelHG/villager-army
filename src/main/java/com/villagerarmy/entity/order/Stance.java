package com.villagerarmy.entity.order;

import java.util.Locale;

/** How willing a recruit is to fight. Each stance includes everything the one before it does. */
public enum Stance {
    /** Never attacks anything, even when hit. */
    PASSIVE,
    /** Only fights when its owner or the recruit itself is attacked, or when a creeper is after someone on its side. */
    DEFENSIVE,
    /** Also attacks any threat on sight: hostile mobs, and anything going after the owner or the army. Joins the owner's fights. */
    AGGRESSIVE,
    /** Attacks every living thing in sight that isn't on its side, villagers included. */
    RAID;

    /** The stance with this id, or Defensive if the id is unknown. */
    public static Stance byId(int id) {
        Stance[] values = values();
        return id >= 0 && id < values.length ? values[id] : DEFENSIVE;
    }

    /** Whether this stance is at least as aggressive as {@code other}. */
    public boolean atLeast(Stance other) {
        return ordinal() >= other.ordinal();
    }

    /** Lang key for the stance's name. */
    public String translationKey() {
        return "stance.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }
}
