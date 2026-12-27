package com.villagerarmy.supply;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Which upkeep chests a soldier uses:
 * <ol>
 *   <li>Its own store: the chest closest to its post, and any that stand right beside that one. A chest
 *       its commander assigned to it comes before all others.</li>
 *   <li>The main chest, when its own store is out of something.</li>
 *   <li>Any other chest, but only once it has nothing left at all, so the food in a guard tower is still
 *       there when the guards need it.</li>
 * </ol>
 * A chest assigned to some soldiers is never used by anyone else.
 */
public final class UpkeepChests {
    /** Chests this close together, on about the same floor, count as one store: one for food and one for arrows, say. */
    private static final double SAME_STORE = 6.0D;
    private static final int SAME_FLOOR = 3;

    private UpkeepChests() {}

    /** Where a soldier belongs: its post, or where it is now if it has none or is far away from it. */
    public static Vec3 post(RecruitEntity soldier, double range) {
        BlockPos post = switch (soldier.getMode()) {
            case HOLD -> soldier.getOrders().holdPos();
            case WANDER, SUPPLY -> soldier.getOrders().anchor();
            case PATROL -> soldier.getOrders().patrolCenter();
            // A route can go a long way, so there it's whatever is close at the time.
            case FOLLOW, PROTECT, ROUTE -> null;
        };
        if (post == null) return soldier.position();
        Vec3 at = Vec3.atBottomCenterOf(post);
        return at.closerThan(soldier.position(), range) ? at : soldier.position();
    }

    /** Whether a soldier may take from a depot at all. */
    public static boolean mayUse(RecruitEntity soldier, Depot depot) {
        return !depot.isReserved() || depot.reservedFor().contains(soldier.getUUID());
    }

    /** Whether two chests stand close enough together to count as one store. */
    static boolean isSameStore(Depot a, Depot b) {
        return a.pos().closerThan(b.pos(), SAME_STORE) && Math.abs(a.pos().getY() - b.pos().getY()) <= SAME_FLOOR;
    }

    /**
     * A soldier's own chests, nearest to its post first. Empty if there are none within range.
     *
     * @param skip chests to leave out, because it couldn't get to them
     */
    public static List<Depot> ownStore(RecruitEntity soldier, double range, Predicate<Depot> skip) {
        if (!(soldier.level() instanceof ServerLevel level) || soldier.getOwnerUUID() == null) return List.of();
        Vec3 post = post(soldier, range);
        List<Depot> close = DepotData.get(level).of(soldier.getOwnerUUID(), DepotType.UPKEEP).stream()
                .filter(d -> mayUse(soldier, d) && !skip.test(d) && Vec3.atCenterOf(d.pos()).closerThan(post, range))
                .filter(d -> !level.isLoaded(d.pos()) || SupplyNetwork.itemsAt(level, d.pos()) != null)
                .sorted(Comparator.comparingDouble(d -> Vec3.atCenterOf(d.pos()).distanceToSqr(post))).toList();
        if (close.isEmpty()) return close;
        boolean assigned = close.stream().anyMatch(Depot::isReserved);
        List<Depot> choice = assigned ? close.stream().filter(Depot::isReserved).toList() : close;
        Depot closest = choice.get(0);
        return choice.stream().filter(d -> isSameStore(d, closest)).toList();
    }

    /** What's in a soldier's own chests. */
    public static List<Stock> ownStocks(RecruitEntity soldier, double range, Predicate<Depot> skip) {
        if (!(soldier.level() instanceof ServerLevel level)) return List.of();
        return ownStore(soldier, range, skip).stream().map(d -> SupplyNetwork.stock(level, d)).filter(Objects::nonNull).toList();
    }

    /** The main chest, if it's within range of the soldier and not already among its own. */
    @Nullable
    public static Stock main(RecruitEntity soldier, double range, List<Stock> own) {
        return otherStocks(soldier, range, own).stream().filter(s -> s.depot().main()).findFirst().orElse(null);
    }

    /** The rest of the chests a soldier may use, nearest first. */
    public static List<Stock> otherStocks(RecruitEntity soldier, double range, List<Stock> own) {
        return SupplyNetwork.near(soldier, DepotType.UPKEEP, range).stream()
                .filter(s -> mayUse(soldier, s.depot()) && own.stream().noneMatch(o -> o.depot().pos().equals(s.depot().pos()))).toList();
    }
}
