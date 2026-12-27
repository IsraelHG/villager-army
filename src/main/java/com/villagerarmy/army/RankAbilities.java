package com.villagerarmy.army;

import com.villagerarmy.Config;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a rank brings to the soldiers under it, beyond leading them:
 * <ul>
 *   <li><b>Corporal:</b> its fire team hits 5% harder near it.</li>
 *   <li><b>Sergeant and up:</b> rallies its soldiers when one of them is badly hurt in a fight:
 *       Resistance and Regeneration for a few seconds, once a minute.</li>
 *   <li><b>Staff Sergeant and up:</b> its squad fights as one, joining in on whatever it attacks,
 *       and learns 10% faster near it.</li>
 *   <li><b>Sergeant First Class, First Sergeant, Sergeant Major:</b> next in line when their officer
 *       falls (see {@link ChainOfCommand}).</li>
 *   <li><b>Master Sergeant:</b> soldiers near it get hungry 15% slower.</li>
 *   <li><b>First Sergeant:</b> soldiers near it heal half again as fast from a full stomach.</li>
 *   <li><b>Sergeant Major and Command Sergeant Major:</b> soldiers near them take 10% less damage.</li>
 *   <li><b>Command Sergeant Major:</b> promotions up to Sergeant need 15% less merit army-wide.</li>
 *   <li><b>Lieutenants:</b> pass orders on further (see {@link ChainOfCommand#relayRange}).</li>
 *   <li><b>Captain and up:</b> soldiers under them guard a wider area around their post.</li>
 *   <li><b>Major and up:</b> an Attack order on an area covers twice the ground.</li>
 *   <li><b>Lieutenant Colonel and up:</b> soldiers under them defend villagers near them.</li>
 *   <li><b>Colonel:</b> passes orders on furthest, and its brigade hits 5% harder near it.</li>
 *   <li><b>Generals:</b> the whole army hits 3% harder and takes 3% less damage per star of the
 *       senior General.</li>
 * </ul>
 * All of it can be turned off with the {@code rankAbilities} option.
 *
 * <p>Apart from rank, a soldier fights better beside a leader it has served under for a while: see
 * {@link #bond}, which has its own option, {@code leaderBonds}. {@link SoldierBuffs} lists all of this
 * for the player, so anything new here belongs there too.
 */
public final class RankAbilities {
    static final double TEAM_RANGE = 8.0D;
    static final double SQUAD_RANGE = 16.0D;
    static final double RALLY_RANGE = 12.0D;
    static final double AURA_RANGE = 16.0D;
    static final double COMMAND_RANGE = 32.0D;
    static final double BOND_RANGE = 32.0D;
    static final float BOND_STEP = 0.01F;
    static final float CORPORAL_BONUS = 0.05F;
    static final float COLONEL_BONUS = 0.05F;
    static final float GENERAL_STEP = 0.03F;
    static final float SERGEANT_MAJOR_GUARD = 0.10F;
    static final float STAFF_SERGEANT_XP = 1.10F;
    static final float MASTER_SERGEANT_HUNGER = 0.85F;
    static final float FIRST_SERGEANT_HEALING = 1.5F;
    static final float CSM_MERIT = 0.85F;
    static final double CAPTAIN_HOLD = 1.5D;
    static final double MAJOR_AREA = 2.0D;
    static final long RALLY_COOLDOWN = 1200L;
    static final int RALLY_TICKS = 120;
    private static final Map<UUID, Long> NEXT_RALLY = new HashMap<>();

    private RankAbilities() {}

    /** Whether rank abilities are on. */
    public static boolean enabled() {
        return Config.RANK_ABILITIES.get();
    }

    /** Whether soldiers get better the longer they serve under one leader. */
    public static boolean bondsEnabled() {
        return Config.LEADER_BONDS.get();
    }

    /**
     * What the soldier's bond with the leader it answers to is worth right now: that much more damage,
     * and that much less taken. 0 while the leader is too far away.
     */
    public static float bond(RecruitEntity soldier) {
        if (!soldier.isHired() || !bondsEnabled()) return 0.0F;
        RecruitEntity leader = ChainOfCommand.leaderOf(soldier);
        if (leader == null || !near(soldier, leader, BOND_RANGE)) return 0.0F;
        return BOND_STEP * soldier.getLeaderBonds().steps(leader.getUUID());
    }

    /** How much harder the soldier hits and shoots thanks to its leaders: 1 is no change. */
    public static float damageDealt(RecruitEntity soldier) {
        float bonus = bond(soldier);
        if (!soldier.isHired() || !enabled()) return 1.0F + bonus;
        bonus += GENERAL_STEP * ChainOfCommand.generalGrade(soldier.getOwnerUUID());
        List<RecruitEntity> chain = ChainOfCommand.chainAbove(soldier);
        if (!chain.isEmpty() && chain.get(0).getRank() == Rank.CORPORAL && near(soldier, chain.get(0), TEAM_RANGE)) {
            bonus += CORPORAL_BONUS;
        }
        for (RecruitEntity leader : chain) {
            if (leader.getRank() == Rank.COLONEL && near(soldier, leader, COMMAND_RANGE)) {
                bonus += COLONEL_BONUS;
                break;
            }
        }
        return 1.0F + bonus;
    }

    /** How much of a hit the soldier takes, after its leaders, Generals and Sergeants Major: 1 is all of it. */
    public static float damageTaken(RecruitEntity soldier) {
        float guard = bond(soldier);
        if (!soldier.isHired() || !enabled()) return 1.0F - guard;
        guard += GENERAL_STEP * ChainOfCommand.generalGrade(soldier.getOwnerUUID());
        if (sergeantMajorNear(soldier) != null) guard += SERGEANT_MAJOR_GUARD;
        return Math.max(0.5F, 1.0F - guard);
    }

    /** A Sergeant Major of the same army close enough to help, or null. */
    @Nullable
    static RecruitEntity sergeantMajorNear(RecruitEntity soldier) {
        UUID owner = soldier.getOwnerUUID();
        List<RecruitEntity> found = soldier.level().getEntitiesOfClass(RecruitEntity.class,
                soldier.getBoundingBox().inflate(AURA_RANGE), r -> r.isFit() && owner.equals(r.getOwnerUUID())
                        && isSergeantMajor(r.getRank()));
        return found.isEmpty() ? null : found.get(0);
    }

    static boolean isSergeantMajor(Rank rank) {
        return rank == Rank.SERGEANT_MAJOR || rank == Rank.COMMAND_SERGEANT_MAJOR;
    }

    /** Whether soldiers learn faster near a leader of this rank, and join in on what it attacks. */
    static boolean teaches(Rank rank) {
        return !rank.isOfficer() && rank.seniority() >= Rank.STAFF_SERGEANT.seniority();
    }

    /** Whether a leader of this rank rallies its soldiers. */
    static boolean rallies(Rank rank) {
        return !rank.isOfficer() && rank.seniority() >= Rank.SERGEANT.seniority();
    }

    /** Whether soldiers under this rank guard a wider area around their post. */
    static boolean widensPosts(Rank rank) {
        return rank.isOfficer() && rank.payGrade() >= Rank.CAPTAIN.payGrade();
    }

    /** How much faster the soldier learns near its Staff Sergeant: 1 is no change. */
    public static float xpFactor(RecruitEntity soldier) {
        if (!soldier.isHired() || !enabled()) return 1.0F;
        for (RecruitEntity leader : ChainOfCommand.chainAbove(soldier)) {
            if (teaches(leader.getRank()) && near(soldier, leader, SQUAD_RANGE)) return STAFF_SERGEANT_XP;
        }
        return 1.0F;
    }

    /** How far from its post a soldier holding a position goes after threats. */
    public static double holdRange(RecruitEntity soldier) {
        double range = Math.min(Config.LEASH_DISTANCE.get(), Config.HOLD_RANGE.get());
        if (!soldier.isHired() || !enabled()) return range;
        for (RecruitEntity leader : ChainOfCommand.chainAbove(soldier)) {
            if (widensPosts(leader.getRank()) && near(soldier, leader, COMMAND_RANGE)) return range * CAPTAIN_HOLD;
        }
        return range;
    }

    /** How far an Attack order on an area reaches for this group: twice as far with a Major in it. */
    public static double attackAreaRadius(List<RecruitEntity> group, double radius) {
        if (!enabled()) return radius;
        for (RecruitEntity soldier : group) {
            Rank rank = soldier.getRank();
            if (rank.isOfficer() && rank.payGrade() >= Rank.MAJOR.payGrade()) return radius * MAJOR_AREA;
        }
        return radius;
    }

    /** Whether a hired soldier defends villagers nearby: one under a Lieutenant Colonel or above. */
    public static boolean defendsVillagers(RecruitEntity soldier) {
        if (!soldier.isHired() || !enabled()) return false;
        if (isVillageGuard(soldier.getRank())) return true;
        for (RecruitEntity leader : ChainOfCommand.chainAbove(soldier)) {
            if (isVillageGuard(leader.getRank()) && near(soldier, leader, COMMAND_RANGE)) return true;
        }
        return false;
    }

    private static boolean isVillageGuard(Rank rank) {
        return rank.isOfficer() && rank.payGrade() >= Rank.LIEUTENANT_COLONEL.payGrade();
    }

    /** The share of merit a promotion to {@code next} needs in this army: less with a Command Sergeant Major. */
    public static float meritShare(UUID owner, Rank next) {
        if (!enabled() || next.isOfficer() || next.isWarrant() || next.seniority() > Rank.SERGEANT.seniority()) return 1.0F;
        return ChainOfCommand.hasCommandSergeantMajor(owner) ? CSM_MERIT : 1.0F;
    }

    /** How fast the soldier gets hungry near a Master Sergeant: 1 is normal. */
    public static float hungerFactor(Rank comrade) {
        return enabled() && comrade == Rank.MASTER_SERGEANT ? MASTER_SERGEANT_HUNGER : 1.0F;
    }

    /** How well the soldier heals from a full stomach near a First Sergeant: 1 is normal. */
    public static float healingFactor(Rank comrade) {
        return enabled() && comrade == Rank.FIRST_SERGEANT ? FIRST_SERGEANT_HEALING : 1.0F;
    }

    // ---------------------------------------------------------------- leaders in a fight

    /** Once a second for every hired soldier: leaders rally and direct their soldiers. */
    public static void tickSecond(RecruitEntity leader) {
        if (!enabled() || !leader.isHired()) return;
        Rank rank = leader.getRank();
        if (!rallies(rank)) return;
        LivingEntity target = leader.getTarget();
        if (target == null || !ChainOfCommand.leadsUnit(leader)) return;
        List<RecruitEntity> unit = ChainOfCommand.subtree(leader);
        rally(leader, unit);
        if (teaches(rank)) focus(leader, unit, target);
    }

    /** A soldier of the unit is badly hurt: everyone close by digs in. */
    static boolean rally(RecruitEntity leader, List<RecruitEntity> unit) {
        long now = leader.level().getGameTime();
        Long next = NEXT_RALLY.get(leader.getUUID());
        if (next != null && now < next && now >= next - RALLY_COOLDOWN) return false;
        boolean needed = unit.stream().anyMatch(s -> near(leader, s, RALLY_RANGE) && s.getHealth() < s.getMaxHealth() * 0.4F);
        if (!needed) return false;
        if (NEXT_RALLY.size() > 1024) NEXT_RALLY.clear();
        NEXT_RALLY.put(leader.getUUID(), now + RALLY_COOLDOWN);
        for (RecruitEntity soldier : unit) {
            if (!near(leader, soldier, RALLY_RANGE)) continue;
            soldier.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, RALLY_TICKS, 0));
            soldier.addEffect(new MobEffectInstance(MobEffects.REGENERATION, RALLY_TICKS, 0));
        }
        leader.getChatter().sayNow(RecruitChatter.Topic.RALLY);
        return true;
    }

    /** The unit joins in on the leader's target, if they have nothing else to fight. */
    static void focus(RecruitEntity leader, List<RecruitEntity> unit, LivingEntity target) {
        int joined = 0;
        for (RecruitEntity soldier : unit) {
            if (soldier == leader || soldier.getTarget() != null || soldier.getStance() == Stance.PASSIVE) continue;
            if (!near(leader, soldier, SQUAD_RANGE) || !soldier.canAttack(target) || !soldier.isWithinLeash(target.position())) continue;
            soldier.setTarget(target);
            joined++;
        }
        if (joined >= 2 && leader.getRandom().nextInt(3) == 0) leader.getChatter().event(RecruitChatter.Topic.FOCUS);
    }

    static boolean near(RecruitEntity a, RecruitEntity b, double range) {
        return b.isFit() && a.level() == b.level() && a.distanceToSqr(b) <= range * range;
    }

    /** Forgets cooldowns (tests). */
    public static void reset() {
        NEXT_RALLY.clear();
    }
}
