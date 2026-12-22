package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.RecruitOrders;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.patrol.RoutePoint;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Walks a patrol route the way the commander walked it: running where they ran, sneaking (crouched)
 * where they sneaked, jumping where they jumped, and stopping to keep watch where they stopped.
 * <ul>
 *   <li>Points with nothing happening at them are walked past without stopping, so the walk flows.</li>
 *   <li>At the end it starts again, turns back, or holds the last point, as the route says.</li>
 *   <li>Off shift (a day or night route) it stands guard at the first point.</li>
 *   <li>A fight takes priority. Afterwards it picks the route up again at the nearest point.</li>
 *   <li>A point it can't reach is skipped; if it can't reach several in a row it reports it.</li>
 * </ul>
 */
public class RecruitRouteGoal extends Goal {
    /** Pace on a route, as a player's: walking, and sprinting with the run flag on. */
    static final double WALK = MovementHelper.WALK;
    /** A sprinting player's pace. */
    static final double RUN = MovementHelper.RUN;
    /** A sneaking player's pace. */
    static final double SNEAK = MovementHelper.modifierFor(1.3D);
    /** How close counts as reaching a point. */
    private static final double REACH = 0.7D;
    /** Plain points further ahead than this are never skipped over in one go. */
    private static final double LOOKAHEAD = 6.0D;
    /** Ticks without getting any closer before a point is given up. */
    private static final int GIVE_UP_TICKS = 100;
    /** Points given up in a row before the soldier reports it can't follow the route. */
    private static final int LOST_AFTER = 6;
    /** Further than this from the route, it heads for the nearest point instead of the next one. */
    private static final double REJOIN = 8.0D;

    private final RecruitEntity recruit;
    private int target = -1;
    private int waitLeft;
    private int repathTicks;
    private int stuckTicks;
    private double bestDistance;
    private int skippedInRow;
    private boolean onDuty = true;
    private boolean wasFighting;
    /** Where it looks while keeping watch, picked anew every two seconds. */
    @Nullable private Vec3 watching;

