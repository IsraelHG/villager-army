package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.SupplyLoad;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.GearKind;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import com.villagerarmy.supply.SupplyPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/**
 * Supply duty: keeps the army's upkeep chests and armories stocked. It works out the next run (see
 * {@link SupplyPlanner}), walks to the source, loads up, carries it over and puts it away. With
 * nothing to do it waits at its post, where it was given the order.
 *
 * <p>A fight or a meal interrupts a run; it's picked up again afterwards. A soldier taken off duty
 * with a load still on its back brings that to the nearest place it belongs first (see the
 * {@code finishing} instance).
 */
public class RecruitSupplyGoal extends Goal {
    /** Ticks between looks for something to do. */
    private static final int PLAN_INTERVAL = 40;
    /** How long a depot it couldn't get to is left alone. */
    private static final long SKIP_TICKS = 2400L;
    private static final double AT_POST = 2.5D;

    private final RecruitEntity recruit;
    /** The instance that only gets rid of a load, for a soldier no longer on supply duty. */
    private final boolean finishing;
    private final Map<BlockPos, Long> skipped = new HashMap<>();
    @Nullable private SupplyPlanner.Run run;
    @Nullable private DepotVisit visit;
    @Nullable private Depot claimed;
    private boolean loaded;
    private int planTicks;
    private int repathTicks;

