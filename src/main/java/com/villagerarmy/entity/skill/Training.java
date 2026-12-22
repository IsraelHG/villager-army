package com.villagerarmy.entity.skill;

import com.villagerarmy.entity.Rank;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * What a soldier is trained in: a first specialty, maybe a second one, and the skills it has
 * learned. Immutable; every change returns a new value. It packs into one number so it can travel
 * with the soldier to every player who sees it: bits 0 to 3 hold the first specialty (plus one, so 0
 * means none), bits 4 to 7 the second, and the bits from 8 up one bit per {@link Skill}.
 *
 * <p>The rules:
 * <ul>
 *   <li>Skill slots come with rank: none for a Private, one for a Private First Class, two from
 *       Specialist up and for commissioned officers, three for warrant officers.</li>
 *   <li>Skills come from the first specialty. From Specialist up a soldier may also take a second
 *       specialty, and learn one skill from it.</li>
 *   <li>A warrant officer was appointed for its trade and keeps its first specialty.</li>
 *   <li>Losing a rank can cost slots: skills from the second specialty go first.</li>
 * </ul>
 */
public record Training(int packed) {
    /** No specialty and no skills. */
    public static final Training NONE = new Training(0);

    /** Why a change to a soldier's training was refused, or {@link #NONE} if it wasn't. */
    public enum Refusal { NONE, NO_SPECIALTY, NO_SLOT, WRONG_SPECIALTY, SECOND_FULL, KNOWN, NOT_KNOWN, RANK_TOO_LOW, WARRANT_LOCKED, SAME }

    /** Puts the three parts together. */
    public static Training of(@Nullable Specialty primary, @Nullable Specialty second, int skillBits) {
        int p = primary == null ? 0 : primary.ordinal() + 1;
        int s = second == null || second == primary ? 0 : second.ordinal() + 1;
        return new Training(p | s << 4 | skillBits << 8);
    }

    /** The first specialty, or null if none has been picked. */
    @Nullable
    public Specialty primary() {
        return Specialty.byId((packed & 0xF) - 1);
    }

    /** The second specialty, or null. */
    @Nullable
    public Specialty second() {
        return Specialty.byId((packed >> 4 & 0xF) - 1);
    }

    /** One bit per learned skill (see {@link Skill#bit()}). */
    public int skillBits() {
        return packed >>> 8;
    }

    /** Whether the soldier has learned this skill. */
    public boolean has(Skill skill) {
        return (skillBits() & skill.bit()) != 0;
    }

    /** Every learned skill, in list order. */
    public List<Skill> skills() {
        List<Skill> skills = new ArrayList<>();
        for (Skill skill : Skill.values()) {
            if (has(skill)) skills.add(skill);
        }
        return skills;
    }

    /** How many skills the soldier has learned. */
    public int skillCount() {
        return Integer.bitCount(skillBits());
    }

    /** How many of its skills come from this specialty. */
    public int skillsIn(@Nullable Specialty specialty) {
        if (specialty == null) return 0;
        int count = 0;
        for (Skill skill : specialty.skills()) {
            if (has(skill)) count++;
        }
        return count;
    }

    // ---------------------------------------------------------------- rules

    /** How many skills a soldier of this rank can hold at once. */
    public static int slots(Rank rank) {
        if (rank.isWarrant()) return 3;
        if (rank.isOfficer()) return 2;
        if (rank == Rank.PRIVATE_E1 || rank == Rank.PRIVATE_E2) return 0;
        return rank == Rank.PRIVATE_FIRST_CLASS ? 1 : 2;
    }

    /** Whether a soldier of this rank may take a second specialty: Specialist and up. */
    public static boolean allowsSecond(Rank rank) {
        return rank.seniority() >= Rank.SPECIALIST.seniority();
    }

    /** How much stronger a skill is in this soldier's hands: warrant officers are masters of theirs. */
    public static float power(Rank rank) {
        return rank.isWarrant() ? 1.0F + 0.15F * rank.payGrade() : 1.0F;
    }

