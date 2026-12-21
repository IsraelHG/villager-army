package com.villagerarmy.entity.trait;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** The four things a recruit can be naturally good or bad at. */
public enum Stat {
    /** Extra max health. */
    VITALITY,
    /** Extra melee damage. */
    STRENGTH,
    /** Extra walking and running speed. */
    AGILITY,
    /** Tighter arrow spread with bows and crossbows. */
    AIM;

    /** The stat's display name. */
    public Component displayName() {
        return Component.translatable("stat.villagerarmy." + name().toLowerCase(Locale.ROOT));
    }
}
