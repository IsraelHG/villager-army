package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

import java.util.EnumSet;

/** In PROTECT mode, goes after whatever is a danger to the ward (see {@link com.villagerarmy.entity.WardGuard}). */
public class RecruitProtectTargetGoal extends TargetGoal {
    /** Calls between looks around. Goals are asked every other tick. */
    private static final int LOOK_INTERVAL = 4;

    private final RecruitEntity recruit;
    private LivingEntity threat;
    private int cooldown;

    /** Targets whatever threatens the one the recruit protects. */
    public RecruitProtectTargetGoal(RecruitEntity recruit) {
        super(recruit, false);
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() != MovementMode.PROTECT || recruit.getStance() == Stance.PASSIVE || recruit.isSleeping()) return false;
        if (--cooldown > 0) return false;
        cooldown = LOOK_INTERVAL;
        threat = recruit.getGuard().threat();
        return threat != null && canAttack(threat, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        recruit.setTarget(threat);
        super.start();
    }
}
