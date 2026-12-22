package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Stays beside the creature a PROTECT-mode recruit was ordered to guard. Falls back to following when it dies. */
public class RecruitProtectGoal extends Goal {
    private final RecruitEntity recruit;
    private LivingEntity charge;
    private int repathTimer;

    /** Stays close to the entity the recruit was ordered to protect. */
    public RecruitProtectGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() != MovementMode.PROTECT) return false;
        LivingEntity target = recruit.getProtectTarget();
        if (target == null) {
            if (recruit.tickCount % 20 == 0) recruit.setMode(MovementMode.FOLLOW);
            return false;
        }
        if (recruit.distanceToSqr(target) < 9.0D) return false;
        charge = target;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return recruit.getMode() == MovementMode.PROTECT && charge != null && charge.isAlive()
                && recruit.distanceToSqr(charge) > 6.25D;
    }

    @Override
    public void start() {
        repathTimer = 0;
    }

    @Override
    public void stop() {
        charge = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    @Override
    public void tick() {
        recruit.getLookControl().setLookAt(charge, 10.0F, recruit.getMaxHeadXRot());
        if (--repathTimer > 0) return;
        repathTimer = 10;
        double speed = Math.min(MovementHelper.paceFor(recruit, recruit.distanceTo(charge)), MovementHelper.RUN);
        MovementHelper.moveTowards(recruit, charge.position(), speed);
    }
}
