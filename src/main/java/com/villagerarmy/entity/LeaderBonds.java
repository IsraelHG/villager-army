package com.villagerarmy.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How long a soldier has served under each of its leaders. Soldiers who stay with one leader fight
 * better beside it: every {@link #DAYS_PER_STEP} days add a step, up to {@link #MAX_STEPS} (what a step
 * is worth is up to {@link com.villagerarmy.army.RankAbilities#bond}). Time with an old leader isn't
 * lost, so a soldier that helps out elsewhere for a while picks up where it left off.
 */
public final class LeaderBonds {
    public static final int DAYS_PER_STEP = 2;
    public static final int MAX_STEPS = 5;
    /** Leaders remembered; past this the one it served least is forgotten. */
    static final int REMEMBERED = 8;

    private final Map<UUID, Long> served = new HashMap<>();

    /** Counts time spent under a leader. */
    public void serve(UUID leader, long ticks) {
        if (ticks <= 0) return;
        served.merge(leader, ticks, Long::sum);
        if (served.size() <= REMEMBERED) return;
        UUID least = null;
        for (Map.Entry<UUID, Long> entry : served.entrySet()) {
            if (!entry.getKey().equals(leader) && (least == null || entry.getValue() < served.get(least))) least = entry.getKey();
        }
        served.remove(least);
    }

    /** Whole days (24,000 game ticks each) served under this leader. */
    public int days(UUID leader) {
        return (int) Math.min(Integer.MAX_VALUE, served.getOrDefault(leader, 0L) / ServiceRecord.DAY_TICKS);
    }

    /** How strong the bond with this leader is, from 0 to {@link #MAX_STEPS}. */
    public int steps(UUID leader) {
        return Math.min(MAX_STEPS, days(leader) / DAYS_PER_STEP);
    }

    /** Writes the bonds to a list. */
    public ListTag save() {
        ListTag list = new ListTag();
        served.forEach((leader, ticks) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Leader", leader);
            entry.putLong("Ticks", ticks);
            list.add(entry);
        });
        return list;
    }

    /** Reads the bonds from the soldier's tag. */
    public void load(CompoundTag tag, String key) {
        served.clear();
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            served.put(entry.getUUID("Leader"), entry.getLong("Ticks"));
        }
    }
}
