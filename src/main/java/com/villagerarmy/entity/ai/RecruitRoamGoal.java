package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Idle strolling in WANDER mode: recruits mill about their anchor point, which is how recruits for
 * hire hang around their village. Walking a perimeter is {@link RecruitPatrolGoal}'s job.
 */
public class RecruitRoamGoal extends Goal {
    private static final int WANDER_RADIUS = 12;

    private final RecruitEntity recruit;
    private Vec3 destination;

    /** Strolls around the anchor point in Wander mode. */
    public RecruitRoamGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Nullable
    private Vec3 center() {
        return recruit.getMode() == MovementMode.WANDER ? recruit.getLeashCenter() : null;
    }

    @Override
    public boolean canUse() {
        if (recruit.isPassenger() || recruit.getTarget() != null) return false;
        if (recruit.getRandom().nextInt(100) != 0) return false;
        Vec3 center = center();
        if (center == null) return false;
        destination = MovementHelper.randomSpotNear(recruit, center, WANDER_RADIUS);
        return destination != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !recruit.getNavigation().isDone() && recruit.getTarget() == null && center() != null;
    }

    @Override
    public void start() {
        recruit.getNavigation().moveTo(destination.x, destination.y, destination.z, MovementHelper.patrolPace(recruit));
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }
}
