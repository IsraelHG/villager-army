package com.villagerarmy.entity;

import com.villagerarmy.army.Achievement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.EnumMap;
import java.util.Map;

/**
 * A soldier's service record: what promotion boards look at.
 * <ul>
 *   <li><b>Merit</b> builds up over a whole career and never goes down. A soldier with clearly more of it can
 *       take the rank of one above it.</li>
 *   <li><b>Form</b> is merit earned lately. It fades by a tenth every in-game day, so it shows how
 *       well a soldier is doing now. A promotion needs a little of it, but it doesn't decide who's better.</li>
 *   <li>When it was hired and when it got its current rank, for time in service and time in grade.
 *       These count in-game days, the same days as the day counter: a night slept through counts.</li>
 *   <li>Lifetime totals of every {@link Achievement}: battles, kills, damage, awards and so on.</li>
 *   <li>Time spent leading a unit, its last demotion, and soldiers lost under its command lately.</li>
 * </ul>
 */
public class ServiceRecord {
    public static final long DAY_TICKS = 24000L;
    /** Share of form kept from one day to the next. */
    private static final float FORM_KEPT_PER_DAY = 0.9F;

    private int merit;
    private float form;
    private static final long UNKNOWN = Long.MIN_VALUE;

    private long hiredAt = UNKNOWN;
    private long rankSince = UNKNOWN;
    /** The last in-game day the daily merit and form fading were applied. */
    private long lastDay = UNKNOWN;
    private final Map<Achievement, Float> totals = new EnumMap<>(Achievement.class);
    /** Game ticks spent leading a unit (or as its senior NCO), for leadership promotions. */
    private long leadTicks;
    /** When it was last demoted, on the service clock. */
    private long demotedAt = UNKNOWN;
    /** When soldiers under it fell lately, on the service clock, oldest first. */
    private final java.util.ArrayDeque<Long> losses = new java.util.ArrayDeque<>();
    /** Losses remembered at most; older ones no longer matter. */
    private static final int LOSSES_KEPT = 16;

    /** Merit earned over the whole career. */
    public int merit() { return merit; }
    /** Merit earned lately, fading every day. */
    public float form() { return form; }
    /** Lifetime points of one achievement. */
    public float total(Achievement achievement) {
        return totals.getOrDefault(achievement, 0.0F);
    }

    /** How many battles the soldier has fought in. */
    public int battles() {
        return Math.round(total(Achievement.FOUGHT));
    }

    /** Battle awards won: most kills, most damage, most crits and bodyguard. */
    public int awards() {
        float awards = 0.0F;
        for (Achievement achievement : Achievement.values()) {
            if (achievement.kind() == Achievement.Kind.AWARD) awards += total(achievement);
        }
        return Math.round(awards);
    }

    /** Dangerous enemies killed. */
    public int dangerousKills() {
        return Math.round(total(Achievement.DANGEROUS_FOE));
    }

    /** Counts time spent leading a unit. */
    public void addLeadTicks(long ticks) {
        if (ticks > 0) leadTicks += ticks;
    }

    /** Whole days (24,000 game ticks each) spent leading a unit. */
    public int daysLeading() {
        return (int) Math.min(Integer.MAX_VALUE, leadTicks / DAY_TICKS);
    }

    /** Remembers a demotion, which holds up the next promotion for a while. */
    public void onDemoted(long now) {
        demotedAt = now;
    }

    /** Whole days since its last demotion, or -1 if it was never demoted. */
    public int daysSinceDemotion(long now) {
        return demotedAt == UNKNOWN ? -1 : daysSince(demotedAt, now);
    }

    /** Remembers that a soldier under its command fell. */
    public void onLoss(long now) {
        losses.addLast(now);
        while (losses.size() > LOSSES_KEPT) losses.removeFirst();
    }

    /** Soldiers under its command who fell in the last {@code days} days. */
    public int lossesWithin(long now, int days) {
        int count = 0;
        for (long when : losses) {
            if (when <= now && now - when < days * DAY_TICKS) count++;
        }
        return count;
    }

    /** Adds merit, and the same amount of form. */
    public void addMerit(int amount) {
        if (amount <= 0) return;
        merit += amount;
        form += amount;
    }

