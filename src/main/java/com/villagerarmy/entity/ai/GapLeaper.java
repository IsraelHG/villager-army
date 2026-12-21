package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Jumps across gaps: a hole in the way, or the space between two platforms. Minecraft's pathfinding
 * never plans a jump, so on its own a recruit walks the long way round a hole (or drops into it).
 *
 * <p>Whenever a recruit is heading somewhere (its "travel goal") and the route there is missing or
 * much longer than the straight line, this looks along the straight line for a gap followed by
 * somewhere safe to land, and if there is one, walks up to the edge and jumps it. It clears up to
 * four blocks on the level, three onto a block one higher, and five onto one lower.
 */
public final class GapLeaper {
    private static final double SAMPLE_STEP = 0.5D;
    private static final double MAX_REACH = 5.0D;
    /** The edge has to be this close to jump from; further, and the recruit walks up to it first. */
    private static final double TAKE_OFF_RANGE = 1.6D;

    private final RecruitEntity recruit;
    /** Ticks in the air on the current leap, or -1 when not leaping. */
    private int airTicks = -1;
    /** Ticks left walking up to the edge of a gap, when other goals should leave the route alone. */
    private int approachTicks;
    private int cooldown;
    private int checkTimer;

    /** Creates the gap-jumping helper for one recruit. */
    public GapLeaper(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Whether the recruit is in the middle of a jump. */
    public boolean isLeaping() {
        return airTicks >= 0;
    }

    /** In the air, or on the way to the edge to jump: other goals should leave the navigation alone. */
    public boolean isBusy() {
        return airTicks >= 0 || approachTicks > 0;
    }

    /** A planned jump: where to land and how high that is compared with take-off. */
    private record Leap(Vec3 landing, int rise, double distance) {}

    /** Checks the path ahead for a gap and jumps it when there is one. */
    public void tick() {
        if (airTicks >= 0) {
            airTicks++;
            if (recruit.onGround() && airTicks > 3 || recruit.isInWater() || airTicks > 40) {
                airTicks = -1;
                cooldown = 10;
            }
            return;
        }
        if (approachTicks > 0) approachTicks--;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (--checkTimer > 0) return;
        checkTimer = 4;
        if (recruit.getLadder().isBusy()) return;

        Vec3 goal = recruit.getTravelGoal();
        if (goal == null || !recruit.onGround() || recruit.isPassenger() || recruit.isInWater() || recruit.isInLava()) return;
        Vec3 pos = recruit.position();
        Vec3 flat = new Vec3(goal.x - pos.x, 0.0D, goal.z - pos.z);
        double distance = flat.length();
        if (distance < 2.0D || !worthJumping(distance)) return;
        Vec3 dir = flat.scale(1.0D / distance);

        Vec3 edge = findEdge(dir);
        Leap leap = findLeap(dir);
        if (leap == null) return;
        if (edge != null && edge.distanceTo(pos) > 0.3D) {
            // Walk up to the edge first; the next check jumps.
            recruit.getNavigation().moveTo(edge.x, edge.y, edge.z, MovementHelper.WALK);
            approachTicks = 30;
            return;
        }
        approachTicks = 0;
        launch(leap, dir);
    }

    /** Only when there's no route, or the route is much longer than going straight. */
    private boolean worthJumping(double straight) {
        Path path = recruit.getNavigation().getPath();
        if (path == null || path.isDone()) return true;
        if (!path.canReach()) return true;
        double length = 0.0D;
        Vec3 last = recruit.position();
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Node node = path.getNode(i);
            Vec3 here = new Vec3(node.x + 0.5D, node.y, node.z + 0.5D);
            length += here.distanceTo(last);
            last = here;
        }
        return length > straight * 1.5D + 3.0D;
    }

