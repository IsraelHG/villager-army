package com.villagerarmy.entity.ai;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Walks a loop of guard posts around a center point, pausing at each to look around.
 * <ul>
 *   <li>PATROL mode: the loop goes around the spot the recruit was told to patrol.</li>
 *   <li>FOLLOW mode with roaming on: once the owner has stood still for a few seconds, the recruit
 *       walks a perimeter around them, and drops it again the moment the owner moves off.</li>
 * </ul>
 * Each recruit starts at the post nearest to it and half of them walk the other way round, so a
 * squad spreads out along the perimeter instead of marching in a line.
 */
public class RecruitPatrolGoal extends Goal {
    private static final int POSTS = 8;
    private static final int GROUND_SEARCH = 4;

    private final RecruitEntity recruit;
    private Vec3 center = Vec3.ZERO;
    private int post;
    private int pauseTicks;
    private int stuckTicks;
    @Nullable private Vec3 destination;

    /** Walks a loop of posts around the patrol center, pausing at each. */
    public RecruitPatrolGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    /** The point being patrolled right now, or null when the recruit has no reason to patrol. */
    @Nullable
    private Vec3 currentCenter() {
        if (recruit.isPassenger() || recruit.getTarget() != null || recruit.isSleeping()) return null;
        MovementMode mode = recruit.getMode();
        if (mode == MovementMode.PATROL) {
            BlockPos pos = recruit.getOrders().patrolCenter();
            return pos == null ? null : Vec3.atBottomCenterOf(pos);
        }
        if (mode == MovementMode.FOLLOW && recruit.getOrders().roamWhenIdle() && recruit.isOwnerIdle()) {
            Player owner = recruit.getOwner();
            if (owner == null || owner.level() != recruit.level()) return null;
            return owner.position();
        }
        return null;
    }

    private int radius() {
        return recruit.getMode() == MovementMode.PATROL ? Config.PATROL_RADIUS.get() : Config.ROAM_RADIUS.get();
    }

    @Override
    public boolean canUse() {
        Vec3 found = currentCenter();
        if (found == null) return false;
        center = found;
        // Start at the post nearest to where the recruit is standing.
        double angle = Math.atan2(recruit.getZ() - center.z, recruit.getX() - center.x);
        post = Math.floorMod(Math.round((float) (angle / (Math.PI * 2.0D) * POSTS)), POSTS);
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        Vec3 found = currentCenter();
        if (found == null) return false;
        // The owner shuffled a little: shift the loop with them without restarting it.
        center = found;
        return true;
    }

    @Override
    public void start() {
        pauseTicks = 0;
        stuckTicks = 0;
        destination = null;
        recruit.setRunning(false);
    }

    @Override
    public void stop() {
        destination = null;
        recruit.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (pauseTicks > 0) {
            pauseTicks--;
            if (pauseTicks % 20 == 0) lookOutward();
            return;
        }
        if (destination == null) {
            destination = nextPost();
            if (destination == null) {
                // Nowhere to stand at this post (water, a wall); try the next one shortly.
                pauseTicks = 10;
                return;
            }
            recruit.getNavigation().moveTo(destination.x, destination.y, destination.z, MovementHelper.patrolPace(recruit));
            stuckTicks = 0;
            return;
        }
        boolean arrived = recruit.position().distanceToSqr(destination) < 1.5D;
        if (arrived || recruit.getNavigation().isDone() || ++stuckTicks > 160) {
            destination = null;
            recruit.getNavigation().stop();
            recruit.setRunning(false);
            // A short look around at each post (half a second to a second and a half), now and then a little longer.
            pauseTicks = arrived ? 10 + recruit.getRandom().nextInt(recruit.getRandom().nextInt(5) == 0 ? 50 : 20) : 0;
        }
    }

    /** Advances to the next post round the loop and finds solid ground there. */
    @Nullable
    private Vec3 nextPost() {
        post = Math.floorMod(post + direction(), POSTS);
        double angle = post * (Math.PI * 2.0D / POSTS);
        int radius = radius();
        int x = Mth.floor(center.x + Math.cos(angle) * radius);
        int z = Mth.floor(center.z + Math.sin(angle) * radius);
        int y = Mth.floor(center.y);
        for (int dy = 0; dy <= GROUND_SEARCH; dy++) {
            for (int sign : new int[]{1, -1}) {
                if (dy == 0 && sign < 0) continue;
                BlockPos pos = new BlockPos(x, y + dy * sign, z);
                if (MovementHelper.canStandAt(recruit, pos)) return Vec3.atBottomCenterOf(pos);
            }
        }
        return null;
    }

    /** Clockwise or anticlockwise, fixed per recruit so the loop doesn't flip back and forth. */
    private int direction() {
        return (recruit.getId() & 1) == 0 ? 1 : -1;
    }

    /** At a post, the recruit keeps an eye on the ground outside the perimeter. */
    private void lookOutward() {
        Vec3 out = recruit.position().subtract(center).normalize();
        double spread = (recruit.getRandom().nextDouble() - 0.5D) * 1.6D;
        double x = out.x * Math.cos(spread) - out.z * Math.sin(spread);
        double z = out.x * Math.sin(spread) + out.z * Math.cos(spread);
        recruit.getLookControl().setLookAt(recruit.getX() + x * 8.0D, recruit.getEyeY(), recruit.getZ() + z * 8.0D);
    }
}
