package com.villagerarmy.army;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps track of which of a commander's soldiers are together. Every two seconds it sorts the loaded
 * soldiers into groups of those standing near each other, and remembers the groups between looks, so
 * it can tell when:
 * <ul>
 *   <li><b>a detachment rejoins the army</b>, after at least a minute apart: its highest-ranking
 *       soldier announces itself the way its rank would, and the highest-ranking soldier of the
 *       group it joins answers;</li>
 *   <li><b>someone is in charge</b>: every so often the highest-ranking soldier of each group says
 *       something a leader of its rank would, and one of the lower ranks answers;</li>
 *   <li><b>units change</b>: the chain of command is worked out again (see {@link ChainOfCommand});</li>
 *   <li><b>the commander is back</b> after the army fought without them: the highest-ranking soldier
 *       near the commander gives a report (see {@link AwayReport}).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class ArmyGathering {
    private static final int CHECK_TICKS = 40;
    /** Soldiers this close to each other (or to someone close to them) count as together. */
    static final double TOGETHER = 10.0D;
    /** A group has to be apart this long for rejoining to count. */
    static final long APART_TICKS = 1200L;
    /** At most one reunion greeting per army this often. */
    private static final long GREETING_GAP = 1200L;
    /** The commander counts as back within this distance of a soldier. */
    private static final double BACK_DISTANCE = 10.0D;

    /** Per commander: each soldier's group label from the last look. */
    private static final Map<UUID, Map<UUID, Integer>> LABELS = new HashMap<>();
    /** When each label's group started being apart. */
    private static final Map<Integer, Long> SINCE = new HashMap<>();
    /** When each group's leader next speaks up. */
    private static final Map<Integer, Long> NEXT_LEAD = new HashMap<>();
    private static final Map<UUID, Long> LAST_GREETING = new HashMap<>();
    private static int nextLabel = 1;

    private ArmyGathering() {}

    /** Every two seconds, regroups each online player's army and lets its leaders speak. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % CHECK_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            look(server, player, now);
        }
        if (SINCE.size() > 4096) {
            SINCE.clear();
            NEXT_LEAD.clear();
            LABELS.clear();
        }
    }

    private static void look(MinecraftServer server, ServerPlayer player, long now) {
        List<RecruitEntity> soldiers = new ArrayList<>();
        List<RecruitEntity> hired = new ArrayList<>();
        for (RecruitEntity soldier : PromotionBoard.soldiersOf(server, player.getUUID())) {
            if (!soldier.isHired()) continue;
            hired.add(soldier);
            if (!soldier.isSleeping()) soldiers.add(soldier);
        }
        ChainOfCommand.recompute(player.getUUID(), hired);
        ChainOfCommand.creditLeadership(hired, CHECK_TICKS);
        ChainOfCommand.creditBonds(hired, CHECK_TICKS);
        if (soldiers.isEmpty()) return;
        List<List<RecruitEntity>> groups = together(soldiers);
        Map<UUID, Integer> old = LABELS.getOrDefault(player.getUUID(), Map.of());
        Map<UUID, Integer> labels = new HashMap<>();

        // A group that split: the biggest part keeps the label, the others start being apart now.
        Map<Integer, List<RecruitEntity>> keeper = new HashMap<>();
        for (List<RecruitEntity> group : groups) {
            for (Map.Entry<Integer, Integer> count : labelCounts(group, old).entrySet()) {
                List<RecruitEntity> best = keeper.get(count.getKey());
                if (best == null || labelCounts(best, old).getOrDefault(count.getKey(), 0) < count.getValue()) {
                    keeper.put(count.getKey(), group);
                }
            }
        }

        for (List<RecruitEntity> group : groups) {
            Map<Integer, List<RecruitEntity>> parts = new HashMap<>();
            List<RecruitEntity> unknown = new ArrayList<>();
            for (RecruitEntity soldier : group) {
                Integer label = old.get(soldier.getUUID());
                if (label == null) {
                    unknown.add(soldier);
                    continue;
                }
                if (keeper.get(label) != group) {
                    // Split off from its old group.
                    label = -label;
                }
                parts.computeIfAbsent(label, l -> new ArrayList<>()).add(soldier);
            }
            // Labels of parts that split off become new groups, apart from now.
            Map<Integer, List<RecruitEntity>> renamed = new HashMap<>();
            for (Map.Entry<Integer, List<RecruitEntity>> part : parts.entrySet()) {
                int label = part.getKey();
                if (label < 0) {
                    label = nextLabel++;
                    SINCE.put(label, now);
                }
                renamed.computeIfAbsent(label, l -> new ArrayList<>()).addAll(part.getValue());
            }

            int main;
            if (renamed.isEmpty()) {
                main = nextLabel++;
                SINCE.put(main, now);
            } else {
                // The biggest part is the army it joins; ties go to the group apart longest.
                main = renamed.entrySet().stream()
                        .max(Comparator.<Map.Entry<Integer, List<RecruitEntity>>>comparingInt(e -> e.getValue().size())
                                .thenComparingLong(e -> -SINCE.getOrDefault(e.getKey(), now)))
                        .map(Map.Entry::getKey).orElseThrow();
            }
            List<RecruitEntity> arrivals = new ArrayList<>();
            for (Map.Entry<Integer, List<RecruitEntity>> part : renamed.entrySet()) {
                if (part.getKey() == main) continue;
                if (now - SINCE.getOrDefault(part.getKey(), now) >= APART_TICKS) arrivals.addAll(part.getValue());
            }
            for (RecruitEntity soldier : group) labels.put(soldier.getUUID(), main);
            if (!arrivals.isEmpty()) {
                List<RecruitEntity> stayed = new ArrayList<>(renamed.get(main));
                greet(player.getUUID(), arrivals, stayed, now);
            }
            lead(main, group, now);
        }
        LABELS.put(player.getUUID(), labels);

        AwayReport.deliverIfBack(player, soldiers, BACK_DISTANCE);
    }

    /** Sorts soldiers into groups of those within {@link #TOGETHER} blocks of each other, chained. */
    static List<List<RecruitEntity>> together(List<RecruitEntity> soldiers) {
        int n = soldiers.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        double reach = TOGETHER * TOGETHER;
        for (int i = 0; i < n; i++) {
            RecruitEntity a = soldiers.get(i);
            for (int j = i + 1; j < n; j++) {
                RecruitEntity b = soldiers.get(j);
                if (a.level() == b.level() && a.distanceToSqr(b) <= reach) parent[find(parent, i)] = find(parent, j);
            }
        }
        Map<Integer, List<RecruitEntity>> groups = new HashMap<>();
        for (int i = 0; i < n; i++) groups.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(soldiers.get(i));
        return new ArrayList<>(groups.values());
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static Map<Integer, Integer> labelCounts(List<RecruitEntity> group, Map<UUID, Integer> labels) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (RecruitEntity soldier : group) {
            Integer label = labels.get(soldier.getUUID());
            if (label != null) counts.merge(label, 1, Integer::sum);
        }
        return counts;
    }

    /** Higher rank first, then higher level, then health. */
    public static final Comparator<RecruitEntity> SENIORITY = Comparator
            .comparingInt((RecruitEntity r) -> r.getRank().seniority())
            .thenComparingInt(RecruitEntity::getExperienceLevel)
            .thenComparingDouble(RecruitEntity::getHealth)
            .reversed();

    /** The highest-ranking soldier in the list, by {@link #SENIORITY}, or null if it is empty. */
    @Nullable
    public static RecruitEntity senior(List<RecruitEntity> soldiers) {
        return soldiers.stream().min(SENIORITY).orElse(null);
    }

    private static boolean anyFighting(List<RecruitEntity> soldiers) {
        for (RecruitEntity soldier : soldiers) {
            if (soldier.getTarget() != null) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- rejoining

    static void greet(UUID owner, List<RecruitEntity> arrivals, List<RecruitEntity> stayed, long now) {
        if (stayed.isEmpty() || anyFighting(arrivals) || anyFighting(stayed)) return;
        Long last = LAST_GREETING.get(owner);
        if (last != null && now - last < GREETING_GAP && now >= last) return;
        RecruitEntity arriving = senior(arrivals);
        RecruitEntity host = senior(stayed);
        if (arriving == null || host == null || arriving.getChatter().isBusy() || host.getChatter().isBusy()) return;
        LAST_GREETING.put(owner, now);
        arriving.getChatter().arrive(host);
    }

    // ---------------------------------------------------------------- leadership

    static void lead(int label, List<RecruitEntity> group, long now) {
        if (group.size() < 2) return;
        Long next = NEXT_LEAD.get(label);
        if (next == null) {
            NEXT_LEAD.put(label, now + leadInterval(group.get(0)));
            return;
        }
        if (now < next) return;
        NEXT_LEAD.put(label, now + leadInterval(group.get(0)));
        if (anyFighting(group)) return;
        RecruitEntity leader = senior(group);
        if (leader == null) return;
        List<RecruitEntity> below = group.stream()
                .filter(r -> r != leader && r.getRank().seniority() < leader.getRank().seniority() && !r.getChatter().isBusy())
                .toList();
        // Only someone who outranks somebody here is in charge.
        if (below.isEmpty() || leader.getChatter().isBusy()) return;
        RecruitEntity listener = below.get(leader.getRandom().nextInt(below.size()));
        leader.getChatter().lead(listener);
    }

    /** About one and a half times the idle chatter gap, give or take half. Off when idle chatter is off. */
    private static long leadInterval(RecruitEntity anyone) {
        if (Config.CHATTER_SECONDS.get() <= 0) return Long.MAX_VALUE / 2;
        int seconds = Math.max(30, Config.CHATTER_SECONDS.get());
        long base = seconds * 30L;
        return base / 2 + anyone.getRandom().nextInt((int) base + 1);
    }

    /** The next world has its own armies. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        reset();
    }

    /** Forgets everything. */
    public static void reset() {
        ChainOfCommand.reset();
        RankAbilities.reset();
        LABELS.clear();
        SINCE.clear();
        NEXT_LEAD.clear();
        LAST_GREETING.clear();
    }
}
