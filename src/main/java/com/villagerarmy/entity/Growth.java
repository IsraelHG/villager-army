package com.villagerarmy.entity;

import com.villagerarmy.Config;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.entity.trait.RecruitStats;

/**
 * How soldiers get stronger. Levels and ranks do different jobs:
 *
 * <ul>
 *   <li><b>Levels</b> are experience. They count for life, there is no last one, and each adds some
 *       health: more for a soldier with good Vitality.</li>
 *   <li><b>Ranks</b> are strength. Each adds damage, a firmer stand, and a share of the soldier's
 *       health and of the armor it wears, so a promotion means more to a well-equipped veteran than
 *       to a recruit. On top of that, every class gets better at its own trade (see {@link ClassBonus}).</li>
 * </ul>
 *
 * Every level takes more XP than the one before, which is what keeps endless levels in check.
 */
public final class Growth {
    /** Up to this much health, healing works as it does for a player. */
    public static final float NORMAL_HEALTH = 40.0F;

    private Growth() {}

    // ---------------------------------------------------------------- levels

    /** XP from {@code level} to the next: 20 at level 1, 191 at level 10, 2,911 at level 50. */
    public static long xpNeeded(int level) {
        long done = Math.max(0, level - 1);
        return 20L + 10L * done + done * done;
    }

    /** All the XP it takes to reach {@code level} from nothing: the sum of {@link #xpNeeded} below it. */
    public static long xpFor(int level) {
        long done = Math.max(0, level - 1);
        return 20L * done + 5L * done * (done - 1) + (done - 1) * done * (2 * done - 1) / 6;
    }

    /** The level a soldier with this much XP is at, counting up from one it's known to have reached. */
    public static int levelFor(long xp, int from) {
        int level = Math.max(1, from);
        while (xp >= xpFor(level + 1)) level++;
        return level;
    }

    /** Health each level adds, for a soldier with these stats. */
    public static double healthPerLevel(RecruitStats stats) {
        return Config.HEALTH_PER_LEVEL.get() * stats.growthFactor();
    }

    // ---------------------------------------------------------------- ranks

    /** The share of its health a rank adds, 0.2 for 20%. */
    public static double rankHealth(Rank rank) {
        return rank.steps() * Config.RANK_HEALTH_PERCENT.get() / 100.0D;
    }

    /** Damage a rank adds to every hit and every arrow. */
    public static double rankDamage(Rank rank) {
        return rank.steps() * Config.RANK_DAMAGE.get();
    }

    /** The share of its armor a rank adds: nothing for a soldier that wears none. */
    public static double rankArmor(Rank rank) {
        return rank.steps() * Config.RANK_ARMOR_PERCENT.get() / 100.0D;
    }

    /** How much less a soldier of this rank is pushed around by hits, 0.1 for 10%. */
    public static double rankKnockbackResistance(Rank rank) {
        return rank.steps() * Config.RANK_KNOCKBACK_PERCENT.get() / 100.0D;
    }

    /** What a class's own bonus comes to at a rank, in the units of its class file. */
    public static double classBonus(RecruitClass recruitClass, ClassBonus bonus, Rank rank) {
        return Config.CLASS_BONUSES.get() ? rank.steps() * recruitClass.rankBonuses().getOrDefault(bonus, 0.0D) : 0.0D;
    }

    // ---------------------------------------------------------------- healing

    /**
     * How much more healing does for a soldier with a lot of health. Food, bandages and potions heal a
     * fixed amount, made for someone with ten hearts; past {@link #NORMAL_HEALTH} they heal the same
     * share of a soldier's health however much it has.
     */
    public static float healingFactor(float maxHealth) {
        return Math.max(1.0F, maxHealth / NORMAL_HEALTH);
    }
}
