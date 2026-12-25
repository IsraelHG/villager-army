package com.villagerarmy.entity.ai;

import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Crossbow cycle: load (Quick Charge shortens it), then fire as soon as there is a clear shot, repeat. Crossbowmen never
 * switch to a melee weapon; they move like bowmen, closing into range and walking backwards while
 * they reload if the target gets close (see {@link RangedMovement}). The crossbow shows as loaded
 * while it is charged.
 */
public class RecruitCrossbowAttackGoal extends Goal {
    private enum State { UNLOADED, CHARGING, CHARGED, READY }

    private final RecruitEntity recruit;
    private final RangedMovement movement;
    private final double speed;
    private final float maxRange;
    private State state = State.UNLOADED;
    private int aimDelay;

    /** Loads and fires a crossbow from up to {@code maxRange} blocks away. */
    public RecruitCrossbowAttackGoal(RecruitEntity recruit, double speed, float maxRange) {
        this.recruit = recruit;
        this.movement = new RangedMovement(recruit);
        this.speed = speed;
        this.maxRange = maxRange;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return recruit.isHoldingCrossbow() && RangedTargeting.mayShoot(recruit) && RangedTargeting.aimPoint(recruit) != null;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = RangedTargeting.target(recruit);
        return canUse() && (target == null || recruit.isWithinLeash(target.position()));
    }

    @Override
    public void start() {
        recruit.setAggressive(true);
        movement.reset();
        state = CrossbowItem.isCharged(recruit.getMainHandItem()) ? State.CHARGED : State.UNLOADED;
    }

    @Override
    public void stop() {
        recruit.setAggressive(false);
        recruit.setRunning(false);
        if (recruit.isUsingItem()) {
            recruit.stopUsingItem();
            state = State.UNLOADED;
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Vec3 aim = RangedTargeting.aimPoint(recruit);
        if (aim == null) return;
        LivingEntity target = RangedTargeting.target(recruit);

        boolean canShoot;
        if (target == null) {
            recruit.getNavigation().stop();
            recruit.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
            canShoot = true;
        } else {
            boolean loaded = state == State.CHARGED || state == State.READY;
            canShoot = movement.tick(target, maxRange, speed, loaded || recruit.hasAmmo());
        }

        ItemStack crossbow = recruit.getMainHandItem();
        switch (state) {
            case UNLOADED -> {
                if (recruit.hasAmmo()) {
                    recruit.startUsingItem(InteractionHand.MAIN_HAND);
                    state = State.CHARGING;
                }
            }
            case CHARGING -> {
                if (!recruit.isUsingItem()) {
                    state = State.UNLOADED;
                } else if (recruit.getTicksUsingItem()
                        >= Mth.ceil(CrossbowItem.getChargeDuration(crossbow) / (1.0D + recruit.classBonus(ClassBonus.DRAW_SPEED)))) {
                    recruit.stopUsingItem();
                    CrossbowItem.setCharged(crossbow, true);
                    recruit.playSound(SoundEvents.CROSSBOW_LOADING_END, 1.0F, 1.0F);
                    state = State.CHARGED;
                    aimDelay = 3;
                }
            }
            case CHARGED -> {
                if (--aimDelay <= 0) state = State.READY;
            }
            case READY -> {
                if (canShoot) {
                    recruit.shootCrossbowAt(aim);
                    state = State.UNLOADED;
                }
            }
        }
    }
}
