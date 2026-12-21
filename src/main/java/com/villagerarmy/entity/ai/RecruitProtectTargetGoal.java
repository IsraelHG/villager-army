package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

import java.util.EnumSet;

/** In PROTECT mode, targets whatever hurts the guarded creature, or whatever it is fighting. */
public class RecruitProtectTargetGoal extends TargetGoal {
    private final RecruitEntity recruit;
    private LivingEntity threat;

    /** Targets whatever attacks the entity the recruit protects. */
    public RecruitProtectTargetGoal(RecruitEntity recruit) {
        super(recruit, false);
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() != MovementMode.PROTECT || recruit.getStance() == Stance.PASSIVE) return false;
        LivingEntity charge = recruit.getProtectTarget();
        if (charge == null) return false;
        threat = charge.getLastHurtByMob();
        if (threat == null || !threat.isAlive()) threat = charge.getLastHurtMob();
        return threat != null && threat.isAlive() && threat != recruit
                && recruit.canAttack(threat) && canAttack(threat, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        recruit.setTarget(threat);
        super.start();
    }
}
