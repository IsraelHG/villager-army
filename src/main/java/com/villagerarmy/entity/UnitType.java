package com.villagerarmy.entity;

import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * What kind of soldier a recruit is, worked out from its gear: whoever rides is cavalry, a bow makes
 * a bowman, a crossbow a crossbowman, a shield a shieldman, and everyone else is infantry. Orders can
 * go to one unit type at a time, picked along the bottom of the command wheel.
 */
public enum UnitType {
    INFANTRY(Items.IRON_SWORD),
    SHIELDMEN(Items.SHIELD),
    BOWMEN(Items.BOW),
    CROSSBOWMEN(Items.CROSSBOW),
    CAVALRY(Items.SADDLE);

    /** Selector id meaning every unit type. Unit types themselves are numbered from 1. */
    public static final int ALL = 0;
    public static final int COUNT = values().length;

    private final Item icon;

    UnitType(Item icon) {
        this.icon = icon;
    }

    /** The unit type a recruit belongs to, from its mount and gear. */
    public static UnitType of(RecruitEntity recruit) {
        if (recruit.isPassenger()) return CAVALRY;
        ItemStack weapon = recruit.getWeapon();
        if (weapon.getItem() instanceof BowItem) return BOWMEN;
        if (weapon.getItem() instanceof CrossbowItem) return CROSSBOWMEN;
        if (recruit.getOffhandItem().getItem() instanceof ShieldItem) return SHIELDMEN;
        return INFANTRY;
    }

    /** 1 to {@link #COUNT}; 0 is {@link #ALL}. */
    public int id() {
        return ordinal() + 1;
    }

    /** The unit type with this id, or null for {@link #ALL} and anything out of range. */
    @Nullable
    public static UnitType byId(int id) {
        return id >= 1 && id <= COUNT ? values()[id - 1] : null;
    }

    /** The unit type with this command name, or null. */
    @Nullable
    public static UnitType byName(String name) {
        for (UnitType type : values()) {
            if (type.commandName().equalsIgnoreCase(name)) return type;
        }
        return null;
    }

    /** The item shown for this unit type on the command wheel. */
    public Item icon() {
        return icon;
    }

    /** The name used in commands, such as {@code bowmen}. */
    public String commandName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Lang key for the unit type's name. */
    public String translationKey() {
        return "unit.villagerarmy." + commandName();
    }
}
