package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Units the commander puts together by hand. The soldiers picked for a leader stay with it for good,
 * and nobody else is added to its unit; everyone who isn't picked still sorts themselves out in
 * {@link ChainOfCommand}. The picks are saved in {@link ArmyData}, so they hold while soldiers are far
 * away or in another dimension. If the leader falls or is dismissed, its next in line takes them over.
 */
public final class UnitPicks {
    /** How many soldiers can be picked for a leader, by the unit it leads. From a company up there's no limit. */
    static final int TEAM_LIMIT = 4;
    static final int SQUAD_LIMIT = 10;
    static final int PLATOON_LIMIT = 30;

    private UnitPicks() {}

    /** How many soldiers can be picked for a leader of this rank; 0 if the rank leads no one. */
    public static int limit(Rank rank) {
        return switch (ChainOfCommand.echelonOf(rank)) {
            case NONE -> 0;
            case TEAM -> TEAM_LIMIT;
            case SQUAD -> SQUAD_LIMIT;
            case PLATOON -> PLATOON_LIMIT;
            default -> Integer.MAX_VALUE;
        };
    }

    // ---------------------------------------------------------------- the list

    /** How a soldier stands with the leader whose list it's on. */
    public enum Standing {
        /** Picked for this leader. */
        PICKED,
        /** Under this leader for now, but not picked. */
        AUTOMATIC,
        /** Picked for another leader. */
        PICKED_ELSEWHERE,
        /** Under another leader for now. */
        ELSEWHERE,
        /** Answers only to the commander. */
        FREE
    }

    /** One soldier on the list, who it answers to (null if that leader is away or there's none), and how. */
    public record Candidate(RecruitEntity soldier, Standing standing, @Nullable RecruitEntity leader) {}

    /** Every loaded soldier the leader could have, those picked for it first, then by seniority. */
    public static List<Candidate> candidates(MinecraftServer server, UUID owner, RecruitEntity leader) {
        ArmyData data = ArmyData.get(server);
        List<RecruitEntity> soldiers = hired(server, owner);
        Map<UUID, RecruitEntity> byId = new HashMap<>();
        for (RecruitEntity soldier : soldiers) byId.put(soldier.getUUID(), soldier);
        soldiers.removeIf(s -> s == leader || !ChainOfCommand.canLead(leader.getRank(), s.getRank()));
        soldiers.sort(ArmyGathering.SENIORITY);

        List<Candidate> picked = new ArrayList<>();
        List<Candidate> rest = new ArrayList<>();
        for (RecruitEntity soldier : soldiers) {
            UUID pick = data.pickedLeader(owner, soldier.getUUID());
            if (leader.getUUID().equals(pick)) {
                picked.add(new Candidate(soldier, Standing.PICKED, leader));
            } else if (pick != null) {
                rest.add(new Candidate(soldier, Standing.PICKED_ELSEWHERE, byId.get(pick)));
            } else {
                RecruitEntity current = ChainOfCommand.leaderOf(soldier);
                Standing standing = current == null ? Standing.FREE : current == leader ? Standing.AUTOMATIC : Standing.ELSEWHERE;
                rest.add(new Candidate(soldier, standing, current));
            }
        }
        picked.addAll(rest);
        return picked;
    }

    // ---------------------------------------------------------------- changing a unit

    /** Puts a soldier in the leader's unit, taking it out of any other. Returns what to tell the commander. */
    public static Component pick(MinecraftServer server, UUID owner, RecruitEntity leader, UUID soldierId) {
        RecruitEntity soldier = find(server, owner, soldierId);
        if (soldier == null) return Component.translatable("message.villagerarmy.unit.away");
        if (soldier == leader || !ChainOfCommand.canLead(leader.getRank(), soldier.getRank())) {
            return Component.translatable("message.villagerarmy.unit.cannot", title(leader), title(soldier));
        }
        ArmyData data = ArmyData.get(server);
        if (!leader.getUUID().equals(data.pickedLeader(owner, soldierId))) {
            int limit = limit(leader.getRank());
            if (data.picksOf(owner, leader.getUUID()).size() >= limit) {
                return Component.translatable("message.villagerarmy.unit.full", title(leader), limit);
            }
            data.setPick(owner, soldierId, leader.getUUID());
            ChainOfCommand.refresh(server, owner);
        }
        return Component.translatable("message.villagerarmy.unit.picked", title(soldier), title(leader));
    }

