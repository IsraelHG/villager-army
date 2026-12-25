package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Targets whatever last hurt the recruit's owner. */
public class RecruitDefendOwnerGoal extends TargetGoal {
    private final RecruitEntity recruit;
    private LivingEntity attacker;
    private int lastTimestamp;

    /** Targets whatever attacks the owner. */
    public RecruitDefendOwnerGoal(RecruitEntity recruit) {
        super(recruit, false);
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (recruit.getStance() == Stance.PASSIVE || recruit.isSleeping()) return false;
        Player owner = recruit.getOwner();
        if (owner == null) return false;
        attacker = owner.getLastHurtByMob();
        int timestamp = owner.getLastHurtByMobTimestamp();
        // A guard doesn't walk off and leave its ward to help far away.
        if (attacker != null && recruit.getMode() == MovementMode.PROTECT && !recruit.isWithinLeash(attacker.position())) return false;
        return timestamp != lastTimestamp && attacker != null
                && recruit.canAttack(attacker) && canAttack(attacker, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        recruit.setTarget(attacker);
        Player owner = recruit.getOwner();
        if (owner != null) lastTimestamp = owner.getLastHurtByMobTimestamp();
        super.start();
    }
}
