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
     * Paces are given in blocks per second and turned into speed multipliers for the move control.
     * A mob's ground speed grows with the square of its speed value (the game applies it twice):
     * about 44 blocks per second times speed squared on normal ground. Sprinting is only for looks:
     * the move control takes its 30% back off, so a pace is the same running or not. Agility,
     * skills and potions still make a soldier faster or slower.
     */
    /** Blocks per second for a speed value of 1, on normal ground. */
    private static final double GROUND_FACTOR = 44.0D;
    /** The recruit's base movement speed attribute. */
    private static final double BASE_SPEED = 0.32D;

    /** Strolling around a village: 2.4 blocks per second. */
    public static final double STROLL = modifierFor(2.4D);
    /** Patrolling or roaming: an unhurried 3 blocks per second. */
    public static final double PATROL = modifierFor(3.0D);
    /** Carrying a load on supply duty: a steady 4 blocks per second. */
    public static final double CARRY = modifierFor(4.0D);
    /** Supply duty with empty hands: 4.6 blocks per second. */
    public static final double ERRAND = modifierFor(4.6D);
    /** A brisk walk, 4.9 blocks per second, a little quicker than a player's 4.3. */
    public static final double WALK = modifierFor(4.9D);
    /** A jog, 5.8 blocks per second, just over a sprinting player: a long march, or closing in. */
    public static final double JOG = modifierFor(5.8D);
    /** A run, 6.4 blocks per second: after an enemy some way off, or catching up. */
    public static final double RUN = modifierFor(6.4D);
    /** A sprint-jumping player's pace and a bit, 8.5 blocks per second, for catching up. */
    public static final double DASH = modifierFor(8.5D);
    /** All they have, 10.5 blocks per second, only when left far behind the commander. */
    public static final double CHARGE = modifierFor(10.5D);

    /** Beyond this distance a follower runs. */
    private static final double RUN_DISTANCE = 12.0D;
    /**
     * Speed keeps climbing until this distance, where it reaches {@link #CHARGE}. Against a player
     * sprint-jumping away followers level off about 15 blocks behind, and never fall further back.
     */
    private static final double CHARGE_DISTANCE = 40.0D;
    /** A post further than this is marched to at a jog rather than walked. */
    private static final double MARCH_DISTANCE = 16.0D;

    private MovementHelper() {}

    /** The speed multiplier that gives a pace of {@code blocksPerSecond} on normal ground. */
    public static double modifierFor(double blocksPerSecond) {
        return Math.sqrt(blocksPerSecond / GROUND_FACTOR) / BASE_SPEED;
    }

    /** The pace, in blocks per second, a speed multiplier gives on normal ground. */
    public static double blocksPerSecond(double modifier) {
        double speed = modifier * BASE_SPEED;
        return GROUND_FACTOR * speed * speed;
    }

    /**
     * Speed for keeping up with someone: walk when near, jog, then run, and keep speeding up the
     * further behind they are, so followers always catch up, even with a player sprint-jumping away.
     * Also toggles sprinting to match.
     */
    public static double paceFor(RecruitEntity recruit, double distance) {
        double speed;
        if (distance <= 4.0D) {
            speed = WALK;
        } else if (distance <= 8.0D) {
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

    /**
     * Speed for an order to go somewhere: walk there, or jog to somewhere far off. Never a sprint, so
     * a formation arrives together and in order. Also toggles sprinting to match.
     */
    public static double marchPace(RecruitEntity recruit, double distance) {
        boolean far = distance > MARCH_DISTANCE;
        recruit.setRunning(far);
        return far ? JOG : WALK;
    }

    /**
     * Speed for going after an enemy: a run while it's well off, a jog as it gets close, and a walk
     * for the last few blocks so the soldier arrives under control and ready to swing. Also toggles
     * sprinting to match.
     */
    public static double chasePace(RecruitEntity recruit, double distance) {
        recruit.setRunning(distance > 4.0D);
        return distance > 8.0D ? RUN : distance > 4.0D ? JOG : WALK;
    }

    /** Speed for an errand (an upkeep chest or armory): walk, or jog when it can't wait. */
    public static double errandPace(RecruitEntity recruit, boolean urgent) {
        recruit.setRunning(urgent);
        return urgent ? JOG : WALK;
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
