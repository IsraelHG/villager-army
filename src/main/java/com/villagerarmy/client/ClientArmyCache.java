package com.villagerarmy.client;

import com.villagerarmy.network.ArmySummaryPacket;
import com.villagerarmy.order.Selector;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The client's copy of the command wheel's numbers and the commander's groups, from ArmySummaryPacket. */
public final class ClientArmyCache {
    private static int[] counts = new int[Selector.BUILT_IN];
    private static List<ArmySummaryPacket.Group> groups = List.of();

    private ClientArmyCache() {}

    /** Replaces the cached counts and groups with the server's latest summary. */
    public static void update(int[] newCounts, List<ArmySummaryPacket.Group> newGroups) {
        if (newCounts.length == counts.length) counts = newCounts.clone();
        groups = List.copyOf(newGroups);
    }

    /** Every selector the wheel offers, in order: the built-in ones, then the commander's groups. */
    public static List<Integer> selectors() {
        List<Integer> all = new ArrayList<>();
        for (int s = 0; s < Selector.BUILT_IN; s++) all.add(s);
        for (ArmySummaryPacket.Group group : groups) all.add(Selector.custom(group.id()));
        return all;
    }

    /** The player's custom groups, in the order they were made. */
    public static List<ArmySummaryPacket.Group> groups() {
        return groups;
    }

    /** The name to show for a selector: a unit type, melee, ranged, everyone, or a custom group. */
    public static Component unitName(int selector) {
        if (!Selector.isCustom(selector)) return Selector.builtInName(selector);
        String name = groupName(Selector.groupOf(selector));
        return name == null ? Component.translatable("unit.villagerarmy.none") : Component.literal(name);
    }

    /** A group's name, or null if there's no such group. */
    public static String groupName(int id) {
        for (ArmySummaryPacket.Group group : groups) {
            if (group.id() == id) return group.name();
        }
        return null;
    }

    /** How many soldiers nearby answer to this selector. */
    public static int count(int selector) {
        if (Selector.isCustom(selector)) {
            int id = Selector.groupOf(selector);
            for (ArmySummaryPacket.Group group : groups) {
                if (group.id() == id) return group.count();
            }
            return 0;
        }
        return selector >= 0 && selector < counts.length ? counts[selector] : 0;
    }

    /** Whether the wheel's current choice still exists (a group may have been deleted). */
    public static boolean exists(int selector) {
        return !Selector.isCustom(selector) || groupName(Selector.groupOf(selector)) != null;
    }
}
