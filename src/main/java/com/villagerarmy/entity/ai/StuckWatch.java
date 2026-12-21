package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Notices when a recruit is stuck somewhere it can't walk out of (a pit, a ravine floor) and tells
 * the commander, so it can be fetched. A recruit counts as stuck when it is heading somewhere at least
 * two blocks higher and no route gets it any higher than it already is. It says so once, and again
 * every couple of minutes while it stays stuck.
 */
public final class StuckWatch {
    private static final int CHECK_INTERVAL = 20;
    /** Checks in a row before it counts, so landing somewhere awkward for a moment doesn't. */
    private static final int CHECKS_TO_COUNT = 3;
    private static final int REMIND_SECONDS = 120;

    private final RecruitEntity recruit;
    private int checkTimer;
    private int stuckChecks;
    private int remindSeconds;

    /** Creates the stuck watch for one recruit. */
    public StuckWatch(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Whether the recruit has been unable to reach where it is going for a while. */
    public boolean isStuck() {
        return stuckChecks >= CHECKS_TO_COUNT;
    }

    /** Checks whether the recruit is making progress, and tells the owner when it is trapped. */
    public void tick() {
        if (--checkTimer > 0) return;
        checkTimer = CHECK_INTERVAL;
        if (remindSeconds > 0) remindSeconds--;
        if (!isTrapped()) {
            stuckChecks = 0;
            remindSeconds = 0;
            return;
        }
        if (++stuckChecks >= CHECKS_TO_COUNT && remindSeconds <= 0) {
            recruit.getChatter().sayNow(RecruitChatter.Topic.STUCK);
            remindSeconds = REMIND_SECONDS;
        }
    }

    private boolean isTrapped() {
        Vec3 goal = recruit.getTravelGoal();
        if (goal == null || !recruit.isHired() || !recruit.onGround() || recruit.isPassenger() || recruit.isInWater()
                || recruit.getTarget() != null || recruit.isMovementBusy()) {
            return false;
        }
        if (goal.y - recruit.getY() < 1.5D) return false;
        if (goal.subtract(recruit.position()).horizontalDistanceSqr() > 32.0D * 32.0D) return false;
        Path path = recruit.getNavigation().createPath(BlockPos.containing(goal), 1);
        if (path == null) return true;
        if (path.canReach()) return false;
        return path.getEndNode() == null || path.getEndNode().y <= recruit.blockPosition().getY();
    }
}
