package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

/**
 * Single file through narrow places. A moving soldier looks a few steps along its path for a spot
 * one block wide (a door, a bridge, a stairwell, a gap in a wall). If a comrade who should go first
 * is heading for the same spot, or someone is in it right now, the soldier stops short and waits its
 * turn instead of shoving in. The order is: whoever is in charge, then the melee soldiers by rank,
 * then the ranged soldiers by rank and level. Nobody waits longer than three seconds, so a comrade
 * who wandered off can't hold everyone up.
 */
public final class FileDiscipline {
    private static final int CHECK_TICKS = 5;
    /** How many path steps ahead to look for a narrow spot. */
    private static final int LOOK_AHEAD = 6;
    /** Comrades this close to the narrow spot are in the queue for it. */
    private static final double QUEUE_RANGE = 7.0D;
    /** A soldier waits once it's this close to the narrow spot. */
    private static final double WAIT_DISTANCE = 2.6D;
    /** Someone this close to the narrow spot is in it. */
    private static final double INSIDE = 1.1D;
    private static final int MAX_WAIT = 60;

    private final RecruitEntity recruit;
    @Nullable private BlockPos narrow;
    private boolean yielding;
    private int waited;
    /** After giving up on waiting, push through this spot without stopping again. */
    @Nullable private BlockPos gaveUpOn;

    /** Creates the single-file helper for one recruit. */
    public FileDiscipline(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Whether the soldier is standing aside for now. The move control holds it still while this is true. */
    public boolean isYielding() {
        return yielding;
    }

    /** The narrow spot ahead on the soldier's path, if any. */
    @Nullable
    public BlockPos narrowAhead() {
        return narrow;
    }

    /**
     * Looks ahead on the current path for a narrow spot and decides whether to wait for a comrade.
     */
    public void tick() {
        if (yielding && ++waited > MAX_WAIT) {
            gaveUpOn = narrow;
            stop();
            return;
        }
        if (recruit.tickCount % CHECK_TICKS != 0) return;
        if (!recruit.isHired() || recruit.getTarget() != null || recruit.isPassenger() || recruit.onClimbable()) {
            stop();
            narrow = null;
            return;
        }
        narrow = findNarrow(recruit.level(), recruit.getNavigation().getPath());
        if (narrow == null || narrow.equals(gaveUpOn)) {
            stop();
            if (narrow == null) gaveUpOn = null;
            return;
        }
        boolean wait = shouldWait();
        if (wait && !yielding) waited = 0;
        yielding = wait;
        if (yielding) recruit.getLookControl().setLookAt(Vec3.atCenterOf(narrow));
    }

    private void stop() {
        yielding = false;
        waited = 0;
    }

    private boolean shouldWait() {
        Vec3 spot = Vec3.atBottomCenterOf(narrow);
        double mine = horizontalDistance(recruit.position(), spot);
        if (mine > WAIT_DISTANCE || mine < INSIDE) return false;
        List<RecruitEntity> queue = recruit.level().getEntitiesOfClass(RecruitEntity.class,
                recruit.getBoundingBox().inflate(QUEUE_RANGE),
                r -> r != recruit && r.isAlive() && r.isHired() && r.getTarget() == null
                        && recruit.getOwnerUUID() != null && recruit.getOwnerUUID().equals(r.getOwnerUUID()));
        if (queue.isEmpty()) return false;
        RecruitEntity leader = queue.stream().filter(r -> sameSpot(r)).min(SENIOR).orElse(null);
        if (leader == null || SENIOR.compare(recruit, leader) < 0) leader = recruit;
        for (RecruitEntity other : queue) {
            Vec3 at = other.position();
            double theirs = horizontalDistance(at, spot);
            // Someone is going through right now: wait for them to clear it.
            if (theirs < INSIDE && Math.abs(at.y - spot.y) < 2.0D) return true;
            // Someone who goes first is heading for it too.
            if (sameSpot(other) && !other.getFileDiscipline().isYielding()
                    && comesFirst(other, recruit, leader) && theirs <= QUEUE_RANGE) return true;
        }
        return false;
    }

    private boolean sameSpot(RecruitEntity other) {
        BlockPos theirs = other.getFileDiscipline().narrowAhead();
        return theirs != null && theirs.distManhattan(narrow) <= 1;
    }

    /** Higher rank first, then higher level, then health. */
    private static final Comparator<RecruitEntity> SENIOR = Comparator
            .comparingInt((RecruitEntity r) -> r.getRank().seniority())
            .thenComparingInt(RecruitEntity::getExperienceLevel)
            .thenComparingDouble(RecruitEntity::getHealth)
            .reversed();

    /**
     * Whether {@code a} goes through before {@code b}: the one in charge goes first, then melee
     * soldiers by rank, then ranged soldiers by rank and level.
     */
    public static boolean comesFirst(RecruitEntity a, RecruitEntity b, RecruitEntity leader) {
        if (a == leader) return true;
        if (b == leader) return false;
        boolean aRanged = a.isHoldingRangedWeapon();
        boolean bRanged = b.isHoldingRangedWeapon();
        if (aRanged != bRanged) return bRanged;
        int bySeniority = SENIOR.compare(a, b);
        if (bySeniority != 0) return bySeniority < 0;
        return a.getId() < b.getId();
    }

    /** The first one-block-wide spot within the next few steps of the path, if any. */
    @Nullable
    static BlockPos findNarrow(Level level, @Nullable Path path) {
        if (path == null || path.isDone()) return null;
        int start = path.getNextNodeIndex();
        int end = Math.min(path.getNodeCount(), start + LOOK_AHEAD);
        for (int i = Math.max(1, start); i < end; i++) {
            Node from = path.getNode(i - 1);
            Node to = path.getNode(i);
            int dx = to.x - from.x;
            int dz = to.z - from.z;
            if (dx == 0 && dz == 0) continue;
            BlockPos pos = to.asBlockPos();
            if (isNarrow(level, pos, Math.abs(dx) >= Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z)) return pos;
        }
        return null;
    }

    /** Whether there's no room beside {@code pos}, across the way the path runs. */
    public static boolean isNarrow(Level level, BlockPos pos, Direction.Axis along) {
        Direction side = along == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        return !roomAt(level, pos.relative(side)) && !roomAt(level, pos.relative(side.getOpposite()));
    }

    /** Somewhere a soldier could stand: two blocks of air above something solid. */
    private static boolean roomAt(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
