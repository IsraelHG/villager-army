package com.villagerarmy.army;

import com.villagerarmy.Config;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.entity.skill.Training;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Everything a soldier needs for a rank, apart from a free place at it. The promotion board, the
 * commander's own promotions and the soldier's screen all read this one list, so they always agree.
 * <ul>
 *   <li><b>Merit</b>, a <b>level</b> at the current rank, <b>time in service</b> and <b>time in grade</b>.</li>
 *   <li><b>Battles</b> fought, so rank means combat experience and not one lucky fight.</li>
 *   <li><b>Training</b>: every skill slot of the current rank filled.</li>
 *   <li><b>Leadership</b>: days spent leading a unit, for leadership ranks from Sergeant up.</li>
 *   <li><b>Awards</b> won in battle, for higher ranks.</li>
 *   <li><b>Dangerous enemies</b> killed, for senior ranks.</li>
 *   <li><b>Recent form</b>: merit earned lately, so a soldier that only stands guard doesn't coast up.</li>
 *   <li>A <b>clean record</b>: no demotion in the last {@value #DEMOTION_WAIT_DAYS} days, and for a
 *       leadership rank, fewer than {@value #LOSS_LIMIT} soldiers lost in the last
 *       {@value #LOSS_WINDOW_DAYS} days.</li>
 * </ul>
 * Each of the new ones can be turned off in the config. A requirement a rank doesn't have (no
 * dangerous kills for a Private E-2, say) is left out of the list.
 */
public final class PromotionRequirements {
    /** Days a demoted soldier waits before it can be promoted again. */
    public static final int DEMOTION_WAIT_DAYS = 10;
    /** Days over which losses under a leader's command are counted. */
    public static final int LOSS_WINDOW_DAYS = 7;
    /** Losses in that window that hold up a leader's next leadership rank. */
    public static final int LOSS_LIMIT = 3;
    /** Recent form needed is this share of the rank's merit... */
    private static final float FORM_SHARE = 1.0F / 200.0F;
    /** ...but never less than this... */
    private static final int FORM_MIN = 5;
    /** ...or more than this. */
    private static final int FORM_MAX = 200;

    /** One kind of requirement. */
    public enum Kind {
        MERIT(PromotionBoard.Hold.MERIT),
        LEVEL(PromotionBoard.Hold.LEVEL),
        SERVICE(PromotionBoard.Hold.SERVICE),
        GRADE(PromotionBoard.Hold.GRADE),
        BATTLES(PromotionBoard.Hold.BATTLES),
        TRAINING(PromotionBoard.Hold.TRAINING),
        LEADERSHIP(PromotionBoard.Hold.LEADERSHIP),
        AWARDS(PromotionBoard.Hold.AWARDS),
        DANGEROUS(PromotionBoard.Hold.DANGEROUS),
        FORM(PromotionBoard.Hold.FORM),
        DEMOTION(PromotionBoard.Hold.RECORD),
        /** The one requirement met by staying at or under the number. */
        LOSSES(PromotionBoard.Hold.RECORD);

        private final PromotionBoard.Hold hold;

        Kind(PromotionBoard.Hold hold) {
            this.hold = hold;
        }

        /** What the board reports when this requirement isn't met. */
        public PromotionBoard.Hold hold() {
            return hold;
        }

        /** Whether this is met by staying at or under the number rather than reaching it. */
        public boolean atMost() {
            return this == LOSSES;
        }

        /** Lang key of its line in the service record: "Battles: %s/%s" and so on. */
        public String translationKey() {
            return "screen.villagerarmy.record.need." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One requirement, with what the soldier has and what the rank needs. */
    public record Check(Kind kind, int have, int need) {
        public boolean met() {
            return kind.atMost() ? have <= need : have >= need;
        }
    }

    private PromotionRequirements() {}

    /**
     * Every requirement for {@code target}, in the order the screen shows them.
     *
     * @param meritShare share of the merit needed (1 for the board, less for the commander's pick)
     */
    public static List<Check> of(RecruitEntity soldier, Rank target, long now, float meritShare) {
        ServiceRecord record = soldier.getServiceRecord();
        UUID owner = soldier.getOwnerUUID();
        float share = owner == null ? meritShare : meritShare * RankAbilities.meritShare(owner, target);
        List<Check> checks = new ArrayList<>();
        checks.add(new Check(Kind.MERIT, record.merit(), (int) Math.ceil(target.meritRequired() * share)));
        checks.add(new Check(Kind.LEVEL, soldier.getExperienceLevel(), target.levelRequired()));
        checks.add(new Check(Kind.SERVICE, record.daysInService(now), target.daysInServiceRequired()));
        checks.add(new Check(Kind.GRADE, record.daysInGrade(now), target.daysInGradeRequired()));
        if (Config.REQUIRE_BATTLES.get()) add(checks, Kind.BATTLES, record.battles(), target.battlesRequired());
        if (Config.REQUIRE_TRAINING.get()) {
            add(checks, Kind.TRAINING, soldier.getTraining().skillCount(), Training.slots(soldier.getRank()));
        }
        if (Config.REQUIRE_LEADERSHIP.get()) add(checks, Kind.LEADERSHIP, record.daysLeading(), target.leadDaysRequired());
        if (Config.REQUIRE_AWARDS.get()) add(checks, Kind.AWARDS, record.awards(), target.awardsRequired());
        if (Config.REQUIRE_DANGEROUS_KILLS.get()) {
            add(checks, Kind.DANGEROUS, record.dangerousKills(), target.dangerousKillsRequired());
        }
        if (Config.REQUIRE_RECENT_FORM.get() && target.meritRequired() > 0) {
            checks.add(new Check(Kind.FORM, (int) record.form(), formRequired(target)));
        }
        if (Config.REQUIRE_CLEAN_RECORD.get()) {
            int sinceDemotion = record.daysSinceDemotion(now);
            if (sinceDemotion >= 0 && sinceDemotion < DEMOTION_WAIT_DAYS) {
                checks.add(new Check(Kind.DEMOTION, sinceDemotion, DEMOTION_WAIT_DAYS));
            }
            if (target.commandsUnits()) {
                checks.add(new Check(Kind.LOSSES, record.lossesWithin(now, LOSS_WINDOW_DAYS), LOSS_LIMIT - 1));
            }
        }
        return checks;
    }

    private static void add(List<Check> checks, Kind kind, int have, int need) {
        if (need > 0) checks.add(new Check(kind, have, need));
    }

    /** The first requirement not met, or null when all are. */
    public static Check firstUnmet(List<Check> checks) {
        for (Check check : checks) {
            if (!check.met()) return check;
        }
        return null;
    }

    /** Recent form a soldier needs for a rank: half a percent of its merit, within limits. */
    public static int formRequired(Rank target) {
        return Mth.clamp(Math.round(target.meritRequired() * FORM_SHARE), FORM_MIN, FORM_MAX);
    }

    /**
     * Whether the board waits for the commander before giving this rank: every rank with
     * {@code promotionsNeedApproval}, or senior ranks (Sergeant First Class and up, every warrant
     * and commission) with {@code seniorPromotionsNeedApproval}.
     */
    public static boolean needsApproval(Rank target) {
        if (Config.PROMOTIONS_NEED_APPROVAL.get()) return true;
        if (!Config.SENIOR_APPROVAL.get()) return false;
        return target.ladder() != Rank.Ladder.ENLISTED || target.seniority() >= Rank.SERGEANT_FIRST_CLASS.seniority();
    }
}
