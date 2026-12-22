package com.villagerarmy.patrol;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A patrol route: the points a soldier walks, in order, and how it walks them.
 * <ul>
 *   <li>The <b>points</b> come from recording the commander's own walk (running, sneaking, jumping
 *       and stopping included) or from waypoints marked one by one, or both.</li>
 *   <li>The <b>mode</b> says what happens at the end: start again, turn back, or stay there.</li>
 *   <li>The <b>shift</b> says when the soldier is on duty. Off duty it stands guard at the start.</li>
 * </ul>
 * A route lives on a Patrol Orders item; every soldier given the route keeps its own copy.
 */
public final class PatrolRoute {
    /** The most points a route can hold. */
    public static final int MAX_POINTS = 1024;
    /** Longest name. */
    public static final int MAX_NAME = 32;
    /** Stop length for a new guard post, in seconds, unless changed on the route screen. */
    public static final int DEFAULT_STOP_SECONDS = 5;
    public static final int MAX_STOP_SECONDS = 60;

    /** What a soldier does at the last point. */
    public enum Mode {
        /** Goes back to the first point and starts again. */
        LOOP,
        /** Turns round and walks the route backwards, then forwards again. */
        THERE_AND_BACK,
        /** Walks it once and holds the last point. */
        ONCE;

        public Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public String translationKey() {
            return "route.villagerarmy.mode." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** When soldiers on this route are on duty. */
    public enum Shift {
        ALWAYS, DAY, NIGHT;

        public Shift next() {
            return values()[(ordinal() + 1) % values().length];
        }

        /** Whether it is this shift now in {@code level}. */
        public boolean onDuty(Level level) {
            return switch (this) {
                case ALWAYS -> true;
                case DAY -> level.isDay();
                case NIGHT -> !level.isDay();
            };
        }

        public String translationKey() {
            return "route.villagerarmy.shift." + name().toLowerCase(Locale.ROOT);
        }
    }

    private String name = "";
    @Nullable private ResourceLocation dimension;
    private final List<RoutePoint> points = new ArrayList<>();
    private Mode mode = Mode.LOOP;
    private Shift shift = Shift.ALWAYS;
    private int stopSeconds = DEFAULT_STOP_SECONDS;

    public String name() { return name; }
    public void setName(String name) {
        String clean = name == null ? "" : name.strip();
        this.name = clean.length() > MAX_NAME ? clean.substring(0, MAX_NAME) : clean;
    }

    public Mode mode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }
    public Shift shift() { return shift; }
    public void setShift(Shift shift) { this.shift = shift; }

    /** How long a soldier stands at a guard post marked with the orders. */
    public int stopSeconds() { return stopSeconds; }
    public void setStopSeconds(int seconds) { stopSeconds = Math.max(1, Math.min(MAX_STOP_SECONDS, seconds)); }

    /** The dimension the route was made in, or null for a route with no points yet. */
    @Nullable public ResourceLocation dimension() { return dimension; }

    /** Whether the route is in {@code level}'s dimension. */
    public boolean isIn(Level level) {
        return dimension != null && dimension.equals(level.dimension().location());
    }

    public List<RoutePoint> points() { return Collections.unmodifiableList(points); }
    public int size() { return points.size(); }
    public boolean isEmpty() { return points.isEmpty(); }
    public RoutePoint get(int index) { return points.get(index); }
    public boolean isFull() { return points.size() >= MAX_POINTS; }

    /**
     * Adds a point at the end. A route belongs to one dimension: points from another are refused, as
     * is anything past {@link #MAX_POINTS}. Returns whether it was added.
     */
    public boolean add(Level level, RoutePoint point) {
        if (isFull()) return false;
        ResourceLocation here = level.dimension().location();
        if (dimension != null && !points.isEmpty() && !dimension.equals(here)) return false;
        dimension = here;
        points.add(point);
        return true;
    }

    /** Replaces the last point, to mark a stop or a jump there. */
    public void setLast(RoutePoint point) {
        if (!points.isEmpty()) points.set(points.size() - 1, point);
    }