    /**
     * Looks along the straight line for: the ground the recruit is on, then a gap, then a landing.
     * Returns null if the line hits a wall, there's no gap, or nowhere safe to land in reach.
     */
    @Nullable
    private Leap findLeap(Vec3 dir) {
        Level level = recruit.level();
        Vec3 pos = recruit.position();
        int feetY = Mth.floor(pos.y + 0.01D);
        boolean sawGap = false;
        BlockPos previous = null;
        for (double s = 0.75D; s <= MAX_REACH; s += SAMPLE_STEP) {
            BlockPos column = BlockPos.containing(pos.x + dir.x * s, feetY, pos.z + dir.z * s);
            if (column.equals(previous)) continue;
            previous = column;
            if (!sawGap) {
                if (standable(level, column, 0)) {
                    if (s > TAKE_OFF_RANGE + 2.0D) return null; // the gap is too far off to bother yet
                    continue;
                }
                if (isGap(level, column) && clear(level, column, 0, 3)) {
                    sawGap = true;
                    continue;
                }
                return null; // a wall or a step: ordinary walking deals with those
            }
            for (int rise = 1; rise >= -1; rise--) {
                if (standable(level, column, rise) && s <= maxReach(rise) && clear(level, column, rise, rise == 1 ? 3 : 2)) {
                    Vec3 landing = Vec3.atBottomCenterOf(column.above(rise));
                    return new Leap(landing, rise, s);
                }
            }
            if (isGap(level, column) && clear(level, column, 0, 3)) continue;
            return null;
        }
        return null;
    }

    /** The last spot of solid ground before the gap, to take off from. */
    @Nullable
    private Vec3 findEdge(Vec3 dir) {
        Level level = recruit.level();
        Vec3 pos = recruit.position();
        int feetY = Mth.floor(pos.y + 0.01D);
        Vec3 lastGround = null;
        for (double s = 0.0D; s <= TAKE_OFF_RANGE + 2.0D; s += 0.25D) {
            Vec3 point = new Vec3(pos.x + dir.x * s, feetY, pos.z + dir.z * s);
            BlockPos column = BlockPos.containing(point);
            if (!standable(level, column, 0)) break;
            lastGround = point;
        }
        if (lastGround == null) return null;
        // Stop a little short of the very edge.
        return lastGround.subtract(dir.scale(0.2D));
    }

    private static double maxReach(int rise) {
        return switch (rise) {
            case 1 -> 3.0D;
            case 0 -> 4.5D;
            default -> 5.0D;
        };
    }

    /** Somewhere safe to stand, {@code rise} blocks above take-off height. */
    private static boolean standable(Level level, BlockPos column, int rise) {
        BlockPos feet = column.above(rise);
        return WalkNodeEvaluator.getBlockPathTypeStatic(level, feet.mutable()) == BlockPathTypes.WALKABLE
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    /** Open space with no floor for at least two blocks down (or lava, or fire). */
    private static boolean isGap(Level level, BlockPos column) {
        BlockPathTypes here = WalkNodeEvaluator.getBlockPathTypeStatic(level, column.mutable());
        if (here == BlockPathTypes.LAVA || here == BlockPathTypes.DAMAGE_FIRE) return true;
        if (here != BlockPathTypes.OPEN) return false;
        BlockPathTypes below = WalkNodeEvaluator.getBlockPathTypeStatic(level, column.below().mutable());
        return below == BlockPathTypes.OPEN || below == BlockPathTypes.LAVA || below == BlockPathTypes.DAMAGE_FIRE
                || below == BlockPathTypes.WATER;
    }

    /** Room for the recruit's body (and the arc of the jump) above a column. */
    private static boolean clear(Level level, BlockPos column, int from, int height) {
        for (int dy = from; dy < from + height; dy++) {
            BlockPos p = column.above(dy);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
        }
        return true;
    }

    private void launch(Leap leap, Vec3 dir) {
        Vec3 pos = recruit.position();
        double distance = new Vec3(leap.landing.x - pos.x, 0.0D, leap.landing.z - pos.z).length();
        // Horizontal speed for the distance: air drag means the recruit covers about 6 to 8.5 times
        // its starting speed before landing, depending on how far it falls.
        double carry = switch (leap.rise) {
            case 1 -> 5.8D;
            case 0 -> 7.3D;
            default -> 8.5D;
        };
        double speed = Mth.clamp(distance / carry, 0.2D, 0.62D);
        recruit.getNavigation().stop();
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * (180.0D / Math.PI)) - 90.0F;
        recruit.setYRot(yaw);
        recruit.setYBodyRot(yaw);
        recruit.setYHeadRot(yaw);
        recruit.setDeltaMovement(dir.x * speed, 0.42D + (leap.rise > 0 ? 0.06D : 0.0D), dir.z * speed);
        recruit.hasImpulse = true;
        recruit.getMoveControl().setWantedPosition(leap.landing.x, leap.landing.y, leap.landing.z, 1.0D);
        recruit.setRunning(true);
        airTicks = 0;
        if (recruit.getRandom().nextInt(4) == 0) recruit.getChatter().event(RecruitChatter.Topic.LEAP);
    }
}
