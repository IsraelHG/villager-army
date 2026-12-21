package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Targets whatever the recruit's owner last attacked. Aggressive and raiding recruits only. */
public class RecruitAssistOwnerGoal extends TargetGoal {
    private final RecruitEntity recruit;
    private LivingEntity victim;
    private int lastTimestamp;

    /** Targets whatever the owner last attacked. */
    public RecruitAssistOwnerGoal(RecruitEntity recruit) {
        super(recruit, false);
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (!recruit.getStance().atLeast(Stance.AGGRESSIVE) || recruit.isSleeping()) return false;
        Player owner = recruit.getOwner();
        if (owner == null) return false;
        victim = owner.getLastHurtMob();
        int timestamp = owner.getLastHurtMobTimestamp();
        return timestamp != lastTimestamp && victim != null
                && recruit.canAttack(victim) && canAttack(victim, TargetingConditions.DEFAULT);
    }

    @Override
    public void start() {
        recruit.setTarget(victim);
        Player owner = recruit.getOwner();
        if (owner != null) lastTimestamp = owner.getLastHurtMobTimestamp();
        super.start();
    }
}
