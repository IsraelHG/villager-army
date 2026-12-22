package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * How soldiers find their way and follow it. It builds on the game's own route finding:
 * <ul>
 *   <li>Fence gates are opened like doors (see {@link RecruitNodeEvaluator} and {@link RecruitDoorGoal}).</li>
 *   <li>A waypoint counts as reached the same distance from either side. Forge measures it off-centre for
 *       narrow mobs, which makes them weave, overshoot and catch on corners.</li>
 *   <li>Straight, level stretches are walked in a straight line instead of block by block.</li>
 *   <li>The pace is held down for what's just ahead: doorways, steps and stairs, sharp turns, and the
 *       last few blocks, so a soldier never comes in too fast to make a turn or stop on its mark.</li>
 *   <li>Getting unstuck: a jump if it's walking into a block, then a fresh route, and if that doesn't help
 *       it gives the route up so its orders can plan another.</li>
 *   <li>More of the area is searched for a route, so the way round a big building or through a maze of
 *       rooms is found.</li>
 * </ul>
 */
public class RecruitNavigation extends GroundPathNavigation {
    /** Nodes searched for a route at most. The game's default for a 64-block range is 1024. */
    private static final int VISITED_NODES = 2048;

    /** Paces, in blocks per second, for what's just ahead. */
    private static final double DOORWAY_PACE = 2.8D;
    private static final double STEP_PACE = 4.6D;
    private static final double TURN_PACE = 4.4D;
    private static final double SHARP_TURN_PACE = 3.0D;
    private static final double ARRIVAL_PACE = 1.8D;
    /** How far along the route it looks for any of those. */
    private static final double LOOK_AHEAD = 3.5D;

    /** Ticks without getting closer to the next waypoint before it jumps, re-plans and gives up. */
    private static final int JUMP_AFTER = 12;
    private static final int REPLAN_AFTER = 30;
    private static final int GIVE_UP_AFTER = 70;
    /** Fresh routes tried before giving up on reaching a waypoint. */
    private static final int REPLANS = 3;

    private double paceCap = Double.MAX_VALUE;
    private int watchedIndex = -1;
    private double bestDistance;
    private int noProgress;
    private int replans;
    private int skipCheck;

