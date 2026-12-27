package com.villagerarmy.supply;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a commander sees of one of their depots.
 *
 * @param reserved whether it was assigned to certain soldiers
 * @param soldiers how many use it: those it's assigned to, or those posted closest to it
 * @param food     meals in it, or {@link #UNKNOWN} if it isn't loaded
 * @param arrows   arrows in it
 */
public record DepotView(BlockPos pos, DepotType type, boolean main, boolean reserved, int soldiers, int food, int arrows) {
    public static final int UNKNOWN = -1;

    /** Whether there's anything to say about who uses it and what's in it. */
    public boolean hasDetails() {
        return type == DepotType.UPKEEP && food != UNKNOWN;
    }

    /** Lang key for its name. */
    public String translationKey() {
        return reserved ? "depot.villagerarmy.reserved_upkeep" : type.translationKey(main);
    }

    /** All of a commander's depots in a dimension, as they are right now. */
    public static List<DepotView> of(ServerLevel level, UUID owner) {
        List<Depot> depots = DepotData.get(level).of(owner);
        if (depots.isEmpty()) return List.of();
        Map<BlockPos, Integer> posted = countPosted(level, owner);
        List<DepotView> views = new ArrayList<>();
        for (Depot depot : depots) {
            IItemHandler items = depot.type() == DepotType.UPKEEP ? SupplyNetwork.itemsAt(level, depot.pos()) : null;
            Stock stock = items == null ? null : new Stock(depot, items);
            views.add(new DepotView(depot.pos(), depot.type(), depot.main(), depot.isReserved(),
                    depot.isReserved() ? depot.reservedFor().size() : posted.getOrDefault(depot.pos(), 0),
                    stock == null ? UNKNOWN : stock.count(DepotService::isFood), stock == null ? 0 : stock.count(Stock.ARROWS)));
        }
        return views;
    }

    /** How many soldiers have each chest as their own. The ones on the move with someone don't count. */
    private static Map<BlockPos, Integer> countPosted(ServerLevel level, UUID owner) {
        Map<BlockPos, Integer> counts = new HashMap<>();
        double range = Config.UPKEEP_RANGE.get();
        for (RecruitEntity soldier : level.getEntities(ModEntities.RECRUIT.get(), r -> r.isAlive() && owner.equals(r.getOwnerUUID())
                && r.getMode() != MovementMode.FOLLOW && r.getMode() != MovementMode.PROTECT)) {
            for (Depot depot : UpkeepChests.ownStore(soldier, range, d -> false)) counts.merge(depot.pos(), 1, Integer::sum);
        }
        return counts;
    }
}