    /** Takes off the last point. Returns whether there was one. */
    public boolean removeLast() {
        if (points.isEmpty()) return false;
        points.remove(points.size() - 1);
        return true;
    }

    public void clear() {
        points.clear();
        dimension = null;
    }

    /** Total length in blocks, not counting the walk back for a loop. */
    public double length() {
        double total = 0.0D;
        for (int i = 1; i < points.size(); i++) total += points.get(i - 1).distanceTo(points.get(i));
        return total;
    }

    /** Points where soldiers stop to keep watch. */
    public int stops() {
        return (int) points.stream().filter(p -> p.pause() > 0).count();
    }

    /** The point nearest to {@code pos}. */
    public int nearestIndex(Vec3 pos) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < points.size(); i++) {
            double d = points.get(i).distanceToSqr(pos.x, pos.y, pos.z);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    /**
     * Thins out a recorded stretch from {@code from} on: a point in the middle of a straight run, with
     * nothing happening at it and the same gait as its neighbours, adds nothing and is dropped.
     */
    public void simplify(int from) {
        double tolerance = 0.3D;
        double longestSpan = 8.0D;
        int i = Math.max(1, from);
        while (i < points.size() - 1) {
            RoutePoint a = points.get(i - 1);
            RoutePoint b = points.get(i);
            RoutePoint c = points.get(i + 1);
            if (b.plain() && b.gait() == a.gait() && b.gait() == c.gait() && a.distanceTo(c) <= longestSpan
                    && distanceToSegment(b, a, c) <= tolerance) {
                points.remove(i);
            } else {
                i++;
            }
        }
    }

    private static double distanceToSegment(RoutePoint p, RoutePoint a, RoutePoint b) {
        Vec3 ap = p.position().subtract(a.position());
        Vec3 ab = b.position().subtract(a.position());
        double lengthSqr = ab.lengthSqr();
        if (lengthSqr < 1.0E-6D) return ap.length();
        double t = Math.max(0.0D, Math.min(1.0D, ap.dot(ab) / lengthSqr));
        return ap.subtract(ab.scale(t)).length();
    }

    public PatrolRoute copy() {
        PatrolRoute copy = new PatrolRoute();
        copy.load(save());
        return copy;
    }

    // ---------------------------------------------------------------- saving

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        if (dimension != null) tag.putString("Dimension", dimension.toString());
        int[] packed = new int[points.size() * RoutePoint.PACKED_SIZE];
        for (int i = 0; i < points.size(); i++) points.get(i).pack(packed, i * RoutePoint.PACKED_SIZE);
        tag.putIntArray("Points", packed);
        tag.putString("Mode", mode.name());
        tag.putString("Shift", shift.name());
        tag.putInt("StopSeconds", stopSeconds);
        return tag;
    }

    public void load(CompoundTag tag) {
        setName(tag.getString("Name"));
        dimension = tag.contains("Dimension") ? ResourceLocation.tryParse(tag.getString("Dimension")) : null;
        points.clear();
        int[] packed = tag.getIntArray("Points");
        int count = Math.min(MAX_POINTS, packed.length / RoutePoint.PACKED_SIZE);
        for (int i = 0; i < count; i++) points.add(RoutePoint.unpack(packed, i * RoutePoint.PACKED_SIZE));
        mode = parse(Mode.class, tag.getString("Mode"), Mode.LOOP);
        shift = parse(Shift.class, tag.getString("Shift"), Shift.ALWAYS);
        stopSeconds = tag.contains("StopSeconds") ? Math.max(1, Math.min(MAX_STOP_SECONDS, tag.getInt("StopSeconds")))
                : DEFAULT_STOP_SECONDS;
    }

    /** Reads a route from a tag, or null if the tag holds none. */
    @Nullable
    public static PatrolRoute from(@Nullable CompoundTag tag) {
        if (tag == null || !tag.contains("Points")) return null;
        PatrolRoute route = new PatrolRoute();
        route.load(tag);
        return route;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