    /** Creates the navigation for a soldier. */
    public RecruitNavigation(Mob mob, Level level) {
        super(mob, level);
        setCanOpenDoors(true);
        setCanPassDoors(true);
        setCanFloat(true);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        // Runs inside the parent constructor: no fields of this class are set up yet.
        this.nodeEvaluator = new RecruitNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, Math.max(maxVisitedNodes, VISITED_NODES));
    }

    /**
     * The fastest the soldier should go right now, as a speed multiplier, given the route just ahead.
     * Unlimited while it has no route.
     */
    public double paceCap() {
        return isDone() ? Double.MAX_VALUE : paceCap;
    }

    @Override
    public void tick() {
        super.tick();
        paceCap = isDone() ? Double.MAX_VALUE : capFor(path);
    }

    @Override
    public void stop() {
        super.stop();
        watchedIndex = -1;
        noProgress = 0;
    }

    /**
     * Heads for a spot. The game's own version stops a block short of it, which leaves soldiers a block
     * off their place in a formation or on a route; this one goes to the spot itself when it can be
     * reached, and as close as it can when it can't.
     */
    @Override
    public boolean moveTo(double x, double y, double z, double speed) {
        return moveTo(createPath(BlockPos.containing(x, y, z), 0), speed);
    }

    // ---------------------------------------------------------------- following the route

    @Override
    protected void followThePath() {
        Vec3 here = getTempMobPos();
        maxDistanceToWaypoint = mob.getBbWidth() > 0.75F ? mob.getBbWidth() / 2.0F : 0.75F - mob.getBbWidth() / 2.0F;
        Node next = path.getNextNode();
        double dx = Math.abs(mob.getX() - (next.x + 0.5D));
        double dz = Math.abs(mob.getZ() - (next.z + 0.5D));
        double dy = Math.abs(mob.getY() - next.y);
        if (dx <= maxDistanceToWaypoint && dz <= maxDistanceToWaypoint && dy < 1.0D) {
            path.advance();
        } else if (--skipCheck <= 0) {
            skipCheck = 4;
            skipAhead();
        }
        if (!path.isDone()) doStuckDetection(here);
    }

    /** On level, open ground, heads straight for a waypoint further on when nothing is in the way. */
    private void skipAhead() {
        if (!mob.onGround()) return;
        int next = path.getNextNodeIndex();
        Node first = path.getNextNode();
        if (Math.abs(mob.getY() - first.y) > 0.6D || !isPlain(first)) return;
        int furthest = -1;
        for (int i = next + 1; i < path.getNodeCount() && i <= next + 5; i++) {
            Node node = path.getNode(i);
            if (node.y != first.y || !isPlain(node)) break;
            if (!canWalkStraight(mob.position(), new Vec3(node.x + 0.5D, node.y, node.z + 0.5D))) break;
            furthest = i;
        }
        if (furthest > 0) path.setNextNodeIndex(furthest);
    }

    private static boolean isPlain(Node node) {
        return node.type == BlockPathTypes.WALKABLE && node.costMalus == 0.0F;
    }

    /**
     * Whether the soldier can walk in a straight line from one point to another at the same height:
     * its whole body fits all the way, and there's firm, safe ground under every part of it.
     */
    public boolean canWalkStraight(Vec3 from, Vec3 to) {
        Vec3 step = to.subtract(from);
        double length = Math.sqrt(step.horizontalDistanceSqr());
        if (length < 0.01D || length > 6.0D) return length < 0.01D;
        int samples = Mth.ceil(length / 0.3D);
        double half = mob.getBbWidth() / 2.0D + 0.05D;
        BlockPos.MutableBlockPos column = new BlockPos.MutableBlockPos();
        int y = Mth.floor(to.y + 0.01D);
        for (int s = 1; s <= samples; s++) {
            double t = (double) s / samples;
            double x = from.x + step.x * t;
            double z = from.z + step.z * t;
            AABB body = new AABB(x - half, to.y + 0.01D, z - half, x + half, to.y + mob.getBbHeight(), z + half);
            if (!level.noCollision(mob, body)) return false;
            for (int bx = Mth.floor(body.minX); bx <= Mth.floor(body.maxX); bx++) {
                for (int bz = Mth.floor(body.minZ); bz <= Mth.floor(body.maxZ); bz++) {
                    if (WalkNodeEvaluator.getBlockPathTypeStatic(level, column.set(bx, y, bz)) != BlockPathTypes.WALKABLE) return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- pace

    /** The pace cap, as a speed multiplier, for the route ahead. */
    private double capFor(Path path) {
        double cap = Double.MAX_VALUE;
        Vec3 here = mob.position();
        Vec3 last = new Vec3(here.x, 0.0D, here.z);
        int lastY = Mth.floor(here.y + 0.5D);
        double along = 0.0D;
        int next = path.getNextNodeIndex();
        for (int i = next; i < path.getNodeCount(); i++) {
            Node node = path.getNode(i);
            Vec3 at = new Vec3(node.x + 0.5D, 0.0D, node.z + 0.5D);
            along += at.distanceTo(last);
            if (along > LOOK_AHEAD) break;
            if (RecruitNodeEvaluator.isDoorway(level.getBlockState(node.asBlockPos()))) cap = Math.min(cap, DOORWAY_PACE);
            if (node.y != lastY) cap = Math.min(cap, STEP_PACE);
            if (i + 1 < path.getNodeCount()) {
                Node after = path.getNode(i + 1);
                Vec3 in = at.subtract(last);
                Vec3 out = new Vec3(after.x + 0.5D, 0.0D, after.z + 0.5D).subtract(at);
                if (in.lengthSqr() > 0.01D && out.lengthSqr() > 0.01D) {
                    double cos = in.normalize().dot(out.normalize());
                    if (cos < -0.17D) {
                        cap = Math.min(cap, SHARP_TURN_PACE); // over 100 degrees
                    } else if (cos < 0.64D) {
                        cap = Math.min(cap, TURN_PACE); // over 50 degrees
                    }
                }
            }
            last = at;
            lastY = node.y;
        }
        if (path.canReach()) {
            double left = remaining(path, here);
            if (left < 3.0D) cap = Math.min(cap, Math.max(ARRIVAL_PACE, 1.2D + 1.4D * left));
        }
        return cap == Double.MAX_VALUE ? cap : MovementHelper.modifierFor(cap);
    }

    /** How far the soldier still has to go along the route, up to a few blocks. */
    private static double remaining(Path path, Vec3 here) {
        double left = 0.0D;
        Vec3 last = here;
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount() && left < 4.0D; i++) {
            Node node = path.getNode(i);
            Vec3 at = new Vec3(node.x + 0.5D, node.y, node.z + 0.5D);
            left += Math.sqrt(at.subtract(last).horizontalDistanceSqr());
            last = at;
        }
        return left;
    }

    // ---------------------------------------------------------------- getting unstuck

    @Override
    protected void doStuckDetection(Vec3 here) {
        if (mob instanceof RecruitEntity recruit && (recruit.isMovementBusy() || recruit.getFileDiscipline().isYielding())) {
            watchedIndex = -1;
            return;
        }
        int index = path.getNextNodeIndex();
        Node next = path.getNextNode();
        double distance = here.distanceTo(new Vec3(next.x + 0.5D, next.y, next.z + 0.5D));
        if (index != watchedIndex) {
            if (index > watchedIndex && watchedIndex >= 0) replans = 0;
            watchedIndex = index;
            bestDistance = distance;
            noProgress = 0;
            return;
        }
        if (distance < bestDistance - 0.15D) {
            bestDistance = distance;
            noProgress = 0;
            return;
        }
        noProgress++;
        boolean blockAhead = mob.horizontalCollision
                || next.y > Mth.floor(mob.getY() + 0.5D) && Math.sqrt(here.subtract(next.x + 0.5D, here.y, next.z + 0.5D).horizontalDistanceSqr()) < 1.3D;
        if (noProgress == JUMP_AFTER && mob.onGround() && blockAhead) {
            mob.getJumpControl().jump();
        } else if (noProgress == REPLAN_AFTER) {
            if (++replans > REPLANS) {
                giveUp();
            } else {
                recomputePath();
                watchedIndex = -1;
            }
        } else if (noProgress >= GIVE_UP_AFTER) {
            giveUp();
        }
    }

    private void giveUp() {
        replans = 0;
        stop();
    }
}
