package com.villagerarmy.entity.skill;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A soldier's trade. Each specialty has three skills; the commander picks the specialty and the
 * skills from the soldier's screen as it earns the slots for them (see {@link Training}).
 */
public enum Specialty {
    INFANTRY(Items.IRON_SWORD),
    MARKSMAN(Items.BOW),
    MEDIC(Items.GLISTERING_MELON_SLICE),
    SCOUT(Items.SPYGLASS),
    QUARTERMASTER(Items.CHEST),
    SIGNAL(Items.GOAT_HORN),
    CAVALRY(Items.SADDLE),
    ENGINEER(Items.IRON_PICKAXE);

    private final Item icon;

    Specialty(Item icon) {
        this.icon = icon;
    }

    /** The item drawn for this specialty on the soldier's screen. */
    public Item icon() {
        return icon;
    }

    /** The specialty's three skills, in the order the screen lists them. */
    public List<Skill> skills() {
        List<Skill> skills = new ArrayList<>(3);
        for (Skill skill : Skill.values()) {
            if (skill.specialty() == this) skills.add(skill);
        }
        return skills;
    }

    /** Lang key for the specialty's name; {@code .desc} is added for its description. */
    public String translationKey() {
        return "specialty.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }

    /** The specialty with this id, or null for an unknown id. */
    @Nullable
    public static Specialty byId(int id) {
        Specialty[] values = values();
        return id >= 0 && id < values.length ? values[id] : null;
    }
}
