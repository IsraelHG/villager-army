package com.villagerarmy.supply;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Finds depots for soldiers and keeps them out of each other's way: only a couple restock at one
 * depot at a time, so a wall never empties out all at once, and only one supply soldier makes for
 * the same depot.
 */
public final class SupplyNetwork {
    /** Soldiers restocking at one depot at once. */
    public static final int VISITORS = 2;
    /** How long a place is held for a soldier that never shows up. */
    private static final long HOLD_TICKS = 1200L;
    /** An army is told its stores are empty this often at most. */
    private static final long WARNING_GAP = 6000L;

    private static final Map<GlobalPos, Map<UUID, Long>> VISITS = new HashMap<>();
    private static final Map<GlobalPos, Map<UUID, Long>> DELIVERIES = new HashMap<>();
    private static final Map<UUID, Long> LAST_WARNING = new HashMap<>();

    private SupplyNetwork() {}

    /** The item handler of a block, or null if it has none or isn't loaded. */
    @Nullable
    public static IItemHandler itemsAt(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null ? null : entity.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
    }

    /** What a depot holds, or null if it isn't loaded. One whose chest is gone is forgotten on the spot. */
    @Nullable
    public static Stock stock(ServerLevel level, Depot depot) {
        if (!level.isLoaded(depot.pos())) return null;
        IItemHandler items = itemsAt(level, depot.pos());
        if (items == null) {
            DepotData.get(level).unmark(level, depot);
            return null;
        }
        return new Stock(depot, items);
    }

    /** A commander's loaded depots of one type within {@code range} of a point, nearest first. */
    public static List<Stock> near(ServerLevel level, UUID owner, DepotType type, Vec3 from, double range) {
        List<Stock> found = new ArrayList<>();
        for (Depot depot : DepotData.get(level).of(owner, type)) {
            if (distanceSqr(depot, from) > range * range) continue;
            Stock stock = stock(level, depot);
            if (stock != null) found.add(stock);
        }
        found.sort(Comparator.comparingDouble(s -> distanceSqr(s.depot(), from)));
        return found;
    }

    /** Like {@link #near(ServerLevel, UUID, DepotType, Vec3, double)}, for a hired soldier from where it stands. */
    public static List<Stock> near(RecruitEntity soldier, DepotType type, double range) {
        if (!(soldier.level() instanceof ServerLevel level) || soldier.getOwnerUUID() == null) return List.of();
        return near(level, soldier.getOwnerUUID(), type, soldier.position(), range);
    }

    private static double distanceSqr(Depot depot, Vec3 from) {
        return Vec3.atCenterOf(depot.pos()).distanceToSqr(from);
    }

    // ---------------------------------------------------------------- taking turns

    /** Whether there's a place for this soldier at a depot. */
    public static boolean canVisit(RecruitEntity soldier, Depot depot) {
        return isFree(VISITS, soldier, depot, VISITORS);
    }

    /** Takes a place at a depot, or gives it up. */
    public static void setVisiting(RecruitEntity soldier, Depot depot, boolean visiting) {
        hold(VISITS, soldier, depot, visiting);
    }

    /** Whether no other supply soldier is on its way to a depot. */
    public static boolean canDeliver(RecruitEntity soldier, Depot depot) {
        return isFree(DELIVERIES, soldier, depot, 1);
    }

    /** Claims a depot for a delivery, or lets it go. */
    public static void setDelivering(RecruitEntity soldier, Depot depot, boolean delivering) {
        hold(DELIVERIES, soldier, depot, delivering);
    }

    private static boolean isFree(Map<GlobalPos, Map<UUID, Long>> held, RecruitEntity soldier, Depot depot, int places) {
        Map<UUID, Long> here = held.get(GlobalPos.of(soldier.level().dimension(), depot.pos()));
        if (here == null) return true;
        long now = soldier.level().getGameTime();
        here.values().removeIf(until -> until < now || until > now + HOLD_TICKS);
        return here.containsKey(soldier.getUUID()) || here.size() < places;
    }

    private static void hold(Map<GlobalPos, Map<UUID, Long>> held, RecruitEntity soldier, Depot depot, boolean on) {
        GlobalPos key = GlobalPos.of(soldier.level().dimension(), depot.pos());
        if (on) {
            held.computeIfAbsent(key, k -> new HashMap<>()).put(soldier.getUUID(), soldier.level().getGameTime() + HOLD_TICKS);
            return;
        }
        Map<UUID, Long> here = held.get(key);
        if (here == null) return;
        here.remove(soldier.getUUID());
        if (here.isEmpty()) held.remove(key);
    }

    /** Whether it's been long enough to warn this army about empty stores again. Counts as the warning if so. */
    public static boolean mayWarn(RecruitEntity soldier) {
        UUID owner = soldier.getOwnerUUID();
        if (owner == null) return false;
        long now = soldier.level().getGameTime();
        Long last = LAST_WARNING.get(owner);
        if (last != null && now >= last && now - last < WARNING_GAP) return false;
        LAST_WARNING.put(owner, now);
        return true;
    }
}
