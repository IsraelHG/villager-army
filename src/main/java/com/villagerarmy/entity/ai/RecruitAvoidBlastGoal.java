package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Gets clear of a creeper that is about to blow up next to the soldier, whatever it's busy with, and lets
 * it carry on afterwards. If it can't get away it turns on the creeper instead. A creeper it's already
 * fighting is up to its attack goal.
 */
public class RecruitAvoidBlastGoal extends Goal {
    /** How near a lit creeper has to be before it matters. */
    private static final double DANGER_RANGE = 6.0D;
    private static final double SPEED = 1.0D;

    private final RecruitEntity recruit;
    private final CreeperRetreat retreat;
    @Nullable private Creeper creeper;

    /** Steps away from lit creepers. */
    public RecruitAvoidBlastGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.retreat = new CreeperRetreat(recruit);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (recruit.isSleeping() || recruit.isDown()) return false;
        creeper = null;
        double nearest = DANGER_RANGE * DANGER_RANGE;
        for (Creeper other : recruit.level().getEntitiesOfClass(Creeper.class, recruit.getBoundingBox().inflate(DANGER_RANGE),
                CreeperRetreat::isLit)) {
            double distance = other.distanceToSqr(recruit);
            if (distance > nearest || !recruit.getSensing().hasLineOfSight(other)) continue;
            nearest = distance;
            creeper = other;
        }
        return creeper != null && creeper != recruit.getTarget();
    }

    @Override
    public boolean canContinueToUse() {
        return creeper != null && CreeperRetreat.isLit(creeper) && creeper != recruit.getTarget() && !recruit.isDown()
                && creeper.distanceToSqr(recruit) < CreeperRetreat.BLAST_RANGE * CreeperRetreat.BLAST_RANGE;
    }

    @Override
    public void start() {
        recruit.setRunning(false);
        recruit.getShieldGuard().setGuarding(true);
    }

    @Override
    public void stop() {
        creeper = null;
        recruit.getNavigation().stop();
        recruit.getShieldGuard().setGuarding(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (creeper == null) return;
        recruit.getLookControl().setLookAt(creeper, 30.0F, 30.0F);
        retreat.step(creeper, SPEED);
        if (retreat.isStuck() && creeper.distanceToSqr(recruit) < DANGER_RANGE * DANGER_RANGE && recruit.getStance() != Stance.PASSIVE && recruit.canAttack(creeper)) {
            recruit.setTarget(creeper);
        }
    }
}
