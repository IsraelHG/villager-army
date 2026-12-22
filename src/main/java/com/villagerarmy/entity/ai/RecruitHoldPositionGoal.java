package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Walks (or runs, if far) to the recruit's post in HOLD mode, then stays there facing the ordered
 * direction until given another order. "Move here" and formations use this too.
 *
 * <p>If the exact spot can't be reached (a fence, a ledge, another soldier standing on it), the
 * recruit gets as close as it can and makes that its post, rather than milling about trying.
 */
public class RecruitHoldPositionGoal extends Goal {
    private static final double ARRIVED_SQR = 1.0D;

    private final RecruitEntity recruit;
    /** Close enough to settle for when the exact spot can't be reached. */
    private static final double SETTLE_DISTANCE = 6.0D;
    /** Seconds without getting any closer before settling. */
    private static final int SETTLE_AFTER = 3;

    private int repathTimer;
    private double bestDistance;
    private int noProgress;

    /** Walks back to the post and stands there facing the way it was ordered. */
    public RecruitHoldPositionGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    private Vec3 post() {
        BlockPos pos = recruit.getOrders().holdPos();
        return pos == null ? null : Vec3.atBottomCenterOf(pos);
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() != MovementMode.HOLD || recruit.isPassenger() && !(recruit.getVehicle() instanceof net.minecraft.world.entity.Mob)) {
            return false;
        }
        Vec3 post = post();
        return post != null && recruit.position().distanceToSqr(post) > ARRIVED_SQR;
    }

    @Override
    public boolean canContinueToUse() {
        Vec3 post = post();
        return recruit.getMode() == MovementMode.HOLD && post != null
                && recruit.position().distanceToSqr(post) > ARRIVED_SQR * 0.5D;
    }

    @Override
    public void start() {
        repathTimer = 0;
        bestDistance = Double.MAX_VALUE;
        noProgress = 0;
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        if (recruit.getMode() == MovementMode.HOLD) {
            // Face the way the commander was facing when the formation was set.
            float yaw = recruit.getOrders().holdYaw();
            recruit.setYRot(yaw);
            recruit.setYBodyRot(yaw);
            recruit.setYHeadRot(yaw);
        }
    }

    @Override
    public void tick() {
        if (--repathTimer > 0) return;
        // A route can only be planned from the ground: in the air (just jumped or landed) it tries again soon.
        repathTimer = recruit.onGround() ? 10 : 3;
        Vec3 post = post();
        if (post == null) return;
        double distance = Math.sqrt(recruit.position().distanceToSqr(post));
        if (distance < bestDistance - 0.5D) {
            bestDistance = distance;
            noProgress = 0;
        } else if (++noProgress >= SETTLE_AFTER && distance <= SETTLE_DISTANCE && recruit.onGround()
                // Not when the post is above it: that's a hole to climb out of, not a spot to settle for.
                && post.y - recruit.getY() < 1.5D && !recruit.isMovementBusy()) {
            recruit.getOrders().settleHoldPos(recruit.blockPosition());
            recruit.getNavigation().stop();
            return;
        }
        double speed = MovementHelper.marchPace(recruit, distance);
        // Near the post, head straight for it; the random step towards it is only for long trips.
        if (distance <= SETTLE_DISTANCE) {
            recruit.setTravelGoal(post);
            if (!recruit.isMovementBusy()) recruit.getNavigation().moveTo(post.x, post.y, post.z, speed);
        } else {
            MovementHelper.moveTowards(recruit, post, speed);
        }
    }
}
