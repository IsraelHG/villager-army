package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.order.OrderService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.EnumSet;

/**
 * Carries out an Attack order on an area: picks the nearest hostile mob inside the area, and the
 * next one when that falls, until the area is clear. Then the order is done and the recruit goes back
 * to choosing targets the usual way, attacking what it sees around it.
 */
public class RecruitAttackAreaGoal extends Goal {
    private final RecruitEntity recruit;
    @Nullable private LivingEntity target;
    private int scanCooldown;

    /** Targets hostile mobs inside the area given by an Attack order. */
    public RecruitAttackAreaGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Nullable
    private Vec3 area() {
        BlockPos pos = recruit.getOrders().attackArea(recruit.level().getGameTime());
        return pos == null ? null : Vec3.atBottomCenterOf(pos);
    }

    @Override
    public boolean canUse() {
        // A countdown rather than tickCount % n: goals are only checked every other tick.
        if (--scanCooldown > 0) return false;
        scanCooldown = 5;
        Vec3 area = area();
        if (area == null || !recruit.isHired()) return false;
        target = OrderService.enemiesInArea(recruit.level(), area, recruit.getOrders().attackAreaRadius()).stream()
                .filter(recruit::canAttack)
                .min(Comparator.comparingDouble(recruit::distanceToSqr))
                .orElse(null);
        if (target == null) {
            // Area cleared: the order is done.
            recruit.getOrders().setAttackArea(null, 0L);
            return false;
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        Vec3 area = area();
        if (area == null || target == null || !target.isAlive() || recruit.getTarget() != target) return false;
        double reach = recruit.getOrders().attackAreaRadius() + 4.0D;
        return target.position().distanceToSqr(area.x, target.getY(), area.z) <= reach * reach;
    }

    @Override
    public void start() {
        recruit.setTarget(target);
    }

    @Override
    public void stop() {
        target = null;
        scanCooldown = 0;
    }
}
