package com.villagerarmy.entity.ai;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Keeps a FOLLOW-mode recruit near its owner. Walks when close, jogs and then runs as the gap grows,
 * routes around obstacles toward the owner when no full path exists, and never teleports: the
 * further behind it falls, the faster it runs. While the owner stands still and roaming is on, it lets recruits drift further before
 * pulling them back, so {@link RecruitRoamGoal} can take over.
 */
public class RecruitFollowOwnerGoal extends Goal {
    private static final double STOP_DISTANCE = 2.5D;
    private static final double START_DISTANCE = 4.5D;

    private final RecruitEntity recruit;
    private Player owner;
    private int repathTimer;
    private Vec3 lastOwnerPos = Vec3.ZERO;

    /** Follows the owner, running faster the further behind it falls. */
    public RecruitFollowOwnerGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (recruit.getMode() != MovementMode.FOLLOW || !canSteer()) return false;
        Player player = recruit.getOwner();
        if (player == null || player.isSpectator() || player.level() != recruit.level()) return false;
        if (recruit.distanceToSqr(player) < startDistanceSqr()) return false;
        this.owner = player;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return recruit.getMode() == MovementMode.FOLLOW
                && owner != null && owner.isAlive() && owner.level() == recruit.level()
                && canSteer()
                && recruit.distanceToSqr(owner) > stopDistanceSqr();
    }

    /** Once the owner stands still, close enough to start the patrol around them counts as arrived. */
    private double stopDistanceSqr() {
        double stop = STOP_DISTANCE;
        if (recruit.getOrders().roamWhenIdle() && recruit.isOwnerIdle()) {
            stop = Config.ROAM_RADIUS.get() + 1.0D;
        }
        return stop * stop;
    }

    /** A recruit sitting in a boat or cart can't walk; one on a horse steers the horse. */
    private boolean canSteer() {
        Entity vehicle = recruit.getVehicle();
        return vehicle == null || vehicle instanceof Mob;
    }

    private double startDistanceSqr() {
        double start = START_DISTANCE;
        if (recruit.getOrders().roamWhenIdle() && recruit.isOwnerIdle()) {
            start = Config.ROAM_RADIUS.get() + 3.0D;
        }
        return start * start;
    }

    @Override
    public void start() {
        repathTimer = 0;
        lastOwnerPos = Vec3.ZERO;
    }

    @Override
    public void stop() {
        owner = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        recruit.getLookControl().setLookAt(owner, 10.0F, recruit.getMaxHeadXRot());
        double distance = recruit.distanceTo(owner);

        // Re-plan every half second, or straight away if the owner has moved a fair bit.
        boolean ownerMoved = owner.position().distanceToSqr(lastOwnerPos) > 4.0D;
        if (--repathTimer > 0 && !ownerMoved) return;
        repathTimer = 10;
        lastOwnerPos = owner.position();

        double speed = MovementHelper.paceFor(recruit, distance);
        MovementHelper.moveTowards(recruit, owner.position(), speed);
    }
}
