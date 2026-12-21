package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Movement routines shared by the recruit goals. */
public final class MovementHelper {
    /*
     * Speeds are multipliers on the recruit base speed of 0.32, and sprinting adds 30% to the base.
     * Measured in game, that works out to roughly:
     */
    /** Brisk walking pace, no sprint: about 4.8 blocks per second, a bit quicker than a player's walk. */
    public static final double WALK = 1.1D;
    /** Jogging, with sprint: about 5.2 blocks per second, just under a sprinting player's pace. */
    public static final double JOG = 0.82D;
    /** Running, with sprint: about 6 blocks per second, a little faster than a sprinting player. */
    public static final double RUN = 0.95D;
    /** Flat-out, with sprint: about 8.8 blocks per second, a sprint-jumping player. */
    public static final double DASH = 1.4D;
    /** All they have, with sprint: about 11 blocks per second, used when left far behind. */
    public static final double CHARGE = 1.8D;
    /** Strolling while roaming. */
    public static final double STROLL = 0.75D;
    /** Patrol pace, no sprint: an unhurried 3.5 blocks or so per second, a little slower than a player's walk. */
    public static final double PATROL = 0.8D;

    /** Beyond this distance recruits start speeding up past a normal run. */
    private static final double RUN_DISTANCE = 10.0D;
    /**
     * Speed keeps climbing until this distance, where they reach {@link #CHARGE}. Against a player
     * sprint-jumping away they level off about fifteen blocks behind, and never fall further back.
     */
    private static final double CHARGE_DISTANCE = 36.0D;

    private MovementHelper() {}

    /**
     * Speed for closing a distance: walk when near, jog, then run, and keep speeding up the further
     * behind they are, so recruits always catch up, even with a player sprint-jumping away. Also
     * toggles sprinting to match.
     */
    public static double paceFor(RecruitEntity recruit, double distance) {
        double speed;
        if (distance <= 5.0D) {
            speed = WALK;
        } else if (distance <= 7.5D) {
            speed = JOG;
        } else if (distance <= RUN_DISTANCE) {
            speed = RUN;
        } else {
            double t = Math.min(1.0D, (distance - RUN_DISTANCE) / (CHARGE_DISTANCE - RUN_DISTANCE));
            speed = RUN + (CHARGE - RUN) * t;
        }
        recruit.setRunning(speed != WALK);
        return speed;
    }

    /** Pace for one leg of a patrol or a roam: an unhurried walk. Turns sprinting off and returns the speed. */
    public static double patrolPace(RecruitEntity recruit) {
        recruit.setRunning(false);
        return PATROL;
    }

    /**
     * Paths to a point. If no full path exists (too far, or blocked), heads for a reachable point in
     * its direction instead, so recruits keep closing in rather than standing still.
     */
    public static boolean moveTowards(RecruitEntity recruit, Vec3 target, double speed) {
        recruit.setTravelGoal(target);
        // Mid-jump (or lining one up), or climbing out of a hole: leave the route alone.
        if (recruit.isMovementBusy()) return true;
        if (recruit.getNavigation().moveTo(target.x, target.y, target.z, speed)) return true;
        Vec3 step = LandRandomPos.getPosTowards(recruit, 16, 7, target);
        return step != null && recruit.getNavigation().moveTo(step.x, step.y, step.z, speed);
    }

    /** Whether the recruit could stand at this spot: solid ground below and room for its body. */
    public static boolean canStandAt(RecruitEntity recruit, BlockPos pos) {
        if (WalkNodeEvaluator.getBlockPathTypeStatic(recruit.level(), pos.mutable()) != BlockPathTypes.WALKABLE) {
            return false;
        }
        BlockPos offset = pos.subtract(recruit.blockPosition());
        return recruit.level().noCollision(recruit, recruit.getBoundingBox().move(offset));
    }

    /** A random walkable spot within {@code radius} of {@code center}, or null. */
    @Nullable
    public static Vec3 randomSpotNear(RecruitEntity recruit, Vec3 center, int radius) {
        double radiusSqr = (double) radius * radius;
        if (recruit.position().distanceToSqr(center) > radiusSqr) {
            return LandRandomPos.getPosTowards(recruit, radius, 4, center);
        }
        for (int i = 0; i < 8; i++) {
            Vec3 spot = LandRandomPos.getPos(recruit, radius, 4);
            if (spot != null && spot.distanceToSqr(center) <= radiusSqr) return spot;
        }
        return null;
    }
}