    public RecruitRouteGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Nullable
    private PatrolRoute route() {
        if (recruit.getMode() != MovementMode.ROUTE) return null;
        PatrolRoute route = recruit.getOrders().route();
        return route == null || route.isEmpty() || !route.isIn(recruit.level()) ? null : route;
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() == MovementMode.ROUTE && recruit.getTarget() != null) wasFighting = true;
        return route() != null && recruit.getTarget() == null && !recruit.isSleeping() && !recruit.isPassenger();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        PatrolRoute route = route();
        if (route == null) return;
        RecruitOrders orders = recruit.getOrders();
        if (orders.routeIndex() >= route.size()
                || route.get(orders.routeIndex()).position().distanceTo(recruit.position()) > REJOIN) {
            orders.setRouteIndex(route.nearestIndex(recruit.position()));
        }
        if (wasFighting) {
            wasFighting = false;
            recruit.getChatter().event(RecruitChatter.Topic.ROUTE_RESUME);
        }
        target = -1;
        waitLeft = 0;
        skippedInRow = 0;
        watching = null;
        onDuty = route.shift().onDuty(recruit.level());
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setCrouching(false);
        recruit.setRunning(false);
        target = -1;
        waitLeft = 0;
    }

    @Override
    public void tick() {
        PatrolRoute route = route();
        if (route == null) return;
        RecruitOrders orders = recruit.getOrders();
        if (orders.routeDelay() > 0) {
            orders.setRouteDelay(orders.routeDelay() - 1);
            return;
        }
        boolean duty = route.shift().onDuty(recruit.level());
        if (duty != onDuty) {
            onDuty = duty;
            recruit.getChatter().event(duty ? RecruitChatter.Topic.ROUTE_ON_DUTY : RecruitChatter.Topic.ROUTE_OFF_DUTY);
            target = -1;
            waitLeft = 0;
            if (duty) orders.setRouteIndex(route.nearestIndex(recruit.position()));
        }
        if (!duty) {
            standGuardAt(route.get(0));
            return;
        }
        if (waitLeft > 0) {
            keepWatch(route.get(orders.routeIndex()));
            if (--waitLeft == 0) advance(route);
            return;
        }
        if (target < 0) pickTarget(route);
        RoutePoint point = route.get(target);
        int gait = gaitTowards(route, target);
        boolean sneak = (gait & RoutePoint.SNEAK) != 0;
        boolean run = (gait & RoutePoint.RUN) != 0 && !sneak;
        recruit.setCrouching(sneak);
        recruit.setRunning(run);
        double speed = sneak ? SNEAK : run ? RUN : WALK;

        Vec3 at = point.position();
        double distance = horizontalDistance(at);
        if (distance < REACH && Math.abs(recruit.getY() - at.y) < 1.2D) {
            reached(route, point);
            return;
        }
        if (--repathTicks <= 0 || recruit.getNavigation().isDone()) {
            repathTicks = 10;
            if (!recruit.getNavigation().moveTo(at.x, at.y, at.z, speed) && distance < 2.0D) {
                // Too close for a path (or in the middle of a block): step straight to it.
                recruit.getMoveControl().setWantedPosition(at.x, at.y, at.z, speed);
            }
        }
        if (distance < bestDistance - 0.2D) {
            bestDistance = distance;
            stuckTicks = 0;
        } else if (++stuckTicks > GIVE_UP_TICKS) {
            giveUp(route);
        }
    }

    /** Heads for the next point, walking past plain points close ahead without stopping at each. */
    private void pickTarget(PatrolRoute route) {
        RecruitOrders orders = recruit.getOrders();
        int index = orders.routeIndex();
        int gait = gaitTowards(route, index);
        while (route.get(index).plain()) {
            int after = following(route, index, orders.routeDirection());
            if (after < 0 || gaitTowards(route, after) != gait) break;
            if (route.get(after).position().distanceTo(recruit.position()) > LOOKAHEAD) break;
            index = after;
        }
        target = index;
        repathTicks = 0;
        stuckTicks = 0;
        bestDistance = horizontalDistance(route.get(target).position());
    }

    private void reached(PatrolRoute route, RoutePoint point) {
        RecruitOrders orders = recruit.getOrders();
        orders.setRouteIndex(target);
        target = -1;
        skippedInRow = 0;
        // Jumps were recorded at the take-off spot, so they only make sense walking forwards.
        if (point.has(RoutePoint.JUMP) && orders.routeDirection() > 0) recruit.getJumpControl().jump();
        if (point.pause() > 0) {
            waitLeft = point.pause();
            watching = null;
            recruit.getNavigation().stop();
            recruit.setRunning(false);
        } else {
            advance(route);
        }
    }

    /** Moves on to the next point, minding what happens at the end of the route. */
    private void advance(PatrolRoute route) {
        RecruitOrders orders = recruit.getOrders();
        int index = orders.routeIndex();
        int next = following(route, index, orders.routeDirection());
        if (next >= 0) {
            orders.setRouteIndex(next);
            return;
        }
        switch (route.mode()) {
            case LOOP -> {
                orders.setRouteIndex(0);
                recruit.getChatter().event(RecruitChatter.Topic.ROUTE_ROUND);
            }
            case THERE_AND_BACK -> {
                orders.setRouteDirection(-orders.routeDirection());
                int back = following(route, index, orders.routeDirection());
                orders.setRouteIndex(back < 0 ? index : back);
                if (orders.routeDirection() > 0) recruit.getChatter().event(RecruitChatter.Topic.ROUTE_ROUND);
            }
            case ONCE -> {
                RoutePoint last = route.get(index);
                recruit.getChatter().event(RecruitChatter.Topic.ROUTE_DONE);
                recruit.holdAt(BlockPos.containing(last.position()), last.pause() > 0 ? last.yaw() : recruit.getYRot());
            }
        }
    }

    /** The point after {@code index} going {@code direction}, or -1 at the end (loops don't wrap here). */
    private static int following(PatrolRoute route, int index, int direction) {
        int next = index + direction;
        return next < 0 || next >= route.size() ? -1 : next;
    }

    /** How to move towards point {@code index}: as the commander did on that stretch. */
    private int gaitTowards(PatrolRoute route, int index) {
        if (recruit.getOrders().routeDirection() > 0) return route.get(index).gait();
        // Walking back, the stretch to this point was recorded on the point after it.
        return route.get(Math.min(route.size() - 1, index + 1)).gait();
    }

    private void giveUp(PatrolRoute route) {
        RecruitOrders orders = recruit.getOrders();
        orders.setRouteIndex(target);
        target = -1;
        if (++skippedInRow == LOST_AFTER) recruit.getChatter().sayNow(RecruitChatter.Topic.ROUTE_LOST);
        advance(route);
    }

    /** Off shift: goes to the start of the route and stands guard there. */
    private void standGuardAt(RoutePoint post) {
        recruit.setCrouching(false);
        Vec3 at = post.position();
        if (horizontalDistance(at) > 1.5D) {
            recruit.setRunning(false);
            if (--repathTicks <= 0 || recruit.getNavigation().isDone()) {
                repathTicks = 20;
                recruit.getNavigation().moveTo(at.x, at.y, at.z, WALK);
            }
        } else {
            recruit.getNavigation().stop();
            keepWatch(post);
        }
    }

    /** Standing at a stop: looks the way the commander looked, sweeping a little either side. */
    private void keepWatch(RoutePoint point) {
        recruit.setCrouching(point.has(RoutePoint.SNEAK));
        if (watching == null || recruit.tickCount % 40 == 0) {
            float yaw = point.pause() > 0 ? point.yaw() : recruit.getYRot();
            float sweep = (recruit.getRandom().nextFloat() - 0.5F) * 70.0F;
            float radians = (float) Math.toRadians(yaw + sweep);
            watching = new Vec3(recruit.getX() - Mth.sin(radians) * 8.0D, recruit.getEyeY(), recruit.getZ() + Mth.cos(radians) * 8.0D);
        }
        recruit.getLookControl().setLookAt(watching.x, watching.y, watching.z);
    }

    private double horizontalDistance(Vec3 at) {
        double dx = recruit.getX() - at.x;
        double dz = recruit.getZ() - at.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