    /** Takes a soldier out of the leader's unit. */
    public static Component release(MinecraftServer server, UUID owner, RecruitEntity leader, UUID soldierId) {
        ArmyData data = ArmyData.get(server);
        if (leader.getUUID().equals(data.pickedLeader(owner, soldierId))) {
            data.setPick(owner, soldierId, null);
            ChainOfCommand.refresh(server, owner);
        }
        RecruitEntity soldier = find(server, owner, soldierId);
        return soldier == null ? Component.translatable("message.villagerarmy.unit.away")
                : Component.translatable("message.villagerarmy.unit.released", title(soldier), title(leader));
    }

    /** Picks everyone who answers to the leader right now, as far as there's room. */
    public static Component keepCurrent(MinecraftServer server, UUID owner, RecruitEntity leader) {
        ArmyData data = ArmyData.get(server);
        int limit = limit(leader.getRank());
        for (Candidate candidate : candidates(server, owner, leader)) {
            if (candidate.standing != Standing.AUTOMATIC) continue;
            if (data.picksOf(owner, leader.getUUID()).size() >= limit) break;
            data.setPick(owner, candidate.soldier.getUUID(), leader.getUUID());
        }
        ChainOfCommand.refresh(server, owner);
        return Component.translatable("message.villagerarmy.unit.kept", title(leader), data.picksOf(owner, leader.getUUID()).size());
    }

    /** Forgets every pick for the leader, so its unit fills itself again. */
    public static Component releaseAll(MinecraftServer server, UUID owner, RecruitEntity leader) {
        ArmyData data = ArmyData.get(server);
        for (UUID soldier : data.picksOf(owner, leader.getUUID())) data.setPick(owner, soldier, null);
        ChainOfCommand.refresh(server, owner);
        return Component.translatable("message.villagerarmy.unit.automatic", title(leader));
    }

    /**
     * The leader is gone for good. Its next in line gets the soldiers picked for it, the most senior
     * first if it can't have them all, and its place under the leader above. If no one can take over,
     * the soldiers sort themselves again.
     */
    public static void handOver(RecruitEntity leader) {
        UUID owner = leader.getOwnerUUID();
        MinecraftServer server = leader.getServer();
        if (owner == null || server == null) return;
        ArmyData data = ArmyData.get(server);
        List<UUID> unit = new ArrayList<>(data.picksOf(owner, leader.getUUID()));
        if (unit.isEmpty()) return;
        ChainOfCommand.Node node = ChainOfCommand.nodeOf(leader);
        RecruitEntity successor = node == null ? null : ChainOfCommand.successorOf(node);
        for (UUID soldier : unit) data.setPick(owner, soldier, null);
        if (successor == null || limit(successor.getRank()) == 0) return;

        Rank rank = successor.getRank();
        int room = limit(rank) - data.picksOf(owner, successor.getUUID()).size();
        unit.remove(successor.getUUID());
        unit.sort(Comparator.comparingInt((UUID id) -> data.rankOf(owner, id).seniority()).reversed());
        for (UUID soldier : unit) {
            if (room <= 0) break;
            if (!ChainOfCommand.canLead(rank, data.rankOf(owner, soldier))) continue;
            data.setPick(owner, soldier, successor.getUUID());
            room--;
        }
        UUID above = data.pickedLeader(owner, leader.getUUID());
        if (above != null) data.setPick(owner, successor.getUUID(), above);
    }

    // ---------------------------------------------------------------- helpers

    private static List<RecruitEntity> hired(MinecraftServer server, UUID owner) {
        List<RecruitEntity> soldiers = PromotionBoard.soldiersOf(server, owner);
        soldiers.removeIf(soldier -> !soldier.isHired());
        return soldiers;
    }

    @Nullable
    private static RecruitEntity find(MinecraftServer server, UUID owner, UUID id) {
        for (RecruitEntity soldier : hired(server, owner)) {
            if (soldier.getUUID().equals(id)) return soldier;
        }
        return null;
    }

    /** "SGT Harold". */
    public static String title(RecruitEntity soldier) {
        return soldier.getRank().abbreviation() + " " + soldier.getBaseName();
    }
}
