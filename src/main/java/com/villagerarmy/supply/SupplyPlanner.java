package com.villagerarmy.supply;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Decides a supply soldier's next run, the way a person keeping stores would:
 * <ol>
 *   <li>With a main depot, whichever depot is lowest gets topped up from it, once it's down to half
 *       of what it should hold.</li>
 *   <li>With no main depot, or once the main one has run out, the rest are evened out: some from the
 *       fullest goes to the emptiest.</li>
 *   <li>Gear piling up at an outlying armory, where soldiers leave what they pick up, goes back to the
 *       main armory to be shared out.</li>
 * </ol>
 * Food and arrows come before gear.
 */
public final class SupplyPlanner {
    /** An outlying armory with more than this many times its share of a kind sends the extra back. */
    private static final int SURPLUS = 3;
    /** Chests closer to even than this aren't worth a trip. */
    private static final int LEAST_FOOD = 16;
    private static final int LEAST_ARROWS = 32;

    private SupplyPlanner() {}

    /**
     * One run: what to load at {@code from} and bring to {@code to}.
     *
     * @param gear    how many pieces of each kind
     * @param surplus whether it's extra gear going back, so the worst goes instead of the best
     */
    public record Run(Depot from, Depot to, int food, int arrows, Map<GearKind, Integer> gear, boolean surplus) {}

    /**
     * The next run for a soldier, or null if everything is as it should be.
     *
     * @param home  where it works from; only depots within the configured range of here count
     * @param slots how many stacks it can carry
     * @param skip  depots to leave out: ones it couldn't reach, or that someone else is seeing to
     */
    @Nullable
    public static Run plan(RecruitEntity soldier, Vec3 home, int slots, Predicate<Depot> skip) {
        Run run = planUpkeep(soldier, stocks(soldier, DepotType.UPKEEP, home, skip));
        return run != null ? run : planArmories(stocks(soldier, DepotType.ARMORY, home, skip), slots);
    }

    private static List<Stock> stocks(RecruitEntity soldier, DepotType type, Vec3 home, Predicate<Depot> skip) {
        if (!(soldier.level() instanceof ServerLevel level) || soldier.getOwnerUUID() == null) return List.of();
        return SupplyNetwork.near(level, soldier.getOwnerUUID(), type, home, Config.SUPPLY_RANGE.get()).stream()
                .filter(s -> !skip.test(s.depot())).toList();
    }

