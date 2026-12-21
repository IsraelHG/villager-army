package com.villagerarmy.entity.order;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Arrangements for a group of recruits around a point. Offsets are computed facing north (-Z)
 * and then rotated to the commander's facing, so "forward" is always away from the player.
 */
public enum Formation {
    /** Loose cluster: everyone near the point. */
    NONE,
    /** One rank, side by side. */
    LINE,
    /** Two abreast, one pair behind another. */
    COLUMN,
    /** A filled square. */
    SQUARE,
    /** A V pointing forward. */
    WEDGE,
    /** A ring facing outward. */
    CIRCLE;

    public static final double SPACING = 2.0D;

    /** The formation with this id, or no formation if the id is unknown. */
    public static Formation byId(int id) {
        Formation[] values = values();
        return id >= 0 && id < values.length ? values[id] : NONE;
    }

    /** Lang key for the formation's name. */
    public String translationKey() {
        return "formation.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }

    /**
     * Horizontal offsets for {@code count} recruits, rotated by {@code yawDegrees}
     * (Minecraft yaw: 0 = south, 90 = west, 180 = north).
     */
    public List<Vec3> offsets(int count, float yawDegrees) {
        List<Vec3> rotated = new ArrayList<>(count);
        for (Vec3 v : localOffsets(count)) rotated.add(rotate(v, yawDegrees));
        return rotated;
    }

    /**
     * The offsets before turning them to the commander's facing: local x is to the commander's right,
     * local z is behind, so the smallest z is the front rank.
     */
    public List<Vec3> localOffsets(int count) {
        List<Vec3> local = new ArrayList<>(count);
        switch (this) {
            case LINE -> {
                for (int i = 0; i < count; i++) local.add(new Vec3((i - (count - 1) / 2.0D) * SPACING, 0, 0));
            }
            case COLUMN -> {
                for (int i = 0; i < count; i++) {
                    double x = (i % 2 == 0 ? -0.5D : 0.5D) * SPACING;
                    local.add(new Vec3(count == 1 ? 0 : x, 0, (i / 2) * SPACING));
                }
            }
            case SQUARE -> {
                int side = (int) Math.ceil(Math.sqrt(count));
                for (int i = 0; i < count; i++) {
                    int row = i / side;
                    int col = i % side;
                    local.add(new Vec3((col - (side - 1) / 2.0D) * SPACING, 0, (row - (side - 1) / 2.0D) * SPACING));
                }
            }
            case WEDGE -> {
                local.add(Vec3.ZERO);
                for (int i = 1; i < count; i++) {
                    int rank = (i + 1) / 2;
                    double side = i % 2 == 1 ? -1 : 1;
                    local.add(new Vec3(side * rank * SPACING * 0.75D, 0, rank * SPACING));
                }
            }
            case CIRCLE -> {
                if (count == 1) {
                    local.add(Vec3.ZERO);
                } else {
                    double radius = Math.max(SPACING, count * SPACING / (2 * Math.PI));
                    for (int i = 0; i < count; i++) {
                        double angle = 2 * Math.PI * i / count;
                        local.add(new Vec3(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
                    }
                }
            }
            default -> {
                // Spiral rings of 8 around the point.
                for (int i = 0; i < count; i++) {
                    if (i == 0) {
                        local.add(Vec3.ZERO);
                        continue;
                    }
                    int ring = 1 + (i - 1) / 8;
                    double angle = ((i - 1) % 8) * Math.PI / 4.0D;
                    local.add(new Vec3(Math.cos(angle) * ring * SPACING * 0.75D, 0, Math.sin(angle) * ring * SPACING * 0.75D));
                }
            }
        }
        return local;
    }

    /**
     * Turns a local offset to a facing. Minecraft's forward vector for a yaw is (-sin, cos) and its
     * right vector is (-cos, -sin).
     */
    public static Vec3 rotate(Vec3 local, float yawDegrees) {
        double rad = Math.toRadians(yawDegrees);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new Vec3(-cos * local.x + sin * local.z, 0, -sin * local.x - cos * local.z);
    }

    /**
     * Slot numbers from the front of the formation to the back: front rank first, and within a rank
     * the middle first.
     */
    public List<Integer> frontToBack(int count) {
        List<Vec3> local = localOffsets(count);
        List<Integer> order = new ArrayList<>(count);
        for (int i = 0; i < count; i++) order.add(i);
        order.sort(Comparator.<Integer>comparingDouble(i -> Math.round(local.get(i).z * 100.0D) / 100.0D)
                .thenComparingDouble(i -> Math.abs(local.get(i).x)));
        return order;
    }
}
