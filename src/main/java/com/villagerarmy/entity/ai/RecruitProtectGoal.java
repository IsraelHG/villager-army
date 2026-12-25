package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Keeps a PROTECT-mode recruit beside its ward. Each guard has its own place in a loose ring, so they
 * don't crowd the ward or stand on each other's toes. With the ward out of reach, they wait where
 * they last saw it.
 */
public class RecruitProtectGoal extends Goal {
    /** The ring is this wide at its narrowest, with guards on one of a few circles a block apart. */
    private static final double RING = 2.5D;
    private static final int CIRCLES = 3;
    /** How far the ward gets from a guard's own circle before the guard comes along. */
    private static final double SLACK = 2.5D;
    private static final double ARRIVED = 1.3D;
    /** An angle that spreads guards evenly however many there are. */
    private static final double GOLDEN_ANGLE = Math.PI * (3.0D - Math.sqrt(5.0D));
    private static final int REPATH_TICKS = 10;

    private final RecruitEntity recruit;
    private int repathTimer;

    /** Stays close to whoever the recruit was ordered to protect. */
    public RecruitProtectGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!canSteer()) return false;
        Vec3 center = recruit.getGuard().position();
        if (center == null) return false;
        double start = radius() + SLACK;
        return recruit.position().distanceToSqr(center) > start * start;
    }

    @Override
    public boolean canContinueToUse() {
        if (!canSteer()) return false;
        Vec3 center = recruit.getGuard().position();
        if (center == null || recruit.position().distanceToSqr(place(center)) < ARRIVED * ARRIVED) return false;
        // Close by with nowhere left to go is as good as arrived.
        double near = radius() + SLACK;
        return !recruit.getNavigation().isDone() || recruit.position().distanceToSqr(center) > near * near;
    }

    /** A recruit in a boat or cart can't walk; one on a horse steers the horse. */
    private boolean canSteer() {
        return recruit.getMode() == MovementMode.PROTECT
                && (recruit.getVehicle() == null || recruit.getVehicle() instanceof Mob);
    }

    @Override
    public void start() {
        repathTimer = 0;
        tick();
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    @Override
    public void tick() {
        LivingEntity ward = recruit.getGuard().ward();
        if (ward != null) recruit.getLookControl().setLookAt(ward, 10.0F, recruit.getMaxHeadXRot());
        if (--repathTimer > 0) return;
        repathTimer = adjustedTickDelay(REPATH_TICKS);
        Vec3 center = recruit.getGuard().position();
        if (center == null) return;
        Vec3 place = place(center);
        double speed = Math.min(MovementHelper.paceFor(recruit, Math.sqrt(recruit.position().distanceToSqr(place))), MovementHelper.RUN);
        MovementHelper.moveTowards(recruit, place, speed);
    }

    private double radius() {
        LivingEntity ward = recruit.getGuard().ward();
        return RING + Math.floorMod(recruit.getId(), CIRCLES) + (ward == null ? 0.0D : ward.getBbWidth() / 2.0D);
    }

    /** This guard's place around {@code center}, or the center itself where there's no room for it. */
    private Vec3 place(Vec3 center) {
        double angle = recruit.getId() * GOLDEN_ANGLE;
        Vec3 spot = center.add(Mth.cos((float) angle) * radius(), 0.0D, Mth.sin((float) angle) * radius());
        for (int dy : new int[]{0, 1, -1}) {
            BlockPos pos = BlockPos.containing(spot).above(dy);
            if (MovementHelper.canStandAt(recruit, pos)) return new Vec3(spot.x, pos.getY(), spot.z);
        }
        return center;
    }
}