    /** Whether the soldier has a free slot and something it could learn in it. */
    public boolean canLearnMore(Rank rank) {
        if (skillCount() >= slots(rank)) return false;
        if (primary() == null) return true;
        for (Skill skill : Skill.values()) {
            if (whyNotLearn(skill, rank) == Refusal.NONE) return true;
        }
        return false;
    }

    /** Why this soldier can't learn the skill now, or {@link Refusal#NONE} if it can. */
    public Refusal whyNotLearn(Skill skill, Rank rank) {
        if (has(skill)) return Refusal.KNOWN;
        if (primary() == null) return Refusal.NO_SPECIALTY;
        if (skillCount() >= slots(rank)) return Refusal.NO_SLOT;
        if (skill.specialty() == primary()) return Refusal.NONE;
        if (skill.specialty() != second()) return Refusal.WRONG_SPECIALTY;
        return skillsIn(second()) >= 1 ? Refusal.SECOND_FULL : Refusal.NONE;
    }

    /** Learns a skill, if the rules allow it; otherwise returns this unchanged. */
    public Training learn(Skill skill, Rank rank) {
        if (whyNotLearn(skill, rank) != Refusal.NONE) return this;
        return of(primary(), second(), skillBits() | skill.bit());
    }

    /** Forgets a skill, freeing its slot. */
    public Training forget(Skill skill) {
        return of(primary(), second(), skillBits() & ~skill.bit());
    }

    /** Why the first specialty can't become {@code specialty}, or {@link Refusal#NONE}. */
    public Refusal whyNotPrimary(Specialty specialty, Rank rank) {
        if (specialty == primary()) return Refusal.SAME;
        if (rank.isWarrant() && primary() != null) return Refusal.WARRANT_LOCKED;
        return Refusal.NONE;
    }

    /**
     * Makes {@code specialty} the first specialty. The skills of the old one are forgotten; if the
     * new one was the second specialty, the second slot is cleared and its skill is kept.
     */
    public Training withPrimary(Specialty specialty, Rank rank) {
        if (whyNotPrimary(specialty, rank) != Refusal.NONE) return this;
        int bits = skillBits() & ~bitsOf(primary());
        Specialty second = second() == specialty ? null : second();
        return of(specialty, second, bits);
    }

    /** Why the second specialty can't become {@code specialty}, or {@link Refusal#NONE}. */
    public Refusal whyNotSecond(@Nullable Specialty specialty, Rank rank) {
        if (specialty == second()) return Refusal.SAME;
        if (specialty == null) return Refusal.NONE;
        if (primary() == null) return Refusal.NO_SPECIALTY;
        if (specialty == primary()) return Refusal.SAME;
        return allowsSecond(rank) ? Refusal.NONE : Refusal.RANK_TOO_LOW;
    }

    /** Sets or clears the second specialty; the old one's skill is forgotten. */
    public Training withSecond(@Nullable Specialty specialty, Rank rank) {
        if (whyNotSecond(specialty, rank) != Refusal.NONE) return this;
        return of(primary(), specialty, skillBits() & ~bitsOf(second()));
    }

    /**
     * Trims the training to what a soldier of this rank may hold: the second specialty goes if the
     * rank no longer allows one, then skills go until they fit the slots, second specialty first.
     */
    public Training fitTo(Rank rank) {
        Specialty second = allowsSecond(rank) ? second() : null;
        int bits = skillBits();
        if (second == null) bits &= ~bitsOf(second());
        Skill[] skills = Skill.values();
        int slots = slots(rank);
        for (int i = skills.length - 1; i >= 0 && Integer.bitCount(bits) > slots; i--) {
            if (skills[i].specialty() != primary() && (bits & skills[i].bit()) != 0) bits &= ~skills[i].bit();
        }
        for (int i = skills.length - 1; i >= 0 && Integer.bitCount(bits) > slots; i--) {
            bits &= ~skills[i].bit();
        }
        return of(primary(), second, bits);
    }

    private static int bitsOf(@Nullable Specialty specialty) {
        if (specialty == null) return 0;
        int bits = 0;
        for (Skill skill : specialty.skills()) bits |= skill.bit();
        return bits;
    }
}
