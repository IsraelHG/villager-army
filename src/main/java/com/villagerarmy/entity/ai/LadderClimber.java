package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Climbs ladders (and vines, and anything else climbable), up and down. Minecraft's pathfinding
 * never plans a route up a ladder, so on their own recruits can't follow you up one.
 *
 * <p>When a recruit is heading somewhere at least two blocks higher or lower (its "travel goal") and
 * there's no walking route there, this looks for a ladder nearby that goes the right way, walks to
 * it, climbs it, and steps off at the other end.
 */
public final class LadderClimber {
    private static final int SEARCH_RADIUS = 8;
    private static final int CHECK_INTERVAL = 20;
    private static final int MAX_LADDER = 48;

    private enum State { IDLE, APPROACH, UP, EXIT, DOWN }

    /** A climbable column, and where to step off at the top when going up. */
    private record Column(BlockPos bottom, BlockPos top, Direction wall, BlockPos exit) {
        Vec3 center(double y) {
            return new Vec3(bottom.getX() + 0.5D, y, bottom.getZ() + 0.5D);
        }
    }

    private final RecruitEntity recruit;
    private State state = State.IDLE;
    private Column column;
    private boolean goingUp;
    private int ticks;
    private int limit;
    private int cooldown;
    private int checkTimer;
    private double lastY;
    private int stillTicks;

