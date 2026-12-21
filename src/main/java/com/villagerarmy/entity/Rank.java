package com.villagerarmy.entity;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Army ranks, lowest first: the enlisted ranks from Private (E-1) to Command Sergeant Major (E-9),
 * then the officers from Second Lieutenant (O-1) to Colonel (O-6). New recruits join as Private.
 * A Sergeant or above who earns it can be commissioned as a Second Lieutenant; officers then climb
 * their own ladder.
 * <p>
 * Promotion is slow on purpose. To move up, a soldier needs all of:
 * <ul>
 *   <li><b>merit</b>, earned in battle (kills, damage, critical hits, shielding the commander, the
 *       battle awards) and a little for every day served;</li>
 *   <li><b>time in service</b> since it was hired, and <b>time in grade</b> since its last promotion;</li>
 *   <li><b>a free slot</b>: an army only has room for so many of each rank, scaled to its size (one
 *       sergeant per six soldiers, one Command Sergeant Major for an army of fifty). When the ranks
 *       above are full, a soldier can only get in by clearly outperforming someone who holds one,
 *       who then steps down.</li>
 * </ul>
 * See {@link com.villagerarmy.army.PromotionBoard}.
 * <p>
 * Some pay grades hold two ranks. At E-4, a Specialist is a seasoned soldier while a Corporal is the
 * first noncommissioned officer (NCO) and may lead others. E-8 (Master Sergeant / First Sergeant) and
 * E-9 (Sergeant Major / Command Sergeant Major) split the same way between staff and command roles.
 */
public enum Rank {
    //                         grade  abbr  nco    merit  service  in grade  one per  most
    PRIVATE_E1(               1, "PV1", false,      0,  0,  0,  0, 0),
    PRIVATE_E2(               2, "PV2", false,     40,  1,  1,  0, 0),
    PRIVATE_FIRST_CLASS(      3, "PFC", false,    150,  4,  2,  0, 0),
    SPECIALIST(               4, "SPC", false,    400,  8,  3,  3, 0),
    CORPORAL(                 4, "CPL", true,     800, 12,  3,  4, 0),
    SERGEANT(                 5, "SGT", true,    1500, 18,  4,  6, 0),
    STAFF_SERGEANT(           6, "SSG", true,    2500, 26,  5,  8, 0),
    SERGEANT_FIRST_CLASS(     7, "SFC", true,    4000, 36,  6, 12, 0),
    MASTER_SERGEANT(          8, "MSG", true,    6000, 48,  8, 20, 0),
    FIRST_SERGEANT(           8, "1SG", true,    8500, 60,  8, 25, 0),
    SERGEANT_MAJOR(           9, "SGM", true,   12000, 75, 10, 40, 0),
    COMMAND_SERGEANT_MAJOR(   9, "CSM", true,   16000, 90, 12, 50, 1),
    // Officers. Days in grade for a Second Lieutenant count at the enlisted rank it's commissioned from.
    SECOND_LIEUTENANT(        1, "2LT", false,   3000, 20,  6, 10, 0),
    FIRST_LIEUTENANT(         2, "1LT", false,   6000, 35,  6, 15, 0),
    CAPTAIN(                  3, "CPT", false,  10000, 50,  8, 25, 0),
    MAJOR(                    4, "MAJ", false,  15000, 70, 10, 40, 0),
    LIEUTENANT_COLONEL(       5, "LTC", false,  22000, 90, 12, 60, 0),
    COLONEL(                  6, "COL", false,  30000, 110, 15, 100, 1);

    private final int payGrade;
    private final String abbreviation;
    private final boolean nco;
    private final int merit;
    private final int daysInService;
    private final int daysInGrade;
    private final int soldiersPerSlot;
    private final int maxSlots;

    Rank(int payGrade, String abbreviation, boolean nco, int merit, int daysInService, int daysInGrade,
         int soldiersPerSlot, int maxSlots) {
        this.payGrade = payGrade;
        this.abbreviation = abbreviation;
        this.nco = nco;
        this.merit = merit;
        this.daysInService = daysInService;
        this.daysInGrade = daysInGrade;
        this.soldiersPerSlot = soldiersPerSlot;
        this.maxSlots = maxSlots;
    }

    /** Total merit a soldier needs before it can be promoted to this rank. */
    public int meritRequired() {
        return merit;
    }

    /** In-game days since hiring needed for this rank. */
    public int daysInServiceRequired() {
        return daysInService;
    }

    /** In-game days at the rank below needed before promotion to this one. */
    public int daysInGradeRequired() {
        return daysInGrade;
    }

