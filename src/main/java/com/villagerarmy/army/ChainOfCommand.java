package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Training;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Sorts each commander's army into units by rank, the way an Army is organized:
 * <ul>
 *   <li>a <b>fire team</b>: a Corporal and up to three soldiers;</li>
 *   <li>a <b>squad</b>: a Sergeant or Staff Sergeant with two fire teams;</li>
 *   <li>a <b>platoon</b>: a Lieutenant with up to three squads and a Sergeant First Class as
 *       platoon sergeant;</li>
 *   <li>a <b>company</b>: a Captain with up to four platoons and a First Sergeant or Master Sergeant;</li>
 *   <li>a <b>battalion</b>: a Major or Lieutenant Colonel with up to four companies and a Sergeant
 *       Major or Command Sergeant Major;</li>
 *   <li>a <b>brigade</b> under a Colonel, and the whole army under its senior General.</li>
 * </ul>
 * Senior NCOs serve beside an officer of their level, and take over the unit if there is none.
 * Warrant officers serve on the staff of the senior leader. Where a level is missing, units report
 * to the next leader up, so everyone has someone to answer to in an army of any size.
 *
 * <p>Units are worked out again every two seconds from the soldiers that are loaded, each soldier
 * joining the nearest leader with room and staying with the one it had while it still can. Soldiers
 * the commander picked for a leader (see {@link UnitPicks}) are placed first and never moved, and a
 * leader with soldiers picked for it takes no others. Orders
 * pass down the chain (see {@link #relay}), and when a leader falls, the next in line takes over.
 */
public final class ChainOfCommand {
    /** The size of a unit, by who leads it. */
    public enum Echelon {
        NONE(0), TEAM(3), SQUAD(2), PLATOON(3), COMPANY(4), BATTALION(4), BRIGADE(5), ARMY(Integer.MAX_VALUE);

        /** How many units of the level below a leader at this level takes (soldiers, for a fire team). */
        private final int capacity;

        Echelon(int capacity) {
            this.capacity = capacity;
        }

        /** Lang key for the unit's name: "squad", "platoon" and so on. */
        public String translationKey() {
            return "unit.villagerarmy.echelon." + name().toLowerCase(Locale.ROOT);
        }

        /** The echelon with this id, or {@link #NONE}. */
        public static Echelon byId(int id) {
            Echelon[] values = values();
            return id >= 0 && id < values.length ? values[id] : NONE;
        }
    }

    /** What a soldier is in its unit. */
    public enum Role { MEMBER, LEADER, STAFF }

    /** Marks a hand-picked unit in {@link #describe}. */
    public static final String HAND_PICKED = "picked";
    /** Soldiers a squad leader takes on directly when there are no fire teams for them. */
    static final int SQUAD_MEMBERS = 4;
    /** How far a leader's word carries down the chain, by who it is. */
    static final double NCO_RELAY = 24.0D;
    static final double OFFICER_RELAY = 32.0D;
    static final double COLONEL_RELAY = 64.0D;
    static final double SIGNAL_RELAY = 48.0D;

    /** One soldier's place in its army. */
    public static final class Node {
        final RecruitEntity soldier;
        Role role;
        final Echelon echelon;
        @Nullable Node parent;
        @Nullable Node staff;
        final List<Node> children = new ArrayList<>();
        /** The commander picked this soldier's leader. */
        boolean picked;
        /** The commander picked this leader's soldiers, so no one else joins them. */
        boolean handPicked;
        int units;
        int members;
        int size = 1;

        Node(RecruitEntity soldier, Role role, Echelon echelon) {
            this.soldier = soldier;
            this.role = role;
            this.echelon = echelon;
        }

        /** The soldier. */
        public RecruitEntity soldier() { return soldier; }
        /** Leader, staff or member. */
        public Role role() { return role; }
        /** The unit level the soldier leads, or would lead. */
        public Echelon echelon() { return echelon; }
        /** Whether the commander picked the soldiers under this leader. */
        public boolean isHandPicked() { return handPicked; }
        /** Who the soldier answers to, or null if it answers only to the commander. */
        @Nullable public Node parent() { return parent; }
        /** Who answers to the soldier directly. */
        public List<Node> children() { return children; }
        /** The soldier and everyone under it. */
        public int size() { return size; }

        /** Whether soldiers may join this leader on their own. */
        boolean open() {
            return role == Role.LEADER && !handPicked;
        }

        /** Whether a leader above this one has a hand-picked unit, which shouldn't swell with strays. */
        boolean inHandPickedUnit() {
            for (Node up = parent; up != null; up = up.parent) {
                if (up.handPicked) return true;
            }
            return false;
        }

        boolean usable() {
            return soldier.isFit() && !soldier.isRemoved();
        }
    }

    private static final Map<UUID, Map<UUID, Node>> ARMIES = new HashMap<>();
    private static final Map<UUID, Integer> GENERAL_GRADE = new HashMap<>();
    private static final Map<UUID, Boolean> HAS_CSM = new HashMap<>();

    private ChainOfCommand() {}

    /** The unit level a rank leads. Privates, Specialists and warrant officers lead none. */
    public static Echelon echelonOf(Rank rank) {
        if (rank.isWarrant()) return Echelon.NONE;
        if (rank.isGeneral()) return Echelon.ARMY;
        return switch (rank) {
            case CORPORAL -> Echelon.TEAM;
            case SERGEANT, STAFF_SERGEANT -> Echelon.SQUAD;
            case SERGEANT_FIRST_CLASS, SECOND_LIEUTENANT, FIRST_LIEUTENANT -> Echelon.PLATOON;
            case MASTER_SERGEANT, FIRST_SERGEANT, CAPTAIN -> Echelon.COMPANY;
            case SERGEANT_MAJOR, COMMAND_SERGEANT_MAJOR, MAJOR, LIEUTENANT_COLONEL -> Echelon.BATTALION;
            case COLONEL -> Echelon.BRIGADE;
            default -> Echelon.NONE;
        };
    }

    /**
     * Whether a soldier of one rank can be picked for a leader of another: the leader's rank has to
     * lead the bigger unit, or be senior if they lead the same kind. That order also means units can
     * never end up under themselves.
     */
    public static boolean canLead(Rank leader, Rank soldier) {
        Echelon leads = echelonOf(leader);
        Echelon other = echelonOf(soldier);
        if (leads == Echelon.NONE) return false;
        return leads != other ? leads.ordinal() > other.ordinal() : leader.outranks(soldier);
    }

    // ---------------------------------------------------------------- building the units

    /** Works out one commander's units from its loaded, hired soldiers. */
    public static void recompute(UUID owner, List<RecruitEntity> soldiers) {
        Map<UUID, Node> old = ARMIES.getOrDefault(owner, Map.of());
        List<RecruitEntity> sorted = new ArrayList<>(soldiers);
        sorted.sort(ArmyGathering.SENIORITY);
        Map<UUID, Node> nodes = new LinkedHashMap<>();
        int general = 0;
        boolean csm = false;
        for (RecruitEntity soldier : sorted) {
            Rank rank = soldier.getRank();
            Echelon echelon = echelonOf(rank);
            Role role = rank.isWarrant() ? Role.STAFF : echelon == Echelon.NONE ? Role.MEMBER : Role.LEADER;
            nodes.put(soldier.getUUID(), new Node(soldier, role, echelon));
            if (rank.isGeneral()) general = Math.max(general, rank.payGrade() - 6);
            if (rank == Rank.COMMAND_SERGEANT_MAJOR) csm = true;
        }
        List<Node> all = new ArrayList<>(nodes.values());
        placePicks(owner, nodes);

        // Senior NCOs serve beside an officer of their own level; without one, they lead the unit.
        for (Echelon level : List.of(Echelon.PLATOON, Echelon.COMPANY, Echelon.BATTALION)) {
            for (Node nco : all) {
                if (nco.echelon != level || nco.soldier.getRank().isOfficer() || nco.picked || nco.handPicked) continue;
                Node officer = pick(nco, all, old, n -> n.echelon == level && n.open()
                        && n.soldier.getRank().isOfficer() && n.staff == null);
                if (officer != null) {
                    nco.role = Role.STAFF;
                    attach(nco, officer);
                    officer.staff = nco;
                }
            }
        }

        // Leaders join the nearest leader one level up with room, or failing that anyone above them.
        for (Echelon level : Echelon.values()) {
            if (level == Echelon.NONE || level == Echelon.ARMY) continue;
            for (Node leader : all) {
                if (leader.role != Role.LEADER || leader.echelon != level || leader.picked) continue;
                Echelon up = Echelon.byId(level.ordinal() + 1);
                Node parent = pick(leader, all, old, n -> n.open() && n.echelon == up && n.units < up.capacity);
                if (parent == null) {
                    parent = pick(leader, all, old, n -> n.open() && n.echelon.ordinal() > up.ordinal());
                }
                if (parent != null) {
                    attach(leader, parent);
                    parent.units++;
                }
            }
        }
        // Generals: the senior one leads, the others serve under it.
        Node top = null;
        for (Node node : all) {
            if (node.echelon != Echelon.ARMY) continue;
            if (top == null) top = node;
            else if (!node.picked && !top.handPicked) attach(node, top);
        }

        // Everyone else joins a fire team, then a squad, then whoever is nearest.
        for (Node member : all) {
            if (member.role != Role.MEMBER || member.picked) continue;
            Node parent = pick(member, all, old, n -> n.open() && n.echelon == Echelon.TEAM
                    && n.members < Echelon.TEAM.capacity);
            if (parent == null) {
                parent = pick(member, all, old, n -> n.open() && n.echelon == Echelon.SQUAD
                        && n.members < SQUAD_MEMBERS);
            }
            if (parent == null) parent = pick(member, all, old, n -> n.open() && !n.inHandPickedUnit());
            if (parent != null) {
                attach(member, parent);
                parent.members++;
            }
        }

        // Warrant officers serve on the staff of the senior leader.
        for (Node warrant : all) {
            if (!warrant.soldier.getRank().isWarrant() || warrant.picked) continue;
            int highest = all.stream().filter(n -> n.open() && n.parent == null)
                    .mapToInt(n -> n.echelon.ordinal()).max().orElse(-1);
            Node chief = highest < 0 ? null : pick(warrant, all, old,
                    n -> n.open() && n.parent == null && n.echelon.ordinal() == highest);
            if (chief != null) attach(warrant, chief);
            else warrant.role = Role.MEMBER;
        }

        for (Node node : all) {
            if (node.parent == null) sizeOf(node);
        }
        ARMIES.put(owner, nodes);
        GENERAL_GRADE.put(owner, general);
        HAS_CSM.put(owner, csm);
        for (Node node : all) node.soldier.setUnitInfo(describe(node));
    }

    /**
     * Puts the soldiers the commander picked under their leaders. A pick waits while either of them is
     * away, and is dropped once the leader no longer ranks high enough. A senior NCO picked for an
     * officer of its own level serves beside that officer, unless it has a hand-picked unit itself.
     */
    private static void placePicks(UUID owner, Map<UUID, Node> nodes) {
        if (nodes.isEmpty()) return;
        MinecraftServer server = nodes.values().iterator().next().soldier.getServer();
        if (server == null) return;
        ArmyData data = ArmyData.get(server);
        Map<UUID, UUID> picks = new HashMap<>(data.picks(owner));
        picks.entrySet().removeIf(pick -> {
            Node leader = nodes.get(pick.getValue());
            Node soldier = nodes.get(pick.getKey());
            if (leader == null || soldier == null || canLead(leader.soldier.getRank(), soldier.soldier.getRank())) return false;
            data.setPick(owner, pick.getKey(), null);
            return true;
        });
        for (UUID id : picks.values()) {
            Node leader = nodes.get(id);
            if (leader != null) leader.handPicked = true;
        }
        for (Node soldier : nodes.values()) {
            UUID id = picks.get(soldier.soldier.getUUID());
            Node leader = id == null ? null : nodes.get(id);
            if (leader == null || leader.soldier.level() != soldier.soldier.level()) continue;
            soldier.picked = true;
            attach(soldier, leader);
            boolean beside = soldier.role == Role.LEADER && !soldier.handPicked && soldier.echelon == leader.echelon
                    && leader.soldier.getRank().isOfficer() && !soldier.soldier.getRank().isOfficer();
            if (beside && leader.staff == null) {
                soldier.role = Role.STAFF;
                leader.staff = soldier;
            }
        }
    }

    private static void attach(Node child, Node parent) {
        child.parent = parent;
        parent.children.add(child);
    }

    private static int sizeOf(Node node) {
        int size = 1;
        for (Node child : node.children) size += sizeOf(child);
        node.size = size;
        return size;
    }

    /**
     * Among the nodes that pass {@code test}, the one {@code node} answered to last time if it is
     * still there, otherwise the nearest in the same world. Null if none qualifies.
     */
    @Nullable
    private static Node pick(Node node, List<Node> all, Map<UUID, Node> old, Predicate<Node> test) {
        Node before = old.get(node.soldier.getUUID());
        UUID previous = before != null && before.parent != null ? before.parent.soldier.getUUID() : null;
        Node nearest = null;
        double best = Double.MAX_VALUE;
        for (Node candidate : all) {
            if (candidate == node || candidate.soldier.level() != node.soldier.level() || !test.test(candidate)) continue;
            if (candidate.soldier.getUUID().equals(previous)) return candidate;
            double distance = candidate.soldier.distanceToSqr(node.soldier);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /**
     * What the soldier's screen shows about its unit, packed as text:
     * {@code role|echelon|size|leader rank|leader name}. A leader describes the unit it leads, with
     * {@link #HAND_PICKED} in place of a leader's rank if the commander picked its soldiers; anyone
     * else describes the unit of the leader it answers to. Empty for a soldier on its own.
     */
    static String describe(Node node) {
        if (node.role == Role.LEADER && node.size > 1) {
            return "L|" + node.echelon.ordinal() + "|" + node.size + "|" + (node.handPicked ? HAND_PICKED : "") + "|";
        }
        Node leader = node.parent;
        if (leader == null) return "";
        String role = node.role == Role.STAFF ? "S" : "M";
        return role + "|" + leader.echelon.ordinal() + "|" + leader.size + "|" + leader.soldier.getRank().abbreviation()
                + "|" + leader.soldier.getBaseName();
    }

    // ---------------------------------------------------------------- looking things up

    /** The soldier's place in its army, or null if it has none yet. */
    @Nullable
    public static Node nodeOf(RecruitEntity soldier) {
        UUID owner = soldier.getOwnerUUID();
        if (owner == null) return null;
        Map<UUID, Node> army = ARMIES.get(owner);
        Node node = army == null ? null : army.get(soldier.getUUID());
        return node != null && node.soldier == soldier ? node : null;
    }

    /** Who the soldier answers to, if that soldier is still around. */
    @Nullable
    public static RecruitEntity leaderOf(RecruitEntity soldier) {
        Node node = nodeOf(soldier);
        return node == null || node.parent == null || !node.parent.usable() ? null : node.parent.soldier;
    }

    /** The soldier's leaders, nearest first, as far as they are still around. */
    public static List<RecruitEntity> chainAbove(RecruitEntity soldier) {
        List<RecruitEntity> chain = new ArrayList<>();
        Node node = nodeOf(soldier);
        for (Node up = node == null ? null : node.parent; up != null; up = up.parent) {
            if (up.usable()) chain.add(up.soldier);
        }
        return chain;
    }

    /** The leader and everyone under it who is still around, the leader first. */
    public static List<RecruitEntity> subtree(RecruitEntity leader) {
        List<RecruitEntity> soldiers = new ArrayList<>();
        Node node = nodeOf(leader);
        if (node == null) {
            soldiers.add(leader);
            return soldiers;
        }
        Deque<Node> queue = new ArrayDeque<>();
        queue.add(node);
        while (!queue.isEmpty()) {
            Node next = queue.poll();
            if (next.usable()) soldiers.add(next.soldier);
            queue.addAll(next.children);
        }
        return soldiers;
    }

    /** Whether the soldier leads a unit of more than itself. */
    public static boolean leadsUnit(RecruitEntity soldier) {
        Node node = nodeOf(soldier);
        return node != null && node.role == Role.LEADER && node.size > 1;
    }

    /** The senior General's grade above Colonel (1 for a Brigadier General to 4 for a General), or 0. */
    public static int generalGrade(@Nullable UUID owner) {
        return owner == null ? 0 : GENERAL_GRADE.getOrDefault(owner, 0);
    }

    /** Whether the army has a Command Sergeant Major. */
    public static boolean hasCommandSergeantMajor(@Nullable UUID owner) {
        return owner != null && HAS_CSM.getOrDefault(owner, false);
    }

    /** Every soldier of the commander's army in the last count that is still around. */
    public static List<RecruitEntity> armyOf(UUID owner) {
        Map<UUID, Node> army = ARMIES.get(owner);
        if (army == null) return List.of();
        List<RecruitEntity> soldiers = new ArrayList<>();
        for (Node node : army.values()) {
            if (node.usable()) soldiers.add(node.soldier);
        }
        return soldiers;
    }

    /** The top of each chain: the units that answer only to the commander. */
    public static List<Node> roots(UUID owner) {
        Map<UUID, Node> army = ARMIES.get(owner);
        if (army == null) return List.of();
        return army.values().stream().filter(n -> n.parent == null).toList();
    }

    // ---------------------------------------------------------------- passing orders down

    /** How far a soldier passes an order on: infinite for a Long Line signaller. */
    public static double relayRange(RecruitEntity soldier) {
        Training training = soldier.getTraining();
        if (training.has(Skill.LONG_LINE)) return Double.POSITIVE_INFINITY;
        double range = NCO_RELAY;
        Rank rank = soldier.getRank();
        if (rank.isOfficer()) range = rank.payGrade() >= Rank.COLONEL.payGrade() ? COLONEL_RELAY : OFFICER_RELAY;
        if (training.has(Skill.RELAY)) range = Math.max(range, SIGNAL_RELAY * Training.power(rank));
        return range;
    }

    /**
     * Everyone the order reaches, starting from the soldiers who heard the commander. Leaders pass it
     * to the soldiers under them who are within their {@link #relayRange}, and those pass it on in
     * turn; staff pass it to the rest of their officer's unit. A signaller with Relay passes it to
     * every comrade in range, and one with Long Line to the whole army in its world.
     */
    public static List<RecruitEntity> relay(Player commander, List<RecruitEntity> heard) {
        Set<RecruitEntity> reached = new LinkedHashSet<>(heard);
        Deque<RecruitEntity> queue = new ArrayDeque<>(heard);
        List<RecruitEntity> army = null;
        while (!queue.isEmpty()) {
            RecruitEntity soldier = queue.poll();
            double range = relayRange(soldier);
            Training training = soldier.getTraining();
            if (training.has(Skill.RELAY) || training.has(Skill.LONG_LINE)) {
                if (army == null) army = armyOf(commander.getUUID());
                for (RecruitEntity other : army) {
                    if (other.level() == soldier.level() && withinRange(soldier, other, range) && reached.add(other)) queue.add(other);
                }
            }
            Node node = nodeOf(soldier);
            if (node == null) continue;
            Collection<Node> down = node.role == Role.STAFF && node.parent != null ? node.parent.children : node.children;
            for (Node child : down) {
                RecruitEntity other = child.soldier;
                if (!child.usable() || other.level() != soldier.level() || !withinRange(soldier, other, range)) continue;
                if (reached.add(other)) queue.add(other);
            }
        }
        return new ArrayList<>(reached);
    }

    private static boolean withinRange(RecruitEntity a, RecruitEntity b, double range) {
        return range == Double.POSITIVE_INFINITY || a.distanceToSqr(b) <= range * range;
    }

    // ---------------------------------------------------------------- a leader falls

    /**
     * A leader fell: its staff NCO, or else its most senior soldier, takes command and says so, and
     * the units are worked out again straight away.
     */
    public static void onDeath(RecruitEntity fallen) {
        Node node = nodeOf(fallen);
        UUID owner = fallen.getOwnerUUID();
        if (node == null || owner == null || !(fallen.level() instanceof ServerLevel level)) return;
        if (node.parent != null) node.parent.soldier.getServiceRecord().onLoss(com.villagerarmy.entity.ServiceRecord.clock(level));
        if (node.role == Role.LEADER) {
            RecruitEntity successor = successorOf(node);
            if (successor != null) {
                int n = 1 + successor.getRandom().nextInt(RecruitChatter.TAKE_COMMAND);
                successor.getChatter().queueReport(Component.translatable("chatter.villagerarmy.take_command." + n,
                        com.villagerarmy.Config.OWNER_TITLE.get(), successor.getRank().address(), successor.getBaseName(),
                        fallen.getBaseName(), Component.translatable(node.echelon.translationKey())), 1, null);
            }
        }
        List<RecruitEntity> rest = new ArrayList<>();
        for (RecruitEntity soldier : PromotionBoard.soldiersOf(level.getServer(), owner)) {
            if (soldier != fallen && soldier.isHired()) rest.add(soldier);
        }
        recompute(owner, rest);
    }

    /**
     * Counts time in command for promotions: a leader with soldiers under it, or a senior NCO serving
     * beside its officer, earns {@code ticks} of leadership time.
     */
    public static void creditLeadership(Collection<RecruitEntity> soldiers, long ticks) {
        for (RecruitEntity soldier : soldiers) {
            Node node = nodeOf(soldier);
            if (node == null) continue;
            boolean leading = node.role == Role.LEADER && node.size > 1 || node.role == Role.STAFF && soldier.getRank().isNco();
            if (leading) soldier.getServiceRecord().addLeadTicks(ticks);
        }
    }

    /** Counts time each soldier spends under the leader it answers to (see {@link com.villagerarmy.entity.LeaderBonds}). */
    public static void creditBonds(Collection<RecruitEntity> soldiers, long ticks) {
        for (RecruitEntity soldier : soldiers) {
            RecruitEntity leader = leaderOf(soldier);
            if (leader != null) soldier.getLeaderBonds().serve(leader.getUUID(), ticks);
        }
    }

    /** Who takes over a fallen leader's unit: its staff NCO, or its most senior soldier. */
    @Nullable
    static RecruitEntity successorOf(Node node) {
        if (node.staff != null && node.staff.usable()) return node.staff.soldier;
        return node.children.stream().filter(Node::usable).map(n -> n.soldier)
                .min(ArmyGathering.SENIORITY).orElse(null);
    }

    /** Works out the commander's units now, from every loaded soldier. */
    public static void refresh(MinecraftServer server, UUID owner) {
        List<RecruitEntity> hired = new ArrayList<>();
        for (RecruitEntity soldier : PromotionBoard.soldiersOf(server, owner)) {
            if (soldier.isHired()) hired.add(soldier);
        }
        recompute(owner, hired);
    }

    /** Forgets every army (tests). */
    public static void reset() {
        ARMIES.clear();
        GENERAL_GRADE.clear();
        HAS_CSM.clear();
    }
}
