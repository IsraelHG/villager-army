package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Footwork for bowmen and crossbowmen.
 * <ul>
 *   <li>Out of range: close in.</li>
 *   <li>In range but no clear shot (a wall, a tree, a friend in the way): move off to one side to
 *       find an angle, or close in if no side works.</li>
 *   <li>In range with a clear shot: keep moving while shooting, drifting from side to side instead of
 *       standing still.</li>
 *   <li>Target getting close: walk backwards while still facing it and shooting, until there is room again.</li>
 * </ul>
 * Recruits ordered to hold position stand fast, and nobody moves out of their leash.
 */
final class RangedMovement {
    /** Back off when the target is nearer than this share of the weapon's range... */
    private static final double TOO_CLOSE = 0.45D;
    /** ...and keep backing off until it is this far away. */
    private static final double FAR_ENOUGH = 0.65D;
    /** About 3 blocks a second backwards: faster than a zombie closes in. */
    private static final double BACKPEDAL_SPEED = 0.75D;
    /** A steady sideways walk while shooting. */
    private static final double DRIFT_SPEED = 0.5D;
    private static final int REPATH_TICKS = 10;
    /** How often the line of fire is checked, in ticks. */
    private static final int SHOT_CHECK_TICKS = 4;
    private static final int[] FLANK_STEPS = {3, 5, 7};

    private final RecruitEntity recruit;
    private boolean backingOff;
    private boolean driftRight;
    private int driftTimer;
    private int repathTimer;
    private int shotCheckTimer;
    private boolean clearShot;
    @Nullable private Vec3 flankSpot;
    private int flankTimer;

    RangedMovement(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    void reset() {
        backingOff = false;
        repathTimer = 0;
        shotCheckTimer = 0;
        clearShot = false;
        flankSpot = null;
    }

    /** Whether the last check found a clear line of fire to the target. */
    boolean hasClearShot() {
        return clearShot;
    }

    /**
     * Moves for this tick. Returns true when the recruit can shoot: target in range with a clear line
     * of fire. Without ammo it can't shoot, so it just keeps its distance.
     */
    boolean tick(LivingEntity target, double range, double chaseSpeed, boolean hasAmmo) {
        double distance = recruit.distanceTo(target);
        recruit.getLookControl().setLookAt(target, 30.0F, 30.0F);

        if (--shotCheckTimer <= 0) {
            shotCheckTimer = SHOT_CHECK_TICKS;
            clearShot = RangedTargeting.hasClearShot(recruit, recruit.getEyePosition(), target);
        }

        if (distance > range) {
            backingOff = false;
            flankSpot = null;
            recruit.setRunning(distance > range * 1.5D);
            if (--repathTimer <= 0) {
                repathTimer = REPATH_TICKS;
                recruit.getNavigation().moveTo(target, chaseSpeed);
            }
            return false;
        }

        if (!clearShot) {
            backingOff = false;
            findAngle(target, chaseSpeed);
            return false;
        }

        // Clear shot: stop any path and work the bow on the move.
        flankSpot = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        repathTimer = 0;
        if (distance < range * TOO_CLOSE) {
            backingOff = true;
        } else if (distance > range * FAR_ENOUGH) {
            backingOff = false;
        }
        if (!hasAmmo) backingOff = distance < range * FAR_ENOUGH;

        if (--driftTimer <= 0) {
            driftTimer = 25 + recruit.getRandom().nextInt(35);
            driftRight = recruit.getRandom().nextBoolean();
        }
        float side = driftRight ? 1.0F : -1.0F;
        // Face the target so that "backwards" is away from it and "sideways" circles it.
        recruit.lookAt(target, 30.0F, 30.0F);
        if (recruit.getMoveControl() instanceof RecruitMoveControl move) {
            if (backingOff && canStepAway(target)) {
                move.strafe(-0.9F, side * 0.3F, BACKPEDAL_SPEED);
            } else if (canStep(target, side)) {
                move.strafe(0.0F, side * 0.8F, DRIFT_SPEED);
            } else {
                driftRight = !driftRight;
            }
        }
        return true;
    }

    /**
     * No clear shot from here: look a few steps to each side for a spot with one and go there,
     * otherwise head toward the target, which usually rounds the obstacle.
     */
    private void findAngle(LivingEntity target, double chaseSpeed) {
        if (flankSpot != null && --flankTimer > 0 && !recruit.getNavigation().isDone()) return;
        flankSpot = pickFlankSpot(target);
        flankTimer = 40;
        recruit.setRunning(true);
        if (flankSpot != null && recruit.getNavigation().moveTo(flankSpot.x, flankSpot.y, flankSpot.z, MovementHelper.JOG)) {
            return;
        }
        flankSpot = null;
        flankTimer = REPATH_TICKS;
        recruit.getNavigation().moveTo(target, chaseSpeed);
    }

    @Nullable
    private Vec3 pickFlankSpot(LivingEntity target) {
        Vec3 toTarget = target.position().subtract(recruit.position()).multiply(1.0D, 0.0D, 1.0D);
        if (toTarget.lengthSqr() < 1.0E-4D) return null;
        Vec3 dir = toTarget.normalize();
        Vec3 right = new Vec3(-dir.z, 0.0D, dir.x);
        double firstSide = recruit.getRandom().nextBoolean() ? 1.0D : -1.0D;
        double eyeHeight = recruit.getEyeHeight();
        for (int steps : FLANK_STEPS) {
            for (double side : new double[] {firstSide, -firstSide}) {
                // Straight to the side, and a little forward of it.
                for (double forward : new double[] {0.0D, 2.0D}) {
                    Vec3 spot = recruit.position().add(right.scale(side * steps)).add(dir.scale(forward));
                    Vec3 ground = groundAt(spot);
                    if (ground == null || !recruit.isWithinLeash(ground)) continue;
                    if (RangedTargeting.hasClearShot(recruit, ground.add(0.0D, eyeHeight, 0.0D), target)) return ground;
                }
            }
        }
        return null;
    }

    /** A standable spot at {@code spot}, up to a block higher or lower, or null. */
    @Nullable
    private Vec3 groundAt(Vec3 spot) {
        BlockPos base = BlockPos.containing(spot);
        for (int dy : new int[] {0, 1, -1}) {
            BlockPos pos = base.above(dy);
            if (MovementHelper.canStandAt(recruit, pos)) return Vec3.atBottomCenterOf(pos);
        }
        return null;
    }

    /** True if a few steps away from the target stays inside the recruit's leash. */
    private boolean canStepAway(LivingEntity target) {
        Vec3 away = recruit.position().subtract(target.position()).multiply(1.0D, 0.0D, 1.0D);
        if (away.lengthSqr() < 1.0E-4D) return true;
        return recruit.isWithinLeash(recruit.position().add(away.normalize().scale(3.0D)));
    }

    /** True if a couple of steps to that side stays inside the recruit's leash. */
    private boolean canStep(LivingEntity target, float side) {
        Vec3 toTarget = target.position().subtract(recruit.position()).multiply(1.0D, 0.0D, 1.0D);
        if (toTarget.lengthSqr() < 1.0E-4D) return true;
        Vec3 dir = toTarget.normalize();
        Vec3 right = new Vec3(-dir.z, 0.0D, dir.x);
        return recruit.isWithinLeash(recruit.position().add(right.scale(side * 2.0D)));
    }
}
