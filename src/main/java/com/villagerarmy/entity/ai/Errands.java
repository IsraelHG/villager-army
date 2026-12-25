package com.villagerarmy.entity.ai;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;

/** Rules for soldiers leaving their post for a moment to fetch something. */
final class Errands {
    /** A soldier following its commander goes no further than this. */
    private static final double NEARBY = 24.0D;
    /** Ticks after the last hit before it feels safe to go. */
    private static final int QUIET_TICKS = 200;

    private Errands() {}

    /**
     * How far a soldier may go to a depot right now, or 0 if it shouldn't go at all. One following or
     * guarding someone waits until they stand still, unless it's urgent.
     */
    static double range(RecruitEntity soldier, boolean urgent) {
        if (!soldier.isHired() || soldier.getTarget() != null || soldier.isPassenger() || soldier.isSleeping()
                || soldier.isMovementBusy() || soldier.isEatingFood()) return 0.0D;
        if (soldier.getLastHurtByMob() != null && soldier.tickCount - soldier.getLastHurtByMobTimestamp() < QUIET_TICKS) return 0.0D;
        double range = Config.UPKEEP_RANGE.get();
        return switch (soldier.getMode()) {
            case FOLLOW -> urgent || soldier.isOwnerIdle() ? Math.min(NEARBY, range) : 0.0D;
            case PROTECT -> urgent || soldier.getGuard().isWardIdle() ? Math.min(NEARBY, range) : 0.0D;
            default -> range;
        };
    }
}
