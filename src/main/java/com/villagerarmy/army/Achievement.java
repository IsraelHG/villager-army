package com.villagerarmy.army;

import com.villagerarmy.Config;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Everything a soldier can earn merit for, and how much each is worth.
 *
 * <p>Every achievement has a <b>weight</b>: merit per point. A point is usually one occurrence (one
 * kill, one critical hit), but some count an amount instead (damage counts each point of damage dealt).
 * Some also have a <b>cap</b>, the most merit they can give in one battle, so one lucky fight can't
 * carry a whole career. Server owners can change any weight in the config without touching the code.
 *
 * <p>There are three kinds:
 * <ul>
 *   <li>{@link Kind#DEED}: something done in battle. Points add up during the battle and are turned
 *       into merit when it ends (see {@link BattleTracker}).</li>
 *   <li>{@link Kind#AWARD}: given at the end of a battle to the one soldier with the most points in
 *       another achievement, as long as it reaches a minimum and nobody ties.</li>
 *   <li>{@link Kind#SERVICE}: earned outside of battle, credited straight to the service record.</li>
 * </ul>
 *
 * <h2>Adding an achievement</h2>
 * <ol>
 *   <li>Add a constant here with an id, kind, weight and cap (awards also name what they rank by).</li>
 *   <li>Where it happens, call {@link BattleTracker#record} for a deed, or
 *       {@link com.villagerarmy.entity.ServiceRecord#credit} for a service achievement. Awards need no code.</li>
 *   <li>Add its name to the lang file as {@code achievement.villagerarmy.<id>}, and for an award a
 *       battle report line as {@code report.villagerarmy.award.<id>}.</li>
 * </ol>
 * It then shows in the service record, the battle report and the config by itself.
 */
public enum Achievement {
    // ------------------------------------------------------------ deeds, done in battle
    /** Took part in a battle. */
    FOUGHT("fought", Kind.DEED, 1.0F, 0),
    /** The battle lasted a minute or more. */
    LONG_BATTLE("long_battle", Kind.DEED, 2.0F, 0),
    /** Each point of damage dealt to an enemy (one merit per 20). */
    DAMAGE("damage", Kind.DEED, 0.05F, 15),
    /** Each enemy killed. */
    KILL("kill", Kind.DEED, 1.0F, 0),
    /** The strength of what it killed: one point per 20 max health of each enemy. A zombie is 1, a ravager 5. */
    STRONG_FOE("strong_foe", Kind.DEED, 1.0F, 0),
    /** Each critical hit. */
    CRIT("crit", Kind.DEED, 0.5F, 8),
    /** Each attack on itself stopped with a shield. */
    BLOCK("block", Kind.DEED, 0.25F, 3),
    /** Blocked an arrow aimed at its commander, or took it for them. */
    SHIELDED_COMMANDER("shielded_commander", Kind.DEED, 4.0F, 12),
    /** Killed something that was attacking its commander. */
    DEFENDED_COMMANDER("defended_commander", Kind.DEED, 3.0F, 9),
    /** Killed something that was attacking another soldier of the same army. */
    COVERED_COMRADE("covered_comrade", Kind.DEED, 1.0F, 4),
    /** Came through the battle alive with a quarter of its health or less. */
    HELD_ON("held_on", Kind.DEED, 2.0F, 0),
    /** Killed a dangerous enemy: a ravager, evoker, witch, boss or anything with 80 or more health. */
    DANGEROUS_FOE("dangerous_foe", Kind.DEED, 5.0F, 0),
    /** Got a wounded comrade back on its feet. */
    SAVED_COMRADE("saved_comrade", Kind.DEED, 4.0F, 12),

    // ------------------------------------------------------------ awards, the best in a battle
    MOST_DAMAGE("most_damage", Kind.AWARD, 5.0F, 0, DAMAGE, 10.0F, false),
    MOST_KILLS("most_kills", Kind.AWARD, 5.0F, 0, KILL, 2.0F, false),
    MOST_CRITS("most_crits", Kind.AWARD, 3.0F, 0, CRIT, 2.0F, false),
    /** Most arrows stopped for the commander. Given even to a soldier who fought alone. */
    BODYGUARD("bodyguard", Kind.AWARD, 5.0F, 0, SHIELDED_COMMANDER, 1.0F, true),

    // ------------------------------------------------------------ service, outside battle
    /** Each full in-game day in service. */
    DAY_SERVED("day_served", Kind.SERVICE, 2.0F, 0);

    public enum Kind { DEED, AWARD, SERVICE }

    private final String id;
    private final Kind kind;
    private final float defaultWeight;
    private final int cap;
    @Nullable
    private final Achievement rankedBy;
    private final float minimum;
    private final boolean solo;

    Achievement(String id, Kind kind, float weight, int cap) {
        this(id, kind, weight, cap, null, 0.0F, false);
    }

    Achievement(String id, Kind kind, float weight, int cap, @Nullable Achievement rankedBy, float minimum, boolean solo) {
        this.id = id;
        this.kind = kind;
        this.defaultWeight = weight;
        this.cap = cap;
        this.rankedBy = rankedBy;
        this.minimum = minimum;
        this.solo = solo;
    }

    /** The id used in saves and in the {@code achievementWeights} config option. */
    public String id() { return id; }
    /** Whether this is a deed done in battle, an award or a service milestone. */
    public Kind kind() { return kind; }
    /** Merit this achievement is worth when the config doesn't change it. */
    public float defaultWeight() { return defaultWeight; }
    /** Most merit it gives in one battle, or 0 for no limit. */
    public int cap() { return cap; }
    /** For an award: the achievement whose points decide who gets it. */
    @Nullable
    public Achievement rankedBy() { return rankedBy; }
    /** For an award: the points needed to get it at all. */
    public float minimum() { return minimum; }
    /** For an award: whether a soldier who fought alone can get it. */
    public boolean soloAllowed() { return solo; }

    /** Lang key for this achievement's name. */
    public String translationKey() {
        return "achievement.villagerarmy." + id;
    }

    /** Merit per point, from the config if the server changed it. */
    public float weight() {
        Float custom = overrides().get(this);
        return custom != null ? custom : defaultWeight;
    }

    /** Merit for some points of this achievement, within its cap. */
    public float merit(float points) {
        float merit = Math.max(0.0F, points) * weight();
        return cap > 0 ? Math.min(cap, merit) : merit;
    }

    /** Total merit for one battle's points. */
    public static int meritFor(Map<Achievement, Float> points) {
        float total = 0.0F;
        for (Map.Entry<Achievement, Float> entry : points.entrySet()) {
            total += entry.getKey().merit(entry.getValue());
        }
        return Math.round(total);
    }

    /** The achievement with this id, or null if there is none. */
    @Nullable
    public static Achievement byId(String id) {
        for (Achievement achievement : values()) {
            if (achievement.id.equals(id)) return achievement;
        }
        return null;
    }

    // ------------------------------------------------------------ config

    /** The config's default list: every achievement as {@code id=weight}. */
    public static List<String> defaultWeights() {
        List<String> list = new ArrayList<>();
        for (Achievement achievement : values()) {
            list.add(achievement.id + "=" + trim(achievement.defaultWeight));
        }
        return list;
    }

    private static String trim(float value) {
        String text = String.format(Locale.ROOT, "%.3f", value);
        return text.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** Whether a config entry reads as {@code id=weight} for a known achievement. */
    public static boolean isValidEntry(Object entry) {
        return entry instanceof String text && parse(text) != null;
    }

    @Nullable
    private static Map.Entry<Achievement, Float> parse(String text) {
        int eq = text.indexOf('=');
        if (eq <= 0) return null;
        Achievement achievement = byId(text.substring(0, eq).trim().toLowerCase(Locale.ROOT));
        if (achievement == null) return null;
        try {
            float weight = Float.parseFloat(text.substring(eq + 1).trim());
            return weight >= 0.0F && weight <= 1000.0F ? Map.entry(achievement, weight) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<? extends String> parsedFrom;
    private static Map<Achievement, Float> parsed = new EnumMap<>(Achievement.class);

    private static synchronized Map<Achievement, Float> overrides() {
        List<? extends String> list;
        try {
            list = Config.ACHIEVEMENT_WEIGHTS.get();
        } catch (IllegalStateException notLoaded) {
            return Map.of();
        }
        if (list != parsedFrom) {
            Map<Achievement, Float> map = new EnumMap<>(Achievement.class);
            for (String text : list) {
                Map.Entry<Achievement, Float> entry = parse(text);
                if (entry != null) map.put(entry.getKey(), entry.getValue());
            }
            parsed = map;
            parsedFrom = list;
        }
        return parsed;
    }
}
