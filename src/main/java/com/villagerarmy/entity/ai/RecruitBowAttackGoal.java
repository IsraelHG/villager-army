package com.villagerarmy.entity.ai;

import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Draws and fires a bow at the target (or at a strategic-fire point), loosing the moment the draw is
 * full and the shot is clear. Bowmen never switch to a melee
 * weapon: they close in until in range, then shoot, walking backwards if the target gets close (see
 * {@link RangedMovement}). Without arrows they keep their distance. Gives up the chase beyond the
 * recruit's leash.
 */
public class RecruitBowAttackGoal extends Goal {
    /** Ticks for a full draw, as for a player. A practised Bowman gets there sooner. */
    private static final int FULL_DRAW = 20;

    private final RecruitEntity recruit;
    private final RangedMovement movement;
    private final double speed;
    private final int attackInterval;
    private final float maxRange;
    private int attackTime = -1;
    private int lostSightTicks;

    /** Shoots with a bow from up to {@code maxRange} blocks away. */
    public RecruitBowAttackGoal(RecruitEntity recruit, double speed, int attackInterval, float maxRange) {
        this.recruit = recruit;
        this.movement = new RangedMovement(recruit);
        this.speed = speed;
        this.attackInterval = attackInterval;
        this.maxRange = maxRange;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return recruit.isHoldingBow() && RangedTargeting.mayShoot(recruit) && RangedTargeting.aimPoint(recruit) != null;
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
    }

    @Override
    public void stop() {
        recruit.setAggressive(false);
        recruit.setRunning(false);
        lostSightTicks = 0;
        attackTime = -1;
        recruit.stopUsingItem();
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

        boolean hasAmmo = recruit.hasAmmo();
        boolean canShoot;
        if (target == null) {
            // Strategic fire: stand and loose arrows at the point.
            recruit.getNavigation().stop();
            recruit.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
            canShoot = true;
        } else {
            canShoot = movement.tick(target, maxRange, speed, hasAmmo);
        }
        if (canShoot) {
            lostSightTicks = 0;
        } else {
            lostSightTicks++;
        }

        if (recruit.isUsingItem()) {
            if (!hasAmmo || lostSightTicks > 200) {
                recruit.stopUsingItem();
            } else if (canShoot) {
                // Loose the moment the draw is full.
                int drawTicks = recruit.getTicksUsingItem();
                if (drawTicks >= Mth.ceil(FULL_DRAW / (1.0D + recruit.classBonus(ClassBonus.DRAW_SPEED)))) {
                    recruit.stopUsingItem();
                    recruit.shootBowAt(aim, BowItem.getPowerForTime(FULL_DRAW));
                    attackTime = target == null ? attackInterval * 4 : attackInterval;
                }
            }
        } else if (--attackTime <= 0 && hasAmmo && lostSightTicks <= 200) {
            // Draw on the way into range or round the obstacle, so the arrow flies as soon as there's a shot.
            recruit.startUsingItem(InteractionHand.MAIN_HAND);
        }
    }
}
