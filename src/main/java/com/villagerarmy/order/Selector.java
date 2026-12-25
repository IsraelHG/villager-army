package com.villagerarmy.order;

import com.villagerarmy.army.ArmyData;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Who an order goes to, as one number: everyone ({@link #ALL}), one unit type (its id, 1 to
 * {@link UnitType#COUNT}), every melee or every ranged soldier, or one of the commander's own groups
 * ({@link #CUSTOM_BASE} plus the group's id).
 */
public final class Selector {
    public static final int ALL = UnitType.ALL;
    /** Everyone without a bow or crossbow. */
    public static final int MELEE = UnitType.COUNT + 1;
    /** Bowmen and crossbowmen, mounted or not. */
    public static final int RANGED = UnitType.COUNT + 2;
    /** Everyone whose first or second specialty is Medic. */
    public static final int MEDICS = RANGED + 1;
    /** Selectors below this are built in. */
    public static final int BUILT_IN = MEDICS + 1;
    /**
     * The unit led by one soldier, picked by looking at it on the command wheel. The order carries
     * the leader, so this alone matches no one (see {@link com.villagerarmy.order.OrderService#executeForUnit}).
     */
    public static final int LEADER_UNIT = 99;
    /** Custom groups are numbered from here up. */
    public static final int CUSTOM_BASE = 100;

    private Selector() {}

    /** The selector for a custom group. */
    public static int custom(int groupId) {
        return CUSTOM_BASE + groupId;
    }

    /** Whether the selector is a custom group. */
    public static boolean isCustom(int selector) {
        return selector > CUSTOM_BASE;
    }

    /** The custom group id a selector stands for. */
    public static int groupOf(int selector) {
        return selector - CUSTOM_BASE;
    }

    /** Whether the selector is everyone, a unit type, melee, ranged, medics or a custom group. */
    public static boolean isValid(int selector) {
        return selector >= 0 && selector < BUILT_IN || selector == LEADER_UNIT || isCustom(selector);
    }

    /** Whether a recruit answers to the selector. */
    public static boolean matches(RecruitEntity recruit, int selector) {
        if (selector == ALL) return true;
        if (selector == LEADER_UNIT) return false;
        if (selector == MELEE) return !recruit.usesQuiver();
        if (selector == RANGED) return recruit.usesQuiver();
        if (selector == MEDICS) return recruit.isMedic();
        if (isCustom(selector)) return recruit.getCustomGroup() == groupOf(selector);
        return recruit.getUnitType().id() == selector;
    }

    /** The name of a built-in selector; custom groups are named by their commander. */
    public static Component builtInName(int selector) {
        if (selector == MELEE) return Component.translatable("unit.villagerarmy.melee");
        if (selector == RANGED) return Component.translatable("unit.villagerarmy.ranged");
        if (selector == MEDICS) return Component.translatable("unit.villagerarmy.medics");
        UnitType type = UnitType.byId(selector);
        return Component.translatable(type == null ? "unit.villagerarmy.all" : type.translationKey());
    }

    /** The name a selector goes by in commands: "all", "infantry", "melee", "ranged" and so on. */
    public static String commandName(int selector) {
        if (selector == MELEE) return "melee";
        if (selector == RANGED) return "ranged";
        if (selector == MEDICS) return "medics";
        UnitType type = UnitType.byId(selector);
        return type == null ? "all" : type.commandName();
    }

    /** A selector by command name or custom group name, or null if there's no such thing. */
    @Nullable
    public static Integer byName(String name, ArmyData army, UUID owner) {
        for (int s = 0; s < BUILT_IN; s++) {
            if (commandName(s).equalsIgnoreCase(name)) return s;
        }
        Integer group = army.groupByName(owner, name);
        return group == null ? null : custom(group);
    }

    /** What a selector is called for this commander. */
    public static Component name(int selector, ArmyData army, UUID owner) {
        if (!isCustom(selector)) return builtInName(selector);
        String group = army.groups(owner).get(groupOf(selector));
        return group == null ? Component.translatable("unit.villagerarmy.none") : Component.literal(group);
    }

    /** Group names: letters, digits, spaces, dashes and underscores, up to 24 characters. */
    public static String cleanName(String name) {
        String cleaned = name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim().replaceAll("\\s+", " ");
        return cleaned.length() > ArmyData.GROUP_NAME_LENGTH ? cleaned.substring(0, ArmyData.GROUP_NAME_LENGTH).trim() : cleaned;
    }
}
