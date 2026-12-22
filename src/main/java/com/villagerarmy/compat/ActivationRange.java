package com.villagerarmy.compat;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * Keeps hired soldiers running at full speed next to performance mods with an "entity activation
 * range". Such a mod (ServerCore, for one) slows any mob far from every player down to one update a
 * second, which makes a distant soldier stutter along its route or on its way back to you.
 *
 * <p>ServerCore leaves alone any entity with the {@value #EXCLUDE_TAG} tag, the same kind of tag the
 * {@code /tag} command sets, so soldiers in someone's service carry it, and so do their mounts, since
 * a rider only moves when its horse does. Without such a mod the tag does nothing.
 */
public final class ActivationRange {
    /** The entity tag ServerCore checks before it slows an entity down. */
    public static final String EXCLUDE_TAG = "exclude_ear";

    private ActivationRange() {}

    /** Matches a soldier's tag to whether it's hired. Call it whenever the owner is set or loaded. */
    public static void update(RecruitEntity recruit) {
        if (recruit.level().isClientSide) return;
        setExcluded(recruit, keepsActive(recruit));
    }

    /** Call when a soldier gets on something. Only mobs matter: boats and carts don't steer themselves. */
    public static void onMounted(RecruitEntity recruit, Entity vehicle) {
        if (!recruit.level().isClientSide && vehicle instanceof Mob && keepsActive(recruit)) setExcluded(vehicle, true);
    }

    /** Call when a soldier gets off, so a horse left standing in a field costs no more than any other. */
    public static void onDismounted(RecruitEntity recruit, Entity vehicle) {
        if (!recruit.level().isClientSide && vehicle instanceof Mob && !(vehicle instanceof RecruitEntity)) {
            setExcluded(vehicle, false);
        }
    }

    private static boolean keepsActive(RecruitEntity recruit) {
        return recruit.isHired() && Config.KEEP_SOLDIERS_ACTIVE.get();
    }

    private static void setExcluded(Entity entity, boolean excluded) {
        if (excluded) {
            entity.addTag(EXCLUDE_TAG);
        } else {
            entity.removeTag(EXCLUDE_TAG);
        }
    }
}
