package com.villagerarmy.patrol;

import net.minecraft.world.phys.Vec3;

/**
 * One point on a patrol route: where to go, how to get there, and whether to stop.
 *
 * @param x     where, to a sixteenth of a block
 * @param y     where, to a sixteenth of a block
 * @param z     where, to a sixteenth of a block
 * @param flags how the commander moved to this point: {@link #RUN}, {@link #SNEAK}, {@link #JUMP}
 * @param pause ticks to stand here before going on (0 to walk straight past)
 * @param yaw   the way to face while standing here
 */
public record RoutePoint(double x, double y, double z, int flags, int pause, float yaw) {
    /** Ran (sprinted) to this point. */
    public static final int RUN = 1;
    /** Crept (sneaked) to this point. */
    public static final int SNEAK = 2;
    /** Jumped from this point. */
    public static final int JUMP = 4;
    /** Swam to this point. */
    public static final int SWIM = 8;
    /** Longest pause, in ticks: five minutes. */
    public static final int MAX_PAUSE = 20 * 60 * 5;
    /** Every flag there is, for checking saved data. */
    private static final int ALL_FLAGS = RUN | SNEAK | JUMP | SWIM;

    /** A point where nothing special happens. */
    public static RoutePoint at(Vec3 pos, int flags) {
        return new RoutePoint(pos.x, pos.y, pos.z, flags & ALL_FLAGS, 0, 0.0F);
    }

    public Vec3 position() {
        return new Vec3(x, y, z);
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    /** How the soldier moves to this point: the flags without the one-off jump. */
    public int gait() {
        return flags & (RUN | SNEAK | SWIM);
    }

    /** Nothing happens here: no stop, no jump. A soldier can walk past it on the way to the next point. */
    public boolean plain() {
        return pause == 0 && !has(JUMP);
    }

    public RoutePoint withFlags(int flags) {
        return new RoutePoint(x, y, z, flags & ALL_FLAGS, pause, yaw);
    }

    public RoutePoint withPause(int ticks, float yaw) {
        return new RoutePoint(x, y, z, flags, Math.max(0, Math.min(MAX_PAUSE, ticks)), yaw);
    }

    public double distanceTo(RoutePoint other) {
        return Math.sqrt(distanceToSqr(other.x, other.y, other.z));
    }

    public double distanceToSqr(double ox, double oy, double oz) {
        double dx = x - ox;
        double dy = y - oy;
        double dz = z - oz;
        return dx * dx + dy * dy + dz * dz;
    }

    // ---------------------------------------------------------------- packing, six ints per point

    /** Ints each point takes in a saved route. */
    static final int PACKED_SIZE = 6;
    private static final double SCALE = 16.0D;

    void pack(int[] into, int at) {
        into[at] = (int) Math.round(x * SCALE);
        into[at + 1] = (int) Math.round(y * SCALE);
        into[at + 2] = (int) Math.round(z * SCALE);
        into[at + 3] = flags;
        into[at + 4] = pause;
        into[at + 5] = Math.round(yaw * 10.0F);
    }

    static RoutePoint unpack(int[] from, int at) {
        return new RoutePoint(from[at] / SCALE, from[at + 1] / SCALE, from[at + 2] / SCALE,
                from[at + 3] & ALL_FLAGS, Math.max(0, Math.min(MAX_PAUSE, from[at + 4])), from[at + 5] / 10.0F);
    }
}