    /**
     * How many soldiers of an army of {@code armySize} may hold this rank at once. The lower ranks
     * have no limit; the higher ones get scarcer.
     */
    public int slots(int armySize) {
        if (soldiersPerSlot <= 0) return Integer.MAX_VALUE;
        int slots = armySize / soldiersPerSlot;
        return maxSlots > 0 ? Math.min(maxSlots, slots) : slots;
    }

    /** Whether this rank has a limited number of slots. */
    public boolean isLimited() {
        return soldiersPerSlot > 0;
    }

    /** The rank above this one, or null at the top. */
    @Nullable
    public Rank next() {
        // Each ladder ends at its top: there is no step from Command Sergeant Major to the officers.
        if (this == COMMAND_SERGEANT_MAJOR) return null;
        Rank[] values = values();
        return ordinal() + 1 < values.length ? values[ordinal() + 1] : null;
    }

    /** Officers: Second Lieutenant and up. */
    public boolean isOfficer() {
        return ordinal() >= SECOND_LIEUTENANT.ordinal();
    }

    /** Sergeants and above can be commissioned as officers. */
    public boolean canBeCommissioned() {
        return !isOfficer() && ordinal() >= SERGEANT.ordinal();
    }

    /** What this rank works toward, for display: the next rank, or a commission when the enlisted ladder runs out. */
    
    /**
     * The rank shown as the next goal: the next rank in line, or Second Lieutenant for a soldier
     * who can be commissioned instead. Null at the top.
     */
    public Rank displayNext() {
        Rank next = next();
        return next != null ? next : canBeCommissioned() ? SECOND_LIEUTENANT : null;
    }

    /** Extra health for the rank: half a heart per enlisted grade; officers start above the enlisted ranks. */
    public float healthBonus() {
        return isOfficer() ? 8.0F + payGrade : payGrade - 1.0F;
    }

    /** NCOs and officers lead others, and speak up in chat. */
    public boolean isLeader() {
        return nco || isOfficer();
    }

    /** The rank below this one, or null at the bottom. */
    @Nullable
    public Rank previous() {
        // An officer isn't reduced to the enlisted ranks by a step down.
        if (this == SECOND_LIEUTENANT) return null;
        return ordinal() > 0 ? values()[ordinal() - 1] : null;
    }

    /** The enlisted pay grade, 1 to 9 (E-1 to E-9). */
    /**
     * The level within the current rank a soldier needs before it can be promoted to this rank. It
     * climbs one level per rank, up to the top level of 10 from Master Sergeant up.
     */
    public int levelRequired() {
        return Math.min(RecruitEntity.MAX_LEVEL, ordinal() + 2);
    }

    /** How much more XP each level takes at this rank than at Private: half as much again per rank. */
    public double xpFactor() {
        return 1.0D + 0.5D * ordinal();
    }

    /** The pay grade number: 1 to 9 for enlisted ranks and 1 to 6 for officers. */
    public int payGrade() {
        return payGrade;
    }

    /** "E-4" and so on. */
    public String payGradeLabel() {
        return (isOfficer() ? "O-" : "E-") + payGrade;
    }

    /** The short form, such as {@code SGT} or {@code CPT}. */
    public String abbreviation() {
        return abbreviation;
    }

    /** Noncommissioned officers (Corporal and up) can lead other soldiers. */
    public boolean isNco() {
        return nco;
    }

    /** Where a rank stands, for how soldiers talk to each other. */
    public enum Tier {
        /** Privates and Specialists. */
        JUNIOR,
        /** Corporals, Sergeants and Staff Sergeants. */
        NCO,
        /** Sergeant First Class to Command Sergeant Major. */
        SENIOR,
        /** Lieutenants and up. */
        OFFICER
    }

    /** Which group of ranks this belongs to: junior, NCO, senior NCO or officer. */
    public Tier tier() {
        if (ordinal() <= SPECIALIST.ordinal()) return Tier.JUNIOR;
        if (ordinal() <= STAFF_SERGEANT.ordinal()) return Tier.NCO;
        if (!isOfficer()) return Tier.SENIOR;
        return Tier.OFFICER;
    }

    /** How others address a soldier of this rank: "Private", "Sergeant", "First Sergeant" and so on. */
    public net.minecraft.network.chat.Component address() {
        return net.minecraft.network.chat.Component.translatable("rank.villagerarmy.address." + name().toLowerCase(Locale.ROOT));
    }

    /** Lang key for the rank's full name. */
    public String translationKey() {
        return "rank.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }

    /** The rank with this id, or Private (E-1) if the id is unknown. */
    public static Rank byId(int id) {
        Rank[] values = values();
        return id >= 0 && id < values.length ? values[id] : PRIVATE_E1;
    }
}
