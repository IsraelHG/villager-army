package com.villagerarmy.entity.trait;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * What a recruit was born with: a {@link Trait} and a potential from 0 to 31 in each {@link Stat}.
 * Rolled once when the recruit first appears and kept for life, so two soldiers of the same class
 * can still be quite different, and shopping around a village for a good one pays off.
 *
 * <p>Each stat's potential gives a "score" from 0 to 1. A trait adds a quarter to the stat it
 * raises and takes a quarter from the one it lowers. The score then scales a bonus:
 * <table>
 *   <tr><th>Stat</th><th>At score 1</th></tr>
 *   <tr><td>Vitality</td><td>+6 max health, and a quarter more health from every level</td></tr>
 *   <tr><td>Strength</td><td>+2 attack damage</td></tr>
 *   <tr><td>Agility</td><td>+10% speed</td></tr>
 *   <tr><td>Aim</td><td>half the arrow spread</td></tr>
 * </table>
 */
public final class RecruitStats {
    public static final int MAX_POTENTIAL = 31;
    private static final float TRAIT_SHIFT = 0.25F;

    public static final float MAX_HEALTH_BONUS = 6.0F;
    public static final float MAX_ATTACK_BONUS = 2.0F;
    public static final float MAX_SPEED_BONUS = 0.10F;
    public static final float MAX_SPREAD_CUT = 0.5F;

    private final Trait trait;
    private final int[] potential;

    private RecruitStats(Trait trait, int[] potential) {
        this.trait = trait;
        this.potential = potential;
    }

    /** Set stats, in {@link Stat} order: vitality, strength, agility, aim. */
    public static RecruitStats of(Trait trait, int... potential) {
        int[] values = new int[Stat.values().length];
        for (int i = 0; i < values.length && i < potential.length; i++) values[i] = Mth.clamp(potential[i], 0, MAX_POTENTIAL);
        return new RecruitStats(trait, values);
    }

    /** Rolls a random trait and potentials for a new recruit. */
    public static RecruitStats roll(RandomSource random) {
        Trait[] traits = Trait.values();
        int[] potential = new int[Stat.values().length];
        for (int i = 0; i < potential.length; i++) potential[i] = random.nextInt(MAX_POTENTIAL + 1);
        return new RecruitStats(traits[random.nextInt(traits.length)], potential);
    }

    /** The recruit's trait. */
    public Trait trait() {
        return trait;
    }

    /** The potential in one stat, from 0 to 31. */
    public int potential(Stat stat) {
        return potential[stat.ordinal()];
    }

    /** Potential as a 0-1 score, moved up or down by the trait. */
    public float score(Stat stat) {
        float score = potential(stat) / (float) MAX_POTENTIAL;
        if (trait.raised() == stat) score += TRAIT_SHIFT;
        if (trait.lowered() == stat) score -= TRAIT_SHIFT;
        return score;
    }

    /** Extra health from Vitality, in whole half-hearts. */
    public float healthBonus() {
        // Whole half-hearts, so the health bar doesn't show odd fractions.
        return Math.round(score(Stat.VITALITY) * MAX_HEALTH_BONUS * 2.0F) / 2.0F;
    }

    /**
     * How much of the usual health each level adds, from Vitality: 1.25 for a perfect score, 0.75 for
     * the worst, and an eighth more or less with a trait that raises or lowers it.
     */
    public float growthFactor() {
        return 0.75F + 0.5F * score(Stat.VITALITY);
    }

    /** Extra attack damage from Strength. */
    public float attackBonus() {
        return score(Stat.STRENGTH) * MAX_ATTACK_BONUS;
    }

    /** Fraction added to base speed, e.g. 0.05 for 5% faster. */
    public float speedBonus() {
        return score(Stat.AGILITY) * MAX_SPEED_BONUS;
    }

    /** Multiplier for arrow spread: below 1 is more accurate. */
    public float spreadMultiplier() {
        return 1.0F - score(Stat.AIM) * MAX_SPREAD_CUT;
    }

    /**
     * Grades from best to worst, and the lowest potential for each. The top grades are a single
     * potential each, so an S+ (31 of 31) turns up in about one stat in thirty.
     */
    private static final String[] GRADES = {
            "S+", "S", "S-", "A+", "A", "A-", "B+", "B", "B-", "C+", "C", "C-", "D+", "D", "D-", "F+", "F", "F-"};
    private static final int[] GRADE_FLOORS = {
            31, 30, 29, 28, 27, 26, 24, 22, 20, 18, 16, 14, 12, 10, 8, 5, 2, 0};

    /** A grade for a potential, from S+ (the best) down to F- (the worst). */
    public static String grade(int potential) {
        return GRADES[gradeIndex(potential)];
    }

    /** 0 for S+, up to 17 for F-. */
    public static int gradeIndex(int potential) {
        for (int i = 0; i < GRADE_FLOORS.length; i++) {
            if (potential >= GRADE_FLOORS[i]) return i;
        }
        return GRADES.length - 1;
    }

    /** One colour per letter: gold S, green A, aqua B, grey C, red D, dark red F. */
    public static ChatFormatting gradeColor(int potential) {
        return switch (gradeIndex(potential) / 3) {
            case 0 -> ChatFormatting.GOLD;
            case 1 -> ChatFormatting.DARK_GREEN;
            case 2 -> ChatFormatting.DARK_AQUA;
            case 3 -> ChatFormatting.DARK_GRAY;
            case 4 -> ChatFormatting.RED;
            default -> ChatFormatting.DARK_RED;
        };
    }

    /** Sum of all potentials, 0 to 124, for an at-a-glance "how good is this one". */
    public int totalPotential() {
        int total = 0;
        for (int p : potential) total += p;
        return total;
    }

    // ---------------------------------------------------------------- storage and syncing

    /** Packs into one int for the entity's synced data: 5 bits per stat, then the trait. */
    public int pack() {
        int packed = 0;
        for (int i = 0; i < potential.length; i++) packed |= (potential[i] & 31) << (i * 5);
        return packed | trait.ordinal() << (potential.length * 5);
    }

    /** Reads stats packed into one int for syncing to clients. */
    public static RecruitStats unpack(int packed) {
        int[] potential = new int[Stat.values().length];
        for (int i = 0; i < potential.length; i++) potential[i] = (packed >> (i * 5)) & 31;
        return new RecruitStats(Trait.byId(packed >>> (potential.length * 5)), potential);
    }

    /** Writes the stats to a tag. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Trait", trait.name());
        for (Stat stat : Stat.values()) tag.putByte(stat.name(), (byte) potential(stat));
        return tag;
    }

    /** Reads stats written by {@link #save()}. */
    public static RecruitStats load(CompoundTag tag) {
        Trait trait;
        try {
            trait = Trait.valueOf(tag.getString("Trait"));
        } catch (IllegalArgumentException e) {
            trait = Trait.CALM;
        }
        int[] potential = new int[Stat.values().length];
        for (Stat stat : Stat.values()) potential[stat.ordinal()] = Mth.clamp(tag.getByte(stat.name()), 0, MAX_POTENTIAL);
        return new RecruitStats(trait, potential);
    }
}
