package com.villagerarmy.entity;

import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is under whose protection right now, so a whole army leaves someone alone that only a few of
 * its soldiers are guarding. The guards keep their entry fresh; without them it runs out by itself,
 * which is why nothing here needs saving.
 */
final class Wards {
    /** Ticks an entry lasts after a guard last renewed it. */
    private static final long KEEP_TICKS = 60L;
    /** Guards of the same creature don't repeat each other's news within this time. */
    private static final long NEWS_TICKS = 200L;

    private record Key(UUID owner, UUID ward) {}

    private static final Map<Key, Long> UNTIL = new ConcurrentHashMap<>();
    private static final Map<Key, Long> TOLD = new ConcurrentHashMap<>();

    private Wards() {}

    /** Keeps {@code ward} under the protection of {@code owner}'s army for a few seconds more. */
    static void keep(UUID owner, UUID ward, long now) {
        if (UNTIL.size() > 64) UNTIL.values().removeIf(until -> !isCurrent(until, now, KEEP_TICKS));
        UNTIL.put(new Key(owner, ward), now + KEEP_TICKS);
    }

    static boolean isWardOf(@Nullable UUID owner, Entity entity) {
        if (owner == null || UNTIL.isEmpty()) return false;
        Long until = UNTIL.get(new Key(owner, entity.getUUID()));
        return until != null && isCurrent(until, entity.level().getGameTime(), KEEP_TICKS);
    }

    /** True for the first guard with something to say about its ward. The rest keep quiet. */
    static boolean mayTell(UUID owner, UUID ward, long now) {
        TOLD.values().removeIf(until -> !isCurrent(until, now, NEWS_TICKS));
        return TOLD.putIfAbsent(new Key(owner, ward), now + NEWS_TICKS) == null;
    }

    /** An end time too far ahead is left over from another world with a later clock. */
    private static boolean isCurrent(long until, long now, long length) {
        return until >= now && until <= now + length;
    }
}
