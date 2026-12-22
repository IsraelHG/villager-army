package com.villagerarmy.supply;

import com.villagerarmy.VillagerArmy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forgets a depot the moment its chest is gone, however it went (broken, blown up, replaced by a
 * command), so a new chest in the same spot isn't taken for the old one. When only the marked half
 * of a double chest is gone, the other half carries on as the depot.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class DepotWatch {
    private DepotWatch() {}

    @SubscribeEvent
    public static void onBlockChanged(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        DepotData data = DepotData.get(level);
        Depot depot = data.exactlyAt(pos);
        if (depot == null || !level.isLoaded(pos) || SupplyNetwork.itemsAt(level, pos) != null) return;
        BlockPos rest = remainingHalf(level, pos);
        if (rest == null) {
            data.unmark(level, depot);
        } else {
            data.move(level, depot, rest);
        }
    }

    /** The half that's left of a double chest. It still points at the lost half when this runs. */
    private static BlockPos remainingHalf(ServerLevel level, BlockPos lost) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = lost.relative(side);
            if (level.isLoaded(next) && lost.equals(DepotData.otherHalf(level, next))) return next;
        }
        return null;
    }
}