    /** Adds to an achievement's lifetime total, without merit (battles hand out merit as a whole). */
    public void addTotal(Achievement achievement, float points) {
        if (points > 0.0F) totals.merge(achievement, points, Float::sum);
    }

    /** Credits an achievement earned outside of battle: the total, and merit by its weight. */
    public void credit(Achievement achievement, float points) {
        addTotal(achievement, points);
        addMerit(Math.round(achievement.merit(points)));
    }

    /** Sets merit directly, for recruits that join with a rank already (village squads, commands). */
    public void setMerit(int merit) {
        this.merit = Math.max(0, merit);
    }

    /**
     * The in-game calendar that service time is measured on: the overworld's time of day, which
     * moves on a whole night when everyone sleeps.
     */
    public static long clock(Level level) {
        if (level instanceof ServerLevel server) return server.getServer().overworld().getDayTime();
        return level.getDayTime();
    }

    /** Starts the record on the day the soldier is hired. */
    public void onHired(long now) {
        hiredAt = now;
        rankSince = now;
        lastDay = Math.floorDiv(now, DAY_TICKS);
    }

    /** Soldiers hired before service records existed start counting from now. */
    public void startIfUnknown(long now) {
        if (hiredAt == UNKNOWN) onHired(now);
    }

    /** Starts time in grade again on a promotion or demotion. */
    public void onRankChanged(long now) {
        rankSince = now;
    }

    /** Days since hiring, by the day counter: hired on day 4, on day 7 that's 3 days. */
    public int daysInService(long now) {
        return daysSince(hiredAt, now);
    }

    /** Whole in-game days at the current rank. */
    public int daysInGrade(long now) {
        return daysSince(rankSince, now);
    }

    private static int daysSince(long since, long now) {
        if (since == UNKNOWN) return 0;
        return (int) Math.max(0L, Math.floorDiv(now, DAY_TICKS) - Math.floorDiv(since, DAY_TICKS));
    }

    /**
     * Brings the daily parts up to date: merit for each day served since the last check, and form
     * fading. Safe to call often.
     */
    public void catchUpDays(long now) {
        long today = Math.floorDiv(now, DAY_TICKS);
        if (lastDay == UNKNOWN) lastDay = today;
        long days = today - lastDay;
        if (days < 0) lastDay = today; // the clock was set back with /time set
        if (days <= 0) return;
        lastDay = today;
        int counted = (int) Math.min(days, 365L);
        merit += Math.round(counted * Achievement.DAY_SERVED.weight());
        form = (float) (form * Math.pow(FORM_KEPT_PER_DAY, counted));
    }

    /** Writes the record to a tag. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Merit", merit);
        tag.putFloat("Form", form);
        tag.putLong("HiredAt", hiredAt);
        tag.putLong("RankSince", rankSince);
        tag.putLong("LastDay", lastDay);
        CompoundTag deeds = new CompoundTag();
        totals.forEach((achievement, total) -> deeds.putFloat(achievement.id(), total));
        tag.put("Achievements", deeds);
        tag.putLong("LeadTicks", leadTicks);
        if (demotedAt != UNKNOWN) tag.putLong("DemotedAt", demotedAt);
        tag.putLongArray("Losses", losses.stream().mapToLong(Long::longValue).toArray());
        return tag;
    }

    /** Loads a record written by {@link #save()}. */
    public void load(CompoundTag tag) {
        merit = tag.getInt("Merit");
        form = tag.getFloat("Form");
        hiredAt = tag.contains("HiredAt") ? tag.getLong("HiredAt") : UNKNOWN;
        rankSince = tag.contains("RankSince") ? tag.getLong("RankSince") : UNKNOWN;
        lastDay = tag.contains("LastDay") ? tag.getLong("LastDay") : UNKNOWN;
        totals.clear();
        CompoundTag deeds = tag.getCompound("Achievements");
        for (String id : deeds.getAllKeys()) {
            Achievement achievement = Achievement.byId(id);
            if (achievement != null) totals.put(achievement, deeds.getFloat(id));
        }
        leadTicks = tag.getLong("LeadTicks");
        demotedAt = tag.contains("DemotedAt") ? tag.getLong("DemotedAt") : UNKNOWN;
        losses.clear();
        for (long when : tag.getLongArray("Losses")) losses.addLast(when);
    }
}