    public RecruitSupplyGoal(RecruitEntity recruit, boolean finishing) {
        this.recruit = recruit;
        this.finishing = finishing;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private SupplyLoad load() {
        return recruit.getSupplyLoad();
    }

    /** Where it works from: the post it was given supply duty at. */
    private Vec3 home() {
        BlockPos post = recruit.getOrders().anchor();
        return post == null || finishing ? recruit.position() : Vec3.atBottomCenterOf(post);
    }

    @Override
    public boolean canUse() {
        if (!recruit.isHired() || recruit.getTarget() != null || recruit.isPassenger() || recruit.isSleeping()) return false;
        boolean onDuty = recruit.getMode() == MovementMode.SUPPLY;
        if (!finishing) return onDuty;
        if (onDuty || load().isEmpty() || --planTicks > 0) return false;
        planTicks = PLAN_INTERVAL / 2;
        if (Errands.range(recruit, false) <= 0.0D) return false;
        if (dropPoint() != null) return true;
        // Nowhere to put it: the commander gets it, if they're here.
        if (recruit.getOwner() != null && recruit.getOwner().distanceTo(recruit) <= RecruitEntity.HAND_OFF_RANGE) {
            load().takeAll().forEach(recruit::handOff);
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (recruit.getTarget() != null || recruit.isPassenger() || recruit.isSleeping()) return false;
        return finishing ? recruit.getMode() != MovementMode.SUPPLY && !load().isEmpty()
                : recruit.getMode() == MovementMode.SUPPLY;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        planTicks = 0;
        repathTicks = 0;
    }

    /** The run itself is kept, to be picked up again after a fight. */
    @Override
    public void stop() {
        if (visit != null) visit.stop();
        visit = null;
        recruit.setRunning(false);
        if (finishing || recruit.getMode() != MovementMode.SUPPLY) endRun();
    }

    private void endRun() {
        claim(null);
        run = null;
        loaded = false;
        visit = null;
    }

    private void claim(@Nullable Depot depot) {
        if (claimed != null) SupplyNetwork.setDelivering(recruit, claimed, false);
        claimed = depot;
        if (depot != null) SupplyNetwork.setDelivering(recruit, depot, true);
    }

    @Override
    public void tick() {
        recruit.setSupplySpot(recruit.position());
        if (visit == null && !nextVisit()) {
            waitAtPost();
            return;
        }
        // Steady and careful, the way you'd carry a barrel through a base: a little quicker empty-handed.
        boolean light = load().isEmpty();
        recruit.setRunning(false);
        DepotVisit current = visit;
        DepotVisit.State state = current.tick(light ? MovementHelper.ERRAND : MovementHelper.CARRY, this::handle);
        if (state == DepotVisit.State.UNDER_WAY) return;
        visit = null;
        planTicks = 0;
        if (state == DepotVisit.State.FAILED) {
            skipped.put(current.depot().pos(), recruit.level().getGameTime() + SKIP_TICKS);
            // A chest that was taken away is no cause for alarm; one it can't get to is.
            if (recruit.level() instanceof ServerLevel level && SupplyNetwork.itemsAt(level, current.depot().pos()) != null) {
                recruit.getChatter().sayNow(RecruitChatter.Topic.SUPPLY_STUCK);
            }
            endRun();
        } else if (loaded || load().isEmpty()) {
            endRun();
        } else {
            loaded = true;
        }
    }

    /** Works out where to go next. Returns whether there's anywhere to go. */
    private boolean nextVisit() {
        if (run != null) {
            // Loaded: on to where it's needed. Otherwise the run was interrupted on its way to the source.
            claim(claimed);
            visit = new DepotVisit(recruit, loaded ? run.to() : run.from());
            return true;
        }
        if (--planTicks > 0) return false;
        planTicks = PLAN_INTERVAL;
        long now = recruit.level().getGameTime();
        skipped.values().removeIf(until -> until < now || until > now + SKIP_TICKS);

        if (!load().isEmpty()) {
            // Left over from a run that didn't work out, or from before the world was last closed.
            Depot depot = dropPoint();
            if (depot == null) return false;
            loaded = true;
            visit = new DepotVisit(recruit, depot);
            return true;
        }
        if (finishing) return false;
        run = SupplyPlanner.plan(recruit, home(), load().slots(), this::isOutOfBounds);
        if (run == null) {
            if (SupplyPlanner.isMainOut(recruit, home()) && SupplyNetwork.mayWarn(recruit)) {
                recruit.getChatter().sayNow(RecruitChatter.Topic.SUPPLY_OUT);
            }
            return false;
        }
        loaded = false;
        // Everyone draws on the main depot, so gear going back there claims the armory it comes from.
        claim(run.surplus() ? run.from() : run.to());
        visit = new DepotVisit(recruit, run.from());
        return true;
    }

    private boolean isOutOfBounds(Depot depot) {
        return skipped.containsKey(depot.pos()) || !SupplyNetwork.canDeliver(recruit, depot);
    }

    @Nullable
    private Depot dropPoint() {
        return SupplyPlanner.dropPoint(recruit, load().first(), home(), d -> skipped.containsKey(d.pos()));
    }

    // ---------------------------------------------------------------- at a depot

    private void handle(Stock stock) {
        if (loaded) unload(stock);
        else if (run != null) loadUp(stock, run);
    }

    private void loadUp(Stock stock, SupplyPlanner.Run run) {
        stock.take(recruit::isWantedFood, run.food(), load()::add);
        stock.take(Stock.ARROWS, run.arrows(), load()::add);
        run.gear().forEach((kind, count) -> {
            for (int i = 0; i < count; i++) {
                // The good pieces go out to the soldiers; the worst of a pile goes back to the main armory.
                int slot = stock.best(s -> GearKind.of(s) == kind && GearKind.isUsable(s),
                        s -> run.surplus() ? -GearKind.rate(s) : GearKind.rate(s));
                if (slot < 0 || stock.takeFrom(slot, 1, load()::add) == 0) return;
            }
        });
        if (!load().isEmpty()) recruit.getChatter().event(RecruitChatter.Topic.SUPPLY_LOAD);
    }

    private void unload(Stock stock) {
        boolean any = false;
        boolean full = false;
        for (ItemStack stack : load().takeAll()) {
            boolean belongs = (GearKind.of(stack) != null) == (stock.depot().type() == DepotType.ARMORY);
            ItemStack rest = belongs ? stock.put(stack) : stack;
            any |= rest.getCount() < stack.getCount();
            full |= belongs && !rest.isEmpty();
            if (!rest.isEmpty()) load().add(rest);
        }
        // Full up: take the rest somewhere else.
        if (full) skipped.put(stock.depot().pos(), recruit.level().getGameTime() + SKIP_TICKS);
        if (any) recruit.getChatter().event(RecruitChatter.Topic.SUPPLY_DROP);
    }

    private void waitAtPost() {
        if (finishing) return;
        Vec3 post = home();
        if (recruit.position().distanceTo(post) <= AT_POST) {
            if (!recruit.getNavigation().isDone()) recruit.getNavigation().stop();
            return;
        }
        if (--repathTicks > 0) return;
        repathTicks = 20;
        recruit.setRunning(false);
        MovementHelper.moveTowards(recruit, post, MovementHelper.WALK);
    }
}
