package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;

/**
 * Vanilla movement with a few changes. Sprinting is only for looks: its 30% is taken back off, so the
 * pace a goal asks for is the pace it gets. The route just ahead can hold the pace down (see
 * {@link RecruitNavigation#paceCap()}). Plus strafing at a chosen speed rather than the slow shuffle skeletons use, and
 * standing still (path kept) while the soldier waits its turn at a narrow spot.
 */
public class RecruitMoveControl extends MoveControl {
    /** What sprinting multiplies movement speed by. */
    private static final double SPRINT_BOOST = 1.3D;

    /** Creates the move control for a recruit. */
    public RecruitMoveControl(Mob mob) {
        super(mob);
    }

    @Override
    public void tick() {
        if (operation == Operation.MOVE_TO && mob instanceof RecruitEntity recruit && recruit.getFileDiscipline().isYielding()) {
            mob.setSpeed(0.0F);
            mob.setZza(0.0F);
            mob.setXxa(0.0F);
            return;
        }
        if (operation == Operation.MOVE_TO && mob instanceof RecruitEntity recruit && !recruit.isMovementBusy()) {
            double asked = speedModifier;
            double pace = recruit.isSprinting() ? asked / SPRINT_BOOST : asked;
            if (recruit.getNavigation() instanceof RecruitNavigation navigation) pace = Math.min(pace, navigation.paceCap());
            speedModifier = pace;
            super.tick();
            speedModifier = asked;
            return;
        }
        super.tick();
    }

    /**
     * Walks relative to where the recruit faces: {@code forward} below zero walks backwards,
     * {@code right} sidesteps. Lasts one tick, so call it every tick to keep going. Like vanilla,
     * it won't step off a ledge.
     */
    public void strafe(float forward, float right, double speed) {
        super.strafe(forward, right);
        this.speedModifier = speed;
    }
}
