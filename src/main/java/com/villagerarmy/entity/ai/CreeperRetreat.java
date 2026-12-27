package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

/**
 * Backing away from a creeper. On foot a soldier walks backwards, so its shield stays between them; on
 * horseback it turns the horse around and rides off.
 */
final class CreeperRetreat {
    /** Space to keep from a creeper that's about to blow: just out of its blast. */
    static final double BLAST_RANGE = 7.0D;
    /** Squared blocks per tick below which a soldier backing away isn't getting anywhere, and for how long that has to go on. */
    private static final double BARELY_MOVING = 0.05D * 0.05D;
    private static final int STUCK_TICKS = 3;
    /** A horse needs a moment to turn around. */
    private static final int STUCK_TICKS_RIDING = 10;
    /** How far a rider heads off, how fast compared to the horse's walk, and how often it picks a new way. */
    private static final double RIDE_AWAY = 9.0D;
    private static final double RIDE_PACE = 1.6D;
    private static final int REPATH_TICKS = 8;
    /** Ways to go, as turns from straight away, how many blocks along each it looks, and how long it sticks to one. */
    private static final float[] TURNS = {0.0F, 0.6F, -0.6F, 1.2F, -1.2F, 1.7F, -1.7F};
    private static final int LOOK_AHEAD = 4;
    private static final int KEEP_WAY_TICKS = 6;

    private final RecruitEntity recruit;
    private int repathTimer;
    /** Where it was at the last step and when, and for how many steps it has hardly moved. */
    private Vec3 lastPos = Vec3.ZERO;
    private int lastStep = -100;
    private int stillTicks;
    private Vec3 way = Vec3.ZERO;
    private int wayTicks;

    CreeperRetreat(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Whether it's hissing, or was lit with flint and steel. */
    static boolean isLit(Creeper creeper) {
        return creeper.isAlive() && (creeper.getSwellDir() > 0 || creeper.isIgnited());
    }

    /** Whether it's trying to get away but something, like a wall, is in the way. */
    boolean isStuck() {
        return recruit.tickCount - lastStep <= 1 && stillTicks >= (recruit.isPassenger() ? STUCK_TICKS_RIDING : STUCK_TICKS);
    }

    private Vec3 awayFrom(Creeper creeper) {
        Vec3 away = recruit.position().subtract(creeper.position()).multiply(1.0D, 0.0D, 1.0D);
        return away.lengthSqr() < 1.0E-4D ? Vec3.directionFromRotation(0.0F, recruit.getYRot() + 180.0F) : away.normalize();
    }

    /** The direction that ends up farthest from the creeper within a few steps: straight back, or along the wall behind it. */
    private Vec3 pickWay(Creeper creeper, RecruitMoveControl move) {
        Vec3 away = awayFrom(creeper);
        Vec3 best = away;
        double farthest = 0.0D;
        for (float turn : TURNS) {
            Vec3 direction = away.yRot(turn);
            int room = 0;
            while (room < LOOK_AHEAD && move.isSafe(direction.scale(room + 1.0D)) && recruit.level().noCollision(recruit,
                    recruit.getBoundingBox().move(direction.scale(room + 1.0D)).move(0.0D, recruit.getStepHeight(), 0.0D))) {
                room++;
            }
            double distance = recruit.position().add(direction.scale(room)).distanceTo(creeper.position());
            // Only turn for a real gain.
            if (distance > farthest + 0.3D) {
                farthest = distance;
                best = direction;
            }
        }
        return best;
    }

    private void trackMovement() {
        Vec3 pos = recruit.getRootVehicle().position();
        boolean still = recruit.tickCount - lastStep <= 1 && pos.subtract(lastPos).horizontalDistanceSqr() < BARELY_MOVING;
        stillTicks = still ? stillTicks + 1 : 0;
        lastPos = pos;
        lastStep = recruit.tickCount;
    }

    /** Gets away from the creeper for this tick, at {@code speed} if it's on foot. */
    void step(Creeper creeper, double speed) {
        trackMovement();
        if (recruit.getMoveControl() instanceof RecruitMoveControl move) {
            recruit.getNavigation().stop();
            // Eyes and shield stay on it.
            recruit.lookAt(creeper, 30.0F, 30.0F);
            recruit.setYBodyRot(recruit.getYRot());
            if (--wayTicks <= 0 || stillTicks > 0) {
                way = pickWay(creeper, move);
                wayTicks = KEEP_WAY_TICKS;
            }
            move.walk(way, speed);
            return;
        }
        if (--repathTimer > 0 && !recruit.getNavigation().isDone()) return;
        repathTimer = REPATH_TICKS;
        Vec3 away = awayFrom(creeper);
        for (float turn : TURNS) {
            Vec3 spot = recruit.position().add(away.yRot(turn).scale(RIDE_AWAY));
            if (recruit.getNavigation().moveTo(spot.x, spot.y, spot.z, RIDE_PACE)) return;
        }
    }
}
