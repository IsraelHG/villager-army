package com.villagerarmy.entity.trait;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * A recruit's personality. Most traits make one stat better and another worse; a couple are
 * balanced. New traits go at the end, since saves store the index.
 */
public enum Trait {
    BRAVE(Stat.STRENGTH, Stat.AGILITY),
    STURDY(Stat.VITALITY, Stat.AGILITY),
    NIMBLE(Stat.AGILITY, Stat.VITALITY),
    HAWKEYED(Stat.AIM, Stat.STRENGTH),
    RECKLESS(Stat.STRENGTH, Stat.VITALITY),
    STEADY(Stat.AIM, Stat.AGILITY),
    HARDY(Stat.VITALITY, Stat.AIM),
    QUICK(Stat.AGILITY, Stat.AIM),
    CALM(null, null),
    DISCIPLINED(null, null);

    @Nullable private final Stat raised;
    @Nullable private final Stat lowered;

    Trait(@Nullable Stat raised, @Nullable Stat lowered) {
        this.raised = raised;
        this.lowered = lowered;
    }

    @Nullable public Stat raised() { return raised; }
    @Nullable public Stat lowered() { return lowered; }

    /** The trait with this id, or Calm if the id is unknown. */
    public static Trait byId(int id) {
        Trait[] values = values();
        return id >= 0 && id < values.length ? values[id] : CALM;
    }

    /** The trait's display name. */
    public Component displayName() {
        return Component.translatable("trait.villagerarmy." + name().toLowerCase(Locale.ROOT));
    }
}
