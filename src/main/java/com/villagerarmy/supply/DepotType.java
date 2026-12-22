package com.villagerarmy.supply;

import java.util.Locale;

/** What a depot holds for the army. New types go at the end, since packets use the index. */
public enum DepotType {
    /** Any chest or barrel, marked by its commander: food and arrows. */
    UPKEEP,
    /** An Armory block: weapons, shields and armor. */
    ARMORY;

    /** Lang key for the depot's name; the main one, which the others are filled from, has its own. */
    public String translationKey(boolean main) {
        return "depot.villagerarmy." + (main ? "main_" : "") + name().toLowerCase(Locale.ROOT);
    }
}
