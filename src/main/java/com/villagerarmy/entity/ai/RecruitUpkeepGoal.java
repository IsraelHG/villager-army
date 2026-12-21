package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Restocks from the upkeep container (a chest, barrel or any block inventory) set by the "Upkeep"
 * order: takes food when hungry with none left, and arrows when a bow or crossbow runs dry.
 */
public class RecruitUpkeepGoal extends Goal {
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;
    private static final int FOOD_TO_TAKE = 16;
    private static final int ARROWS_TO_TAKE = 32;

    private final RecruitEntity recruit;
    private BlockPos container;
    private int repathTimer;
    private int timeout;

    /** Takes food and arrows from the upkeep chest when running low. */
    public RecruitUpkeepGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean needsFood() {
        return recruit.getFoodData().getFoodLevel() <= 14 && !recruit.hasFoodInBackpack();
    }

    private boolean needsArrows() {
        return RecruitEntity.isRangedWeapon(recruit.getMainHandItem()) && !recruit.hasAmmo();
    }

    @Override
    public boolean canUse() {
        if (recruit.tickCount % 40 != 0 || recruit.getTarget() != null || recruit.isPassenger()) return false;
        BlockPos pos = recruit.getOrders().upkeepPos();
        if (pos == null || !(needsFood() || needsArrows())) return false;
        if (recruit.position().distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE_SQR) return false;
        if (!(recruit.level().getBlockEntity(pos) instanceof Container)) return false;
        container = pos;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return container != null && timeout > 0 && recruit.getTarget() == null && (needsFood() || needsArrows());
    }

    @Override
    public void start() {
        repathTimer = 0;
        timeout = 600;
    }

    @Override
    public void stop() {
        container = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    @Override
    public void tick() {
        timeout--;
        Vec3 center = Vec3.atCenterOf(container);
        if (recruit.position().distanceToSqr(center) <= 6.25D) {
            restock();
            container = null;
            return;
        }
        if (--repathTimer <= 0) {
            repathTimer = 20;
            MovementHelper.moveTowards(recruit, center, MovementHelper.paceFor(recruit, Math.sqrt(recruit.position().distanceToSqr(center))));
        }
    }

    private void restock() {
        BlockEntity blockEntity = recruit.level().getBlockEntity(container);
        if (!(blockEntity instanceof Container inventory)) return;
        int food = needsFood() ? FOOD_TO_TAKE : 0;
        int arrows = needsArrows() ? ARROWS_TO_TAKE : 0;
        for (int i = 0; i < inventory.getContainerSize() && (food > 0 || arrows > 0); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            int wanted = 0;
            if (food > 0 && recruit.isSafeFood(stack, false)) wanted = Math.min(food, stack.getCount());
            else if (arrows > 0 && stack.getItem() instanceof ArrowItem) wanted = Math.min(arrows, stack.getCount());
            if (wanted == 0) continue;

            ItemStack taken = stack.copyWithCount(wanted);
            ItemStack left = recruit.getBackpack().addItem(taken);
            int moved = wanted - left.getCount();
            if (moved <= 0) break; // backpack full
            stack.shrink(moved);
            if (recruit.isSafeFood(taken, false)) food -= moved;
            else arrows -= moved;
        }
        inventory.setChanged();
    }
}