    @Nullable
    private static Stock mainOf(List<Stock> stocks) {
        return stocks.stream().filter(s -> s.depot().main()).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- food and arrows

    @Nullable
    private static Run planUpkeep(RecruitEntity soldier, List<Stock> stocks) {
        if (stocks.size() < 2) return null;
        Predicate<ItemStack> food = soldier::isWantedFood;
        int fullFood = Config.UPKEEP_FOOD.get();
        int fullArrows = Config.UPKEEP_ARROWS.get();
        Stock main = mainOf(stocks);
        int mainFood = main == null ? 0 : main.count(food);
        int mainArrows = main == null ? 0 : main.count(Stock.ARROWS);

        Run best = null;
        double lowest = Double.MAX_VALUE;
        for (Stock stock : stocks) {
            if (main == null || stock == main) continue;
            int hasFood = stock.count(food);
            int hasArrows = stock.count(Stock.ARROWS);
            double foodLevel = mainFood > 0 && hasFood * 2 < fullFood ? (double) hasFood / fullFood : 1.0D;
            double arrowLevel = mainArrows > 0 && hasArrows * 2 < fullArrows ? (double) hasArrows / fullArrows : 1.0D;
            double level = Math.min(foodLevel, arrowLevel);
            if (level >= 1.0D || level >= lowest) continue;
            lowest = level;
            // Going there anyway, so bring it up to full on both.
            best = new Run(main.depot(), stock.depot(), atMost(fullFood - hasFood, mainFood),
                    atMost(fullArrows - hasArrows, mainArrows), Map.of(), false);
        }
        if (best != null) return best;
        if (mainFood == 0) best = evenOut(stocks, food, fullFood, LEAST_FOOD, true);
        if (best == null && mainArrows == 0) best = evenOut(stocks, Stock.ARROWS, fullArrows, LEAST_ARROWS, false);
        return best;
    }

    private static int atMost(int wanted, int available) {
        return Math.max(0, Math.min(wanted, available));
    }

    /** Half the difference between the fullest chest and the emptiest, if it's worth the walk. */
    @Nullable
    private static Run evenOut(List<Stock> stocks, Predicate<ItemStack> test, int full, int least, boolean food) {
        Stock rich = null;
        Stock poor = null;
        int most = 0;
        int fewest = Integer.MAX_VALUE;
        for (Stock stock : stocks) {
            if (stock.depot().main()) continue;
            int count = stock.count(test);
            // A chest assigned to someone gets its share, but nothing is taken out of it for the others.
            if (count > most && !stock.depot().isReserved()) {
                most = count;
                rich = stock;
            }
            if (count < fewest) {
                fewest = count;
                poor = stock;
            }
        }
        if (rich == null || rich == poor || fewest * 2 >= full || most - fewest < least) return null;
        int amount = Math.min((most - fewest) / 2, full - fewest);
        return new Run(rich.depot(), poor.depot(), food ? amount : 0, food ? 0 : amount, Map.of(), false);
    }

    /** Whether some chest is low on something the main one has run out of. */
    public static boolean isMainOut(RecruitEntity soldier, Vec3 home) {
        List<Stock> stocks = stocks(soldier, DepotType.UPKEEP, home, d -> false);
        Stock main = mainOf(stocks);
        if (main == null) return false;
        Predicate<ItemStack> food = soldier::isWantedFood;
        boolean noFood = !main.has(food);
        boolean noArrows = !main.has(Stock.ARROWS);
        return stocks.stream().anyMatch(s -> s != main && (noFood && s.count(food) * 2 < Config.UPKEEP_FOOD.get()
                || noArrows && s.count(Stock.ARROWS) * 2 < Config.UPKEEP_ARROWS.get()));
    }

    // ---------------------------------------------------------------- finding room

    /**
     * Where to put something a soldier still carries: whichever depot of the right type has the least of
     * it and room for more, the main one last. Null if nowhere has room.
     */
    @Nullable
    public static Depot dropPoint(RecruitEntity soldier, ItemStack stack, Vec3 home, Predicate<Depot> skip) {
        if (stack.isEmpty()) return null;
        GearKind kind = GearKind.of(stack);
        Depot best = null;
        int least = Integer.MAX_VALUE;
        for (Stock stock : stocks(soldier, kind == null ? DepotType.UPKEEP : DepotType.ARMORY, home, skip)) {
            if (!stock.hasRoomFor(stack)) continue;
            int count = stock.depot().main() ? Integer.MAX_VALUE - 1
                    : kind != null ? stock.count(kind) : stock.count(Stock.ARROWS.test(stack) ? Stock.ARROWS : soldier::isWantedFood);
            if (count >= least) continue;
            least = count;
            best = stock.depot();
        }
        return best;
    }

    // ---------------------------------------------------------------- gear

    @Nullable
    private static Run planArmories(List<Stock> stocks, int slots) {
        int share = Config.ARMORY_STOCK.get();
        if (stocks.size() < 2 || share <= 0) return null;
        Map<Stock, Map<GearKind, Integer>> counts = new HashMap<>();
        for (Stock stock : stocks) {
            Map<GearKind, Integer> held = new EnumMap<>(GearKind.class);
            for (GearKind kind : GearKind.values()) held.put(kind, stock.count(kind));
            counts.put(stock, held);
        }
        Stock main = mainOf(stocks);
        if (main != null) {
            Run run = shareOut(stocks, main, counts, share, slots);
            if (run == null) run = sendBack(stocks, main, counts, share, slots);
            if (run != null) return run;
        }
        // What the main armory can't provide is evened out between the rest.
        for (GearKind kind : GearKind.values()) {
            if (main != null && counts.get(main).get(kind) > 0) continue;
            Stock rich = null;
            Stock poor = null;
            for (Stock stock : stocks) {
                if (stock == main) continue;
                int count = counts.get(stock).get(kind);
                if (rich == null || count > counts.get(rich).get(kind)) rich = stock;
                if (stock.hasEmptySlot() && (poor == null || count < counts.get(poor).get(kind))) poor = stock;
            }
            if (rich == null || poor == null || rich == poor) continue;
            int has = counts.get(poor).get(kind);
            int gap = counts.get(rich).get(kind) - has;
            if (gap < 2 || has >= share) continue;
            return new Run(rich.depot(), poor.depot(), 0, 0, Map.of(kind, Math.min(Math.min(gap / 2, share - has), slots)), false);
        }
        return null;
    }

    /** From the main armory to whichever is missing the most. */
    @Nullable
    private static Run shareOut(List<Stock> stocks, Stock main, Map<Stock, Map<GearKind, Integer>> counts, int share, int slots) {
        Run best = null;
        int most = 0;
        for (Stock stock : stocks) {
            if (stock == main || !stock.hasEmptySlot()) continue;
            Map<GearKind, Integer> gear = new EnumMap<>(GearKind.class);
            int total = 0;
            for (GearKind kind : GearKind.values()) {
                int wanted = Math.min(share - counts.get(stock).get(kind), counts.get(main).get(kind));
                wanted = Math.min(wanted, slots - total);
                if (wanted <= 0) continue;
                gear.put(kind, wanted);
                total += wanted;
            }
            if (total <= most) continue;
            most = total;
            best = new Run(main.depot(), stock.depot(), 0, 0, gear, false);
        }
        return best;
    }

    /** Extra gear at an outlying armory, back to the main one. */
    @Nullable
    private static Run sendBack(List<Stock> stocks, Stock main, Map<Stock, Map<GearKind, Integer>> counts, int share, int slots) {
        if (!main.hasEmptySlot()) return null;
        for (Stock stock : stocks) {
            if (stock == main) continue;
            Map<GearKind, Integer> gear = new EnumMap<>(GearKind.class);
            int total = 0;
            for (GearKind kind : GearKind.values()) {
                int extra = Math.min(counts.get(stock).get(kind) - share * SURPLUS, slots - total);
                if (extra <= 0) continue;
                gear.put(kind, extra);
                total += extra;
            }
            if (total > 0) return new Run(stock.depot(), main.depot(), 0, 0, gear, true);
        }
        return null;
    }
}
