package com.villagerarmy.client;

import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * A soldier's unit as the client sees it, read from the text the server keeps on the soldier (see
 * {@code ChainOfCommand.describe}): whether it leads, serves on the staff of, or belongs to a unit,
 * how big that unit is, and who leads it.
 */
public record UnitInfo(ChainOfCommand.Role role, ChainOfCommand.Echelon echelon, int size, String leaderRank, String leaderName) {
    /** The soldier's unit, or null if it isn't in one. */
    @Nullable
    public static UnitInfo of(RecruitEntity soldier) {
        String[] parts = soldier.getUnitInfo().split("\\|", -1);
        if (parts.length < 5) return null;
        ChainOfCommand.Role role = switch (parts[0]) {
            case "L" -> ChainOfCommand.Role.LEADER;
            case "S" -> ChainOfCommand.Role.STAFF;
            case "M" -> ChainOfCommand.Role.MEMBER;
            default -> null;
        };
        if (role == null) return null;
        try {
            return new UnitInfo(role, ChainOfCommand.Echelon.byId(Integer.parseInt(parts[1])), Integer.parseInt(parts[2]),
                    parts[3], parts[4]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Whether the soldier leads a unit of more than itself. */
    public boolean leads() {
        return role == ChainOfCommand.Role.LEADER && size > 1;
    }

    /** Whether the soldier leads a unit the commander picked. */
    public boolean isHandPicked() {
        return role == ChainOfCommand.Role.LEADER && leaderRank.equals(ChainOfCommand.HAND_PICKED);
    }

    /** "Leads a squad of 9", "In SGT Harold's squad (9)" or "Staff of 2LT Ada's platoon (25)". */
    public Component describe() {
        Component echelonName = Component.translatable(echelon.translationKey());
        return switch (role) {
            case LEADER -> Component.translatable("screen.villagerarmy.unit.leads", echelonName, size);
            case STAFF -> Component.translatable("screen.villagerarmy.unit.staff", leaderRank, leaderName, echelonName, size);
            case MEMBER -> Component.translatable("screen.villagerarmy.unit.member", leaderRank, leaderName, echelonName, size);
        };
    }

    /** The same, or "Not in a unit" for a soldier with none. */
    public static Component describe(RecruitEntity soldier) {
        UnitInfo info = of(soldier);
        return info == null ? Component.translatable("screen.villagerarmy.unit.none") : info.describe();
    }

    /** What the command wheel calls the unit {@code leader} leads: "SGT Harold's squad". */
    public static Component leaderUnitName(RecruitEntity leader) {
        UnitInfo info = of(leader);
        ChainOfCommand.Echelon echelon = info == null ? ChainOfCommand.Echelon.NONE : info.echelon;
        return Component.translatable("screen.villagerarmy.wheel.leader_unit", leader.getRank().abbreviation(),
                leader.getBaseName(), Component.translatable(echelon.translationKey()));
    }
}
