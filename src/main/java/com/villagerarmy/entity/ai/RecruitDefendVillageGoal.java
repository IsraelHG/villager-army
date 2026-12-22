package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

/**
 * Recruits for hire defend their village the way iron golems do: whoever attacks a villager, a golem
 * or one of the village's soldiers nearby becomes their target, player or mob.
 */
public class RecruitDefendVillageGoal extends TargetGoal {
    private static final double RANGE = 16.0D;
    /** Only fresh attacks count: the last 5 seconds. */
    private static final int MEMORY_TICKS = 100;

    private final RecruitEntity recruit;
    @Nullable private LivingEntity attacker;
    private int scanCooldown;

    /** Targets whatever attacks a villager, golem or recruit for hire nearby. */
    public RecruitDefendVillageGoal(RecruitEntity recruit) {
        super(recruit, false, false);
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        // Hired soldiers only defend villagers under a Lieutenant Colonel or above.
        if (recruit.isHired() && !com.villagerarmy.army.RankAbilities.defendsVillagers(recruit)) return false;
        // A look around every few checks is plenty, and keeps big villages cheap.
        if (--scanCooldown > 0) return false;
        scanCooldown = 5;
        attacker = null;
        List<LivingEntity> neighbours = recruit.level().getEntitiesOfClass(LivingEntity.class,
                recruit.getBoundingBox().inflate(RANGE), e -> e != recruit && e.isAlive() && isVillageFolk(e));
        for (LivingEntity victim : neighbours) {
            LivingEntity culprit = victim.getLastHurtByMob();
            if (culprit == null || !culprit.isAlive() || culprit == recruit) continue;
            if (victim.tickCount - victim.getLastHurtByMobTimestamp() > MEMORY_TICKS) continue;
            if (culprit instanceof Player player && (player.isCreative() || player.isSpectator())) continue;
            // A hired soldier goes after monsters, never players or other soldiers.
            if (recruit.isHired() && (culprit instanceof Player || culprit instanceof RecruitEntity)) continue;
            if (isVillageFolk(culprit) || !recruit.canAttack(culprit)) continue;
            if (!canAttack(culprit, TargetingConditions.forCombat().ignoreLineOfSight())) continue;
            attacker = culprit;
            return true;
        }
        return false;
    }

    private static boolean isVillageFolk(LivingEntity entity) {
        return entity instanceof AbstractVillager || entity instanceof IronGolem
                || entity instanceof RecruitEntity other && !other.isHired();
    }

    @Override
    public void start() {
        recruit.setTarget(attacker);
        this.targetMob = attacker;
        super.start();
    }
}
