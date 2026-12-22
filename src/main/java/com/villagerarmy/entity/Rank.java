package com.villagerarmy.entity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Army ranks on three ladders:
 * <ul>
 *   <li><b>Enlisted</b>, from Private (E-1) to Command Sergeant Major (E-9). New recruits join as
 *       Private.</li>
 *   <li><b>Warrant officers</b>, from Warrant Officer 1 (W-1) to Chief Warrant Officer 5 (W-5): masters of
 *       one specialty who don't lead units. A Sergeant or above with two skills in its first specialty
 *       can be appointed.</li>
 *   <li><b>Commissioned officers</b>, from Second Lieutenant (O-1) to General (O-10). A Sergeant or above
 *       who earns it can be commissioned. The four General ranks are rare and need a large army.</li>
 * </ul>
 * Ranks are saved by their position in this list, so new ranks only ever go on the end. Comparisons
 * between ranks use {@link #seniority()}: enlisted, then warrant officers, then commissioned officers.
 * <p>
 * Promotion is slow on purpose. To move up, a soldier needs all of:
 * <ul>
 *   <li><b>merit</b>, earned in battle (kills, damage, critical hits, shielding the commander, the
 *       battle awards) and a little for every day served;</li>
 *   <li><b>time in service</b> since it was hired, and <b>time in grade</b> since its last promotion;</li>
 *   <li>a <b>combat record</b>: battles fought, battle awards and, for senior ranks, dangerous enemies killed;</li>
 *   <li><b>time leading a unit</b>, for leadership ranks from Sergeant up;</li>
 *   <li><b>a free slot</b>: an army only has room for so many of each rank, scaled to its size (one
 *       sergeant per six soldiers, one Command Sergeant Major for an army of fifty). When the ranks
 *       above are full, a soldier can only get in by clearly outperforming someone who holds one,
 *       who then steps down.</li>
 * </ul>
 * See {@link com.villagerarmy.army.PromotionRequirements} for the full list and
 * {@link com.villagerarmy.army.PromotionBoard} for how the board decides.
 * <p>
 * Some pay grades hold two ranks. At E-4, a Specialist is a seasoned soldier while a Corporal is the
 * first noncommissioned officer (NCO) and may lead others. E-8 (Master Sergeant / First Sergeant) and
 * E-9 (Sergeant Major / Command Sergeant Major) split the same way between staff and command roles.
 */
public enum Rank {
    //                         ladder          grade  abbr   nco     merit service grade  one per most  battles lead awards danger
    PRIVATE_E1(               Ladder.ENLISTED,  1, "PV1", false,       0,   0,  0,     0, 0,     0,  0,  0,  0),
    PRIVATE_E2(               Ladder.ENLISTED,  2, "PV2", false,     100,   2,  1,     0, 0,     1,  0,  0,  0),
    PRIVATE_FIRST_CLASS(      Ladder.ENLISTED,  3, "PFC", false,     450,   8,  4,     0, 0,     3,  0,  0,  0),
    SPECIALIST(               Ladder.ENLISTED,  4, "SPC", false,    1200,  16,  6,     3, 0,     6,  0,  0,  0),
    CORPORAL(                 Ladder.ENLISTED,  4, "CPL", true,     2400,  24,  6,     4, 0,     8,  0,  0,  0),
    SERGEANT(                 Ladder.ENLISTED,  5, "SGT", true,     4500,  36,  8,     6, 0,    12,  2,  0,  0),
    STAFF_SERGEANT(           Ladder.ENLISTED,  6, "SSG", true,     7500,  55, 10,     8, 0,    18,  4,  1,  0),
    SERGEANT_FIRST_CLASS(     Ladder.ENLISTED,  7, "SFC", true,    12000,  75, 12,    12, 0,    25,  6,  2,  0),
    MASTER_SERGEANT(          Ladder.ENLISTED,  8, "MSG", true,    18000, 100, 16,    20, 0,    35,  8,  3,  1),
    FIRST_SERGEANT(           Ladder.ENLISTED,  8, "1SG", true,    25000, 120, 16,    25, 0,    45, 10,  4,  2),
    SERGEANT_MAJOR(           Ladder.ENLISTED,  9, "SGM", true,    36000, 150, 20,    40, 0,    60, 14,  6,  3),
    COMMAND_SERGEANT_MAJOR(   Ladder.ENLISTED,  9, "CSM", true,    48000, 180, 24,    50, 1,    80, 18,  8,  5),
    // Days in grade for a Second Lieutenant or Warrant Officer 1 count at the enlisted rank it came from.
    SECOND_LIEUTENANT(        Ladder.OFFICER,   1, "2LT", false,    9000,  40, 12,    10, 0,    15,  3,  1,  0),
    FIRST_LIEUTENANT(         Ladder.OFFICER,   2, "1LT", false,   18000,  70, 12,    15, 0,    25,  6,  2,  0),
    CAPTAIN(                  Ladder.OFFICER,   3, "CPT", false,   30000, 100, 16,    25, 0,    35, 10,  3,  1),
    MAJOR(                    Ladder.OFFICER,   4, "MAJ", false,   45000, 140, 20,    40, 0,    50, 14,  4,  2),
    LIEUTENANT_COLONEL(       Ladder.OFFICER,   5, "LTC", false,   66000, 180, 24,    60, 0,    65, 20,  6,  4),
    COLONEL(                  Ladder.OFFICER,   6, "COL", false,   90000, 220, 30,   100, 1,    80, 26,  8,  6),
    // A warrant comes a little sooner than a commission, so a trained Sergeant reaches it first.
    // Warrant officers lead no unit, so they need no time in command.
    WARRANT_OFFICER_1(        Ladder.WARRANT,   1, "WO1", false,    7500,  32, 10,    12, 0,    12,  0,  1,  0),
    CHIEF_WARRANT_OFFICER_2(  Ladder.WARRANT,   2, "CW2", false,   15000,  64, 14,    20, 0,    20,  0,  2,  0),
    CHIEF_WARRANT_OFFICER_3(  Ladder.WARRANT,   3, "CW3", false,   27000, 100, 18,    30, 0,    30,  0,  3,  1),
    CHIEF_WARRANT_OFFICER_4(  Ladder.WARRANT,   4, "CW4", false,   42000, 140, 22,    40, 0,    40,  0,  4,  2),
    CHIEF_WARRANT_OFFICER_5(  Ladder.WARRANT,   5, "CW5", false,   60000, 190, 28,    50, 1,    55,  0,  6,  3),
    BRIGADIER_GENERAL(        Ladder.OFFICER,   7, "BG",  false,  120000, 260, 36,   150, 1,   100, 30, 10, 10),
    MAJOR_GENERAL(            Ladder.OFFICER,   8, "MG",  false,  156000, 300, 40,   200, 1,   120, 36, 12, 14),
    LIEUTENANT_GENERAL(       Ladder.OFFICER,   9, "LTG", false,  198000, 350, 48,   300, 1,   140, 42, 14, 18),
    GENERAL(                  Ladder.OFFICER,  10, "GEN", false,  250000, 400, 60,   400, 1,   160, 50, 16, 25);

    /** Which ladder a rank is on. A soldier climbs its own ladder and changes ladder only by appointment. */
    public enum Ladder { ENLISTED, WARRANT, OFFICER }

    /** Every rank, junior first: enlisted, then warrant officers, then commissioned officers. */
    private static final List<Rank> BY_SENIORITY = new ArrayList<>();

    static {
        for (Ladder ladder : Ladder.values()) {
            for (Rank rank : values()) {
                if (rank.ladder == ladder) BY_SENIORITY.add(rank);
            }
        }
        for (int i = 0; i < BY_SENIORITY.size(); i++) BY_SENIORITY.get(i).seniority = i;
    }

    private final Ladder ladder;
    private final int payGrade;
    private final String abbreviation;
    private final boolean nco;
    private final int merit;
    private final int daysInService;
    private final int daysInGrade;
    private final int soldiersPerSlot;
    private final int maxSlots;
    private final int battles;
    private final int leadDays;
    private final int awards;
    private final int dangerousKills;
    private int seniority;

    Rank(Ladder ladder, int payGrade, String abbreviation, boolean nco, int merit, int daysInService, int daysInGrade,
         int soldiersPerSlot, int maxSlots, int battles, int leadDays, int awards, int dangerousKills) {
        this.ladder = ladder;
        this.payGrade = payGrade;
        this.abbreviation = abbreviation;
        this.nco = nco;
        this.merit = merit;
        this.daysInService = daysInService;
        this.daysInGrade = daysInGrade;
        this.soldiersPerSlot = soldiersPerSlot;
        this.maxSlots = maxSlots;
        this.battles = battles;
        this.leadDays = leadDays;
        this.awards = awards;
        this.dangerousKills = dangerousKills;
    }

    /** The ladder this rank is on. */
    public Ladder ladder() {
        return ladder;
    }

    /**
     * Where the rank stands among all ranks, from 0 for Private (E-1) upward: every enlisted rank, then
     * every warrant officer, then every commissioned officer. Use this, never the saved position, to
     * compare ranks.
     */
    public int seniority() {
        return seniority;
    }

    /** Whether this rank is senior to {@code other}. */
    public boolean outranks(Rank other) {
        return seniority > other.seniority;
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

    /** Battles a soldier must have fought in before promotion to this rank. */
    public int battlesRequired() {
        return battles;
    }

    /** Days a soldier must have spent leading a unit before promotion to this rank. */
    public int leadDaysRequired() {
        return leadDays;
    }

    /** Battle awards (most kills, bodyguard and so on) a soldier must hold before promotion to this rank. */
    public int awardsRequired() {
        return awards;
    }

    /** Dangerous enemies (ravagers, evokers, bosses) a soldier must have killed before promotion to this rank. */
    public int dangerousKillsRequired() {
        return dangerousKills;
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

    /** The rank above this one on the same ladder, or null at the top of the ladder. */
    @Nullable
    public Rank next() {
        Rank[] values = values();
        for (int i = ordinal() + 1; i < values.length; i++) {
            if (values[i].ladder == ladder) return values[i];
        }
        return null;
    }

    /** The rank below this one on the same ladder, or null at the bottom of the ladder. */
    @Nullable
    public Rank previous() {
        Rank[] values = values();
        for (int i = ordinal() - 1; i >= 0; i--) {
            if (values[i].ladder == ladder) return values[i];
        }
        return null;
    }

    /** Commissioned officers: Second Lieutenant to General. */
    public boolean isOfficer() {
        return ladder == Ladder.OFFICER;
    }

    /** Warrant officers: Warrant Officer 1 to Chief Warrant Officer 5. */
    public boolean isWarrant() {
        return ladder == Ladder.WARRANT;
    }

    /** Brigadier General and up. */
    public boolean isGeneral() {
        return isOfficer() && payGrade >= 7;
    }

    /** Sergeants and above can be commissioned as officers. */
    public boolean canBeCommissioned() {
        return ladder == Ladder.ENLISTED && seniority >= SERGEANT.seniority;
    }

    /** Sergeants and above can be appointed warrant officers, given the skills for it. */
    public boolean canBeAppointedWarrant() {
        return canBeCommissioned();
    }

    /**
     * The rank a demotion leads to: the one below on the same ladder, or Sergeant First Class from
     * the bottom of the warrant or officer ladder. Null for a Private (E-1).
     */
    @Nullable
    public Rank demotion() {
        Rank previous = previous();
        return previous != null || ladder == Ladder.ENLISTED ? previous : SERGEANT_FIRST_CLASS;
    }

    /** What this rank works toward, for display: the next rank, or a commission when the enlisted ladder runs out. */
    @Nullable
    public Rank displayNext() {
        Rank next = next();
        return next != null ? next : canBeCommissioned() ? SECOND_LIEUTENANT : null;
    }

    /**
     * Extra health for the rank: half a heart per enlisted grade. Warrant officers and commissioned
     * officers start above the enlisted ranks.
     */
    public float healthBonus() {
        return switch (ladder) {
            case ENLISTED -> payGrade - 1.0F;
            case WARRANT -> 7.0F + payGrade;
            case OFFICER -> 8.0F + payGrade;
        };
    }

    /** NCOs, warrant officers and officers speak up in chat. */
    public boolean isLeader() {
        return nco || ladder != Ladder.ENLISTED;
    }

    /** NCOs and commissioned officers lead units. Warrant officers are specialists and lead no one. */
    public boolean commandsUnits() {
        return nco || isOfficer();
    }

    /**
     * The level within the current rank a soldier needs before it can be promoted to this rank. It
     * climbs one level per rank, up to the top level of 10 from Master Sergeant up.
     */
    public int levelRequired() {
        return Math.min(RecruitEntity.MAX_LEVEL, seniority + 2);
    }

    /** How much more XP each level takes at this rank than at Private: half as much again per rank. */
    public double xpFactor() {
        return 1.0D + 0.5D * seniority;
    }

    /** The pay grade number: 1 to 9 for enlisted, 1 to 5 for warrant officers and 1 to 10 for officers. */
    public int payGrade() {
        return payGrade;
    }

    /** "E-4", "W-2", "O-3" and so on. */
    public String payGradeLabel() {
        return switch (ladder) {
            case ENLISTED -> "E-";
            case WARRANT -> "W-";
            case OFFICER -> "O-";
        } + payGrade;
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
        /** Warrant officers and commissioned officers. */
        OFFICER
    }

    /** Which group of ranks this belongs to: junior, NCO, senior NCO or officer. */
    public Tier tier() {
        if (ladder != Ladder.ENLISTED) return Tier.OFFICER;
        if (seniority <= SPECIALIST.seniority) return Tier.JUNIOR;
        if (seniority <= STAFF_SERGEANT.seniority) return Tier.NCO;
        return Tier.SENIOR;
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