    /** Creates the climbing helper for one recruit. */
    public LadderClimber(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Walking to a ladder or on one: other goals should leave the navigation alone. */
    public boolean isBusy() {
        return state != State.IDLE;
    }

    /** Whether the recruit is on a ladder or vine and climbing. */
    public boolean isClimbing() {
        return state == State.UP || state == State.DOWN || state == State.EXIT;
    }

    /** Climbs up or down when the path leads over a climbable block. */
    public void tick() {
        if (cooldown > 0) cooldown--;
        switch (state) {
            case IDLE -> {
                if (cooldown > 0 || --checkTimer > 0) return;
                checkTimer = CHECK_INTERVAL;
                lookForLadder();
            }
            case APPROACH -> tickApproach();
            case UP -> tickUp();
            case EXIT -> tickExit();
            case DOWN -> tickDown();
        }
    }

    // ---------------------------------------------------------------- finding a ladder

    private void lookForLadder() {
        Vec3 goal = recruit.getTravelGoal();
        if (goal == null || !recruit.onGround() || recruit.isPassenger() || recruit.isInWater()
                || recruit.isMovementBusy()) return;
        double rise = goal.y - recruit.getY();
        if (Math.abs(rise) < 2.0D) return;
        Path path = recruit.getNavigation().createPath(BlockPos.containing(goal), 1);
        if (path != null && path.canReach()) return;

        Column found = findColumn(goal, rise > 0.0D);
        if (found == null) return;
        column = found;
        goingUp = rise > 0.0D;
        begin(State.APPROACH, 160);
    }

    private Column findColumn(Vec3 goal, boolean up) {
        Level level = recruit.level();
        BlockPos feet = recruit.blockPosition();
        Set<Long> seen = new HashSet<>();
        Column best = null;
        double bestScore = Double.MAX_VALUE;
        int fromY = up ? -1 : -2;
        int toY = up ? 1 : -1;
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-SEARCH_RADIUS, fromY, -SEARCH_RADIUS),
                feet.offset(SEARCH_RADIUS, toY, SEARCH_RADIUS))) {
            if (!isClimbable(level, pos) || !seen.add(BlockPos.asLong(pos.getX(), 0, pos.getZ()))) continue;
            BlockPos bottom = pos.immutable();
            while (isClimbable(level, bottom.below()) && feet.getY() - bottom.getY() < MAX_LADDER) bottom = bottom.below();
            BlockPos top = pos.immutable();
            while (isClimbable(level, top.above()) && top.getY() - feet.getY() < MAX_LADDER) top = top.above();

            Column candidate;
            double endY;
            if (up) {
                // The foot of it has to be about where the recruit stands, and the top well above.
                if (Math.abs(bottom.getY() - feet.getY()) > 1 || top.getY() < feet.getY() + 1) continue;
                BlockPos exit = findExit(level, top);
                if (exit == null) continue;
                candidate = new Column(bottom, top, wallOf(level, top), exit);
                endY = exit.getY();
            } else {
                // A ladder down through the floor: its top is just under the recruit's level.
                if (top.getY() < feet.getY() - 2 || top.getY() > feet.getY() - 1 || bottom.getY() > feet.getY() - 3) continue;
                if (!level.getBlockState(top.above()).getCollisionShape(level, top.above()).isEmpty()) continue;
                candidate = new Column(bottom, top, wallOf(level, top), bottom);
                endY = bottom.getY();
            }
            double score = Math.sqrt(bottom.distToCenterSqr(recruit.getX(), bottom.getY() + 0.5D, recruit.getZ()))
                    + Math.abs(endY - goal.y) * 2.0D;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isClimbable(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(BlockTags.CLIMBABLE);
    }

    /** The side the ladder hangs on, if it's a ladder; vines and the like have none. */
    private static Direction wallOf(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(LadderBlock.FACING) ? state.getValue(LadderBlock.FACING).getOpposite() : null;
    }

    /** Somewhere to stand at the top of the ladder: over the wall it hangs on first, then the other sides. */
    private BlockPos findExit(Level level, BlockPos top) {
        Direction wall = wallOf(level, top);
        for (int up = 1; up >= 0; up--) {
            BlockPos level0 = top.above(up);
            if (wall != null && canStand(level, level0.relative(wall))) return level0.relative(wall);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (side != wall && canStand(level, level0.relative(side))) return level0.relative(side);
            }
        }
        return null;
    }

    private static boolean canStand(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    // ---------------------------------------------------------------- climbing

    private void begin(State next, int maxTicks) {
        state = next;
        ticks = 0;
        limit = maxTicks;
        lastY = recruit.getY();
        stillTicks = 0;
    }

    private void finish(boolean success) {
        state = State.IDLE;
        column = null;
        cooldown = success ? 20 : 200;
        recruit.getNavigation().stop();
    }

    private boolean inColumn() {
        BlockPos at = recruit.blockPosition();
        return at.getX() == column.bottom().getX() && at.getZ() == column.bottom().getZ();
    }

    private void tickApproach() {
        if (++ticks > limit || !isClimbable(recruit.level(), column.top())) {
            finish(false);
            return;
        }
        BlockPos entry = goingUp ? column.bottom() : column.top().above();
        Vec3 center = column.center(entry.getY());
        double flat = Math.hypot(center.x - recruit.getX(), center.z - recruit.getZ());
        if (goingUp && recruit.onClimbable() && inColumn()) {
            begin(State.UP, (column.top().getY() - column.bottom().getY() + 3) * 10 + 40);
            return;
        }
        if (!goingUp && inColumn() && (recruit.onClimbable() || recruit.getY() < entry.getY() - 0.2D)) {
            begin(State.DOWN, (column.top().getY() - column.bottom().getY() + 3) * 12 + 40);
            return;
        }
        if (flat < 1.5D) {
            // Close: step straight in.
            recruit.getNavigation().stop();
            recruit.getMoveControl().setWantedPosition(center.x, recruit.getY(), center.z, MovementHelper.WALK * 0.7D);
            if (goingUp && recruit.horizontalCollision && recruit.onGround()) recruit.getJumpControl().jump();
        } else if (ticks % 10 == 1) {
            recruit.getNavigation().moveTo(center.x, entry.getY(), center.z, MovementHelper.WALK);
        }
    }

    private void tickUp() {
        if (++ticks > limit || stalled()) {
            finish(false);
            return;
        }
        recruit.getNavigation().stop();
        if (recruit.getY() >= column.exit().getY() - 0.05D) {
            begin(State.EXIT, 40);
            return;
        }
        // Hold jump and lean into the wall: that's what climbs.
        recruit.getJumpControl().jump();
        Vec3 lean = column.center(recruit.getY() + 1.0D);
        if (column.wall() != null) lean = lean.add(column.wall().getStepX() * 0.4D, 0.0D, column.wall().getStepZ() * 0.4D);
        recruit.getMoveControl().setWantedPosition(lean.x, lean.y, lean.z, 0.4D);
    }

    private void tickExit() {
        if (++ticks > limit) {
            finish(recruit.getY() >= column.exit().getY() - 0.5D);
            return;
        }
        Vec3 exit = Vec3.atBottomCenterOf(column.exit());
        if (recruit.onGround() && !recruit.onClimbable()
                && Math.hypot(exit.x - recruit.getX(), exit.z - recruit.getZ()) < 0.6D) {
            finish(true);
            return;
        }
        if (recruit.onClimbable() && recruit.getY() < exit.y + 0.3D) recruit.getJumpControl().jump();
        recruit.getMoveControl().setWantedPosition(exit.x, exit.y, exit.z, MovementHelper.WALK * 0.8D);
    }

    private void tickDown() {
        if (++ticks > limit) {
            finish(false);
            return;
        }
        recruit.getNavigation().stop();
        if (recruit.onGround() && ticks > 5) {
            finish(true);
            return;
        }
        // Let go and slide, staying in the shaft.
        Vec3 center = column.center(recruit.getY());
        recruit.getMoveControl().setWantedPosition(center.x, center.y, center.z, 0.3D);
    }

    /** True if the climb hasn't gained any height for a second. */
    private boolean stalled() {
        if (recruit.getY() > lastY + 0.05D) {
            lastY = recruit.getY();
            stillTicks = 0;
            return false;
        }
        return ++stillTicks > 20;
    }
}
