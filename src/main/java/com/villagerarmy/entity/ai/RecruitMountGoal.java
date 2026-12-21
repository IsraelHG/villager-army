package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.UUID;

/** Walks to the horse, boat or cart named by a "Mount" or "Back to mount" order and climbs on. */
public class RecruitMountGoal extends Goal {
    private static final double MAX_DISTANCE_SQR = 48.0D * 48.0D;

    private final RecruitEntity recruit;
    private Entity mount;
    private int repathTimer;
    private int timeout;

    /** Walks to the mount named by a Mount or Back to mount order and climbs on. */
    public RecruitMountGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!recruit.getOrders().mountOrdered() || recruit.isPassenger()) return false;
        UUID id = recruit.getOrders().lastMount();
        if (id == null || !(recruit.level() instanceof ServerLevel level)) {
            recruit.getOrders().setMountOrdered(false);
            return false;
        }
        Entity found = level.getEntity(id);
        if (found == null || !found.isAlive() || recruit.distanceToSqr(found) > MAX_DISTANCE_SQR) {
            recruit.getOrders().setMountOrdered(false);
            return false;
        }
        mount = found;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return mount != null && mount.isAlive() && timeout > 0 && !recruit.isPassenger()
                && recruit.getOrders().mountOrdered();
    }

    @Override
    public void start() {
        repathTimer = 0;
        timeout = 400;
    }

    @Override
    public void stop() {
        mount = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        if (timeout <= 0) recruit.getOrders().setMountOrdered(false);
    }

    @Override
    public void tick() {
        timeout--;
        if (recruit.distanceToSqr(mount) <= 4.0D) {
            recruit.getNavigation().stop();
            if (recruit.startRiding(mount)) {
                recruit.getOrders().setMountOrdered(false);
            } else {
                timeout = Math.min(timeout, 20); // full or not rideable; give up shortly
            }
            return;
        }
        if (--repathTimer <= 0) {
            repathTimer = 10;
            MovementHelper.moveTowards(recruit, mount.position(), MovementHelper.paceFor(recruit, recruit.distanceTo(mount)));
        }
    }
}
