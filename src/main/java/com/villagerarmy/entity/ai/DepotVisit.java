package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.Lids;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One soldier's trip to a depot: walk up to it, open it, do what it came for, and close it again.
 * Goals tick this every tick until it's no longer {@link State#UNDER_WAY}.
 */
final class DepotVisit {
    enum State { UNDER_WAY, DONE, FAILED }

    /** How far a soldier reaches from its feet to the middle of a chest. */
    private static final double REACH = 2.6D;
    /** Ticks the lid stays up, and when in that time things change hands. */
    private static final int OPEN_TICKS = 24;
    private static final int HANDS_IN = 12;
    /** Ticks without getting any closer before a depot counts as out of reach. */
    private static final int GIVE_UP_TICKS = 300;
    /** From this close it looks for a spot beside the chest instead of just heading its way. */
    private static final double CLOSE = 24.0D;

    private final RecruitEntity recruit;
    private final Depot depot;
    private final Vec3 center;
    private int repathTicks;
    private int openTicks;
    private int stuckTicks;
    private double bestDistance = Double.MAX_VALUE;

    DepotVisit(RecruitEntity recruit, Depot depot) {
        this.recruit = recruit;
        this.depot = depot;
        this.center = Vec3.atCenterOf(depot.pos());
    }

    Depot depot() {
        return depot;
    }

    /** One tick of the trip. {@code hands} runs once, with the depot open. */
    State tick(double speed, Consumer<Stock> hands) {
        if (!(recruit.level() instanceof ServerLevel level)) return State.FAILED;
        if (openTicks > 0) {
            recruit.getLookControl().setLookAt(center.x, center.y, center.z);
            if (--openTicks == HANDS_IN) {
                Stock stock = SupplyNetwork.stock(level, depot);
                if (stock == null) {
                    openTicks = 0;
                    return State.FAILED;
                }
                hands.accept(stock);
                recruit.swing(InteractionHand.MAIN_HAND);
            }
            if (openTicks > 0) return State.UNDER_WAY;
            Lids.setOpen(level, depot.pos(), false);
            return State.DONE;
        }
        if (!level.isLoaded(depot.pos()) || SupplyNetwork.itemsAt(level, depot.pos()) == null) return State.FAILED;
        double distance = recruit.position().distanceTo(center);
        if (distance <= REACH && canSee(level, recruit.getEyePosition())) {
            recruit.getNavigation().stop();
            recruit.setRunning(false);
            // A weapon put away for a meal would get in the way: finish eating first.
            if (recruit.isEatingFood()) return State.UNDER_WAY;
            Lids.setOpen(level, depot.pos(), true);
            openTicks = OPEN_TICKS;
            return State.UNDER_WAY;
        }
        if (distance < bestDistance - 0.5D) {
            bestDistance = distance;
            stuckTicks = 0;
        } else if (++stuckTicks > GIVE_UP_TICKS) {
            return State.FAILED;
        }
        if (--repathTicks <= 0) {
            repathTicks = 20;
            walk(level, distance, speed);
        }
        return State.UNDER_WAY;
    }

    /** Closes the lid if the trip is cut short. */
    void stop() {
        if (openTicks > 0 && recruit.level() instanceof ServerLevel level) Lids.setOpen(level, depot.pos(), false);
        openTicks = 0;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    private void walk(ServerLevel level, double distance, double speed) {
        if (recruit.isMovementBusy()) return;
        if (distance <= CLOSE) {
            Set<BlockPos> spots = spotsBeside(level);
            Path path = spots.isEmpty() ? null : recruit.getNavigation().createPath(spots, 0);
            if (path != null && recruit.getNavigation().moveTo(path, speed)) return;
        }
        MovementHelper.moveTowards(recruit, Vec3.atBottomCenterOf(depot.pos()), speed);
    }

    /** Places beside the depot where a soldier can stand and get at it. */
    private Set<BlockPos> spotsBeside(ServerLevel level) {
        Set<BlockPos> spots = new HashSet<>();
        BlockPos pos = depot.pos();
        for (BlockPos spot : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 1, 2))) {
            Vec3 feet = Vec3.atBottomCenterOf(spot);
            if (feet.distanceTo(center) > REACH - 0.2D || !MovementHelper.canStandAt(recruit, spot)) continue;
            if (canSee(level, feet.add(0.0D, recruit.getEyeHeight(), 0.0D))) spots.add(spot.immutable());
        }
        return spots;
    }

    /** Whether nothing stands between a soldier's eyes and the depot, so it isn't reached through a wall. */
    private boolean canSee(ServerLevel level, Vec3 eyes) {
        BlockHitResult hit = level.clip(new ClipContext(eyes, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, recruit));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(depot.pos())
                || hit.getBlockPos().equals(DepotData.otherHalf(level, depot.pos()));
    }
}
