package com.villagerarmy.army;

import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.Growth;
import com.villagerarmy.entity.LeaderBonds;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.SkillEffects;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Stat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;

import javax.annotation.Nullable;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Lists everything that makes a soldier stronger (or weaker) and where it comes from, for its buff
 * screen: level and rank, class, what it was born with, skills, leaders, comrades nearby, the army and
 * potion effects. Bonuses that depend on someone being close are listed even while they're too far away,
 * marked as not working. The totals only count what works right now.
 */
public final class SoldierBuffs {
    /** Where a buff comes from, in the order they're listed. */
    public enum Section {
        GROWTH, CLASS, BORN, SKILLS, LEADERS, COMRADES, ARMY, EFFECTS;

        /** Lang key for the heading. */
        public String translationKey() {
            return "buff.villagerarmy.section." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One line: who or what it comes from, what it does, a word on when it works, and whether it does now. */
    public record Entry(Section section, Component source, Component effect, Component note, boolean active) {}

    /** Everything on the screen: what it all adds up to, and the list. */
    public record Report(List<Component> totals, List<Entry> entries) {}

    /** Things a buff can change by an amount. Percentages are fractions here: 0.05 is 5%. */
    enum Amount {
        HEALTH(false, false), HEALTH_SHARE(true, false), DAMAGE(false, false), MELEE_DAMAGE(false, false), DAMAGE_SHARE(true, false),
        DAMAGE_TAKEN(true, true), ARMOR(true, false), TOUGHNESS(false, false), KNOCKBACK_RESISTANCE(true, false),
        ATTACK_SPEED(true, false), DRAW_SPEED(true, false), ACCURACY(true, false), SPEED(true, false), HEALING(true, false),
        XP(true, false), HUNGER(true, true), RECOVERY(true, false), GUARD_AREA(true, false);

        private final boolean percent;
        private final boolean lowerIsBetter;

        Amount(boolean percent, boolean lowerIsBetter) {
            this.percent = percent;
            this.lowerIsBetter = lowerIsBetter;
        }

        String translationKey() {
            return "buff.villagerarmy." + name().toLowerCase(Locale.ROOT);
        }

        /** "+5% damage", green if that's good and red if not; null if it comes to nothing. */
        @Nullable
        MutableComponent describe(double amount) {
            String number = new DecimalFormat("+0.#;-0.#", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(percent ? amount * 100.0D : amount);
            if (number.equals("+0") || number.equals("-0")) return null;
            return Component.translatable(translationKey(), number)
                    .withStyle(amount > 0.0D != lowerIsBetter ? ChatFormatting.GREEN : ChatFormatting.RED);
        }
    }

    private final RecruitEntity soldier;
    private final List<Entry> entries = new ArrayList<>();

    private SoldierBuffs(RecruitEntity soldier) {
        this.soldier = soldier;
    }

    /** Lists a soldier's buffs. Server side. */
    public static Report of(RecruitEntity soldier) {
        SoldierBuffs buffs = new SoldierBuffs(soldier);
        buffs.growth();
        buffs.born();
        buffs.skills();
        if (soldier.isHired()) {
            buffs.leaders();
            buffs.comrades();
            buffs.army();
        }
        buffs.effects();
        buffs.entries.sort(Comparator.comparing(Entry::section));
        return new Report(buffs.totals(), buffs.entries);
    }

    // ---------------------------------------------------------------- the soldier itself

    private void growth() {
        Rank rank = soldier.getRank();
        add(Section.GROWTH, Component.translatable("buff.villagerarmy.level", soldier.getExperienceLevel()),
                line(Amount.HEALTH, levelHealth()));
        add(Section.GROWTH, Component.translatable(rank.translationKey()), line(Amount.DAMAGE, Growth.rankDamage(rank),
                Amount.HEALTH_SHARE, Growth.rankHealth(rank), Amount.ARMOR, Growth.rankArmor(rank),
                Amount.KNOCKBACK_RESISTANCE, Growth.rankKnockbackResistance(rank)));
        add(Section.CLASS, soldier.getRecruitClassName(), line(Amount.HEALTH, classHealth(),
                Amount.ATTACK_SPEED, soldier.classBonus(ClassBonus.ATTACK_SPEED), Amount.ARMOR, soldier.classBonus(ClassBonus.ARMOR),
                Amount.TOUGHNESS, soldier.classBonus(ClassBonus.TOUGHNESS),
                Amount.KNOCKBACK_RESISTANCE, soldier.classBonus(ClassBonus.KNOCKBACK_RESISTANCE),
                Amount.ACCURACY, soldier.classBonus(ClassBonus.ACCURACY), Amount.DRAW_SPEED, soldier.classBonus(ClassBonus.DRAW_SPEED),
                Amount.HEALING, soldier.classBonus(ClassBonus.HEALING)));
    }

    private double levelHealth() {
        return (soldier.getExperienceLevel() - 1) * (double) soldier.getHealthPerLevel();
    }

    private double classHealth() {
        return RecruitClassManager.getOrFallback(soldier.getRecruitClassId()).healthBonus();
    }

    private void born() {
        RecruitStats stats = soldier.getStats();
        for (Stat stat : Stat.values()) {
            Component effect = switch (stat) {
                case VITALITY -> line(Amount.HEALTH, stats.healthBonus());
                case STRENGTH -> line(Amount.MELEE_DAMAGE, stats.attackBonus());
                case AGILITY -> line(Amount.SPEED, stats.speedBonus());
                case AIM -> line(Amount.ACCURACY, 1.0D - stats.spreadMultiplier());
            };
            Component note = stat == stats.trait().raised() ? Component.translatable("buff.villagerarmy.note.raised", stats.trait().displayName())
                    : stat == stats.trait().lowered() ? Component.translatable("buff.villagerarmy.note.lowered", stats.trait().displayName())
                    : Component.empty();
            add(Section.BORN, stat.displayName().copy().append(" " + RecruitStats.grade(stats.potential(stat))), effect, note, true);
        }
    }

    private void skills() {
        Training training = soldier.getTraining();
        for (Skill skill : training.skills()) {
            boolean active = switch (skill) {
                case SHIELD_WALL -> soldier.getSkills().shieldWall() < 1.0F;
                case MOUNTED_CHARGE, STEADY_HORSE, RIDER -> soldier.isPassenger();
                default -> true;
            };
            add(Section.SKILLS, Component.translatable(skill.translationKey()),
                    Component.translatable(skill.translationKey() + ".desc").withStyle(ChatFormatting.GREEN), Component.empty(), active);
        }
        Rank rank = soldier.getRank();
        if (rank.isWarrant() && training.skillCount() > 0) {
            add(Section.SKILLS, Component.translatable(rank.translationKey()), Component.translatable("buff.villagerarmy.skill_power",
                    Math.round((Training.power(rank) - 1.0F) * 100.0F)).withStyle(ChatFormatting.GREEN));
        }
    }

    // ---------------------------------------------------------------- leaders

    private void leaders() {
        RecruitEntity leader = ChainOfCommand.leaderOf(soldier);
        if (leader != null && RankAbilities.bondsEnabled()) bondWith(leader);
        if (!RankAbilities.enabled()) return;
        if (leader != null && leader.getRank() == Rank.CORPORAL) {
            from(Section.LEADERS, leader, RankAbilities.TEAM_RANGE, line(Amount.DAMAGE_SHARE, RankAbilities.CORPORAL_BONUS));
        }
        led(r -> r == Rank.COLONEL, RankAbilities.COMMAND_RANGE, line(Amount.DAMAGE_SHARE, RankAbilities.COLONEL_BONUS));
        led(RankAbilities::teaches, RankAbilities.SQUAD_RANGE, line(Amount.XP, RankAbilities.STAFF_SERGEANT_XP - 1.0F));
        led(RankAbilities::rallies, RankAbilities.RALLY_RANGE, text("rally"));
        led(RankAbilities::teaches, RankAbilities.SQUAD_RANGE, text("focus"));
        led(RankAbilities::widensPosts, RankAbilities.COMMAND_RANGE, line(Amount.GUARD_AREA, RankAbilities.CAPTAIN_HOLD - 1.0D));
    }

    private void bondWith(RecruitEntity leader) {
        UUID id = leader.getUUID();
        int days = soldier.getLeaderBonds().days(id);
        int steps = soldier.getLeaderBonds().steps(id);
        boolean near = RankAbilities.near(soldier, leader, RankAbilities.BOND_RANGE);
        Component source = Component.translatable("buff.villagerarmy.bond", UnitPicks.title(leader));
        if (steps == 0) {
            add(Section.LEADERS, source, text("bond.none", LeaderBonds.DAYS_PER_STEP),
                    Component.translatable("buff.villagerarmy.bond.days", days), false);
            return;
        }
        float bonus = steps * RankAbilities.BOND_STEP;
        MutableComponent note = Component.translatable("buff.villagerarmy.bond.days", days);
        if (steps < LeaderBonds.MAX_STEPS) {
            note.append(" ").append(Component.translatable("buff.villagerarmy.bond.next", (steps + 1) * LeaderBonds.DAYS_PER_STEP));
        }
        note.append(" ").append(reach(leader, RankAbilities.BOND_RANGE, near));
        add(Section.LEADERS, source, line(Amount.DAMAGE_SHARE, bonus, Amount.DAMAGE_TAKEN, -bonus), note, near);
    }

    /** What the first leader in the chain with a fitting rank gives, or the first that's close enough if there is one. */
    private void led(Predicate<Rank> rank, double range, @Nullable Component effect) {
        RecruitEntity found = null;
        for (RecruitEntity leader : ChainOfCommand.chainAbove(soldier)) {
            if (!rank.test(leader.getRank())) continue;
            boolean near = RankAbilities.near(soldier, leader, range);
            if (found == null || near) found = leader;
            if (near) break;
        }
        if (found != null) from(Section.LEADERS, found, range, effect);
    }

    // ---------------------------------------------------------------- comrades and the army

    private void comrades() {
        List<RecruitEntity> army = ChainOfCommand.armyOf(soldier.getOwnerUUID());
        if (RankAbilities.enabled()) {
            RecruitEntity major = RankAbilities.sergeantMajorNear(soldier);
            boolean near = major != null;
            if (major == null) major = nearest(army, r -> RankAbilities.isSergeantMajor(r.getRank()));
            if (major != null) {
                add(Section.COMRADES, name(major), line(Amount.DAMAGE_TAKEN, -RankAbilities.SERGEANT_MAJOR_GUARD),
                        reach(major, RankAbilities.AURA_RANGE, near), near);
            }
            RecruitEntity first = nearest(army, r -> r.getRank() == Rank.FIRST_SERGEANT);
            if (first != null) {
                from(Section.COMRADES, first, RankAbilities.AURA_RANGE, line(Amount.RECOVERY, RankAbilities.FIRST_SERGEANT_HEALING - 1.0F));
            }
        }
        // Slower hunger doesn't add up: only the best one counts.
        RecruitEntity cook = nearest(army, r -> r.getTraining().has(Skill.RATIONING));
        RecruitEntity master = RankAbilities.enabled() ? nearest(army, r -> r.getRank() == Rank.MASTER_SERGEANT) : null;
        boolean fed = cook != null && RankAbilities.near(soldier, cook, SkillEffects.RATIONING_RANGE);
        if (cook != null) {
            from(Section.COMRADES, cook, SkillEffects.RATIONING_RANGE, line(Amount.HUNGER, SkillEffects.rationing(cook) - 1.0F));
        }
        if (master != null && !fed) {
            from(Section.COMRADES, master, RankAbilities.AURA_RANGE, line(Amount.HUNGER, RankAbilities.MASTER_SERGEANT_HUNGER - 1.0F));
        }
    }

    @Nullable
    private RecruitEntity nearest(List<RecruitEntity> army, Predicate<RecruitEntity> test) {
        RecruitEntity best = null;
        for (RecruitEntity other : army) {
            if (other.level() != soldier.level() || !test.test(other)) continue;
            if (best == null || other.distanceToSqr(soldier) < best.distanceToSqr(soldier)) best = other;
        }
        return best;
    }

    private void army() {
        if (!RankAbilities.enabled()) return;
        UUID owner = soldier.getOwnerUUID();
        float stars = RankAbilities.GENERAL_STEP * ChainOfCommand.generalGrade(owner);
        if (stars > 0.0F) {
            RecruitEntity general = ArmyGathering.senior(ChainOfCommand.armyOf(owner).stream().filter(r -> r.getRank().isGeneral()).toList());
            add(Section.ARMY, general == null ? Component.translatable(Rank.GENERAL.translationKey()) : name(general),
                    line(Amount.DAMAGE_SHARE, stars, Amount.DAMAGE_TAKEN, -stars), text("note.army"), true);
        }
        if (ChainOfCommand.hasCommandSergeantMajor(owner) && soldier.getRank().seniority() < Rank.SERGEANT.seniority()) {
            add(Section.ARMY, Component.translatable(Rank.COMMAND_SERGEANT_MAJOR.translationKey()),
                    text("merit", Math.round((1.0F - RankAbilities.CSM_MERIT) * 100.0F)), text("note.army"), true);
        }
    }

    private void effects() {
        for (MobEffectInstance effect : soldier.getActiveEffects()) {
            MutableComponent name = Component.translatable(effect.getDescriptionId());
            if (effect.getAmplifier() > 0 && effect.getAmplifier() < 10) {
                name.append(" ").append(Component.translatable("potion.potency." + effect.getAmplifier()));
            }
            Component time = Component.translatable("buff.villagerarmy.effect.time", MobEffectUtil.formatDuration(effect, 1.0F));
            Component does = whatItDoes(effect);
            if (does != null) add(Section.EFFECTS, name, does, time, true);
            else add(Section.EFFECTS, name, time.copy().withStyle(effect.getEffect().isBeneficial() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }

    /** The numbers behind the effects soldiers run into most, or null for any other. */
    @Nullable
    private static Component whatItDoes(MobEffectInstance instance) {
        MobEffect effect = instance.getEffect();
        int level = instance.getAmplifier() + 1;
        if (effect == MobEffects.DAMAGE_RESISTANCE) return line(Amount.DAMAGE_TAKEN, Math.max(-1.0D, -0.2D * level));
        if (effect == MobEffects.MOVEMENT_SPEED) return line(Amount.SPEED, 0.2D * level);
        if (effect == MobEffects.MOVEMENT_SLOWDOWN) return line(Amount.SPEED, Math.max(-1.0D, -0.15D * level));
        if (effect == MobEffects.DAMAGE_BOOST) return line(Amount.MELEE_DAMAGE, 3.0D * level);
        if (effect == MobEffects.WEAKNESS) return line(Amount.MELEE_DAMAGE, -4.0D * level);
        if (effect == MobEffects.REGENERATION) return text("effect.regeneration");
        return null;
    }

    // ---------------------------------------------------------------- totals

    /** What it all comes to right now. Gear, effects and anything that depends on a certain enemy or on luck are left out. */
    private List<Component> totals() {
        RecruitStats stats = soldier.getStats();
        Rank rank = soldier.getRank();
        double base = soldier.getAttributeBaseValue(Attributes.MAX_HEALTH);
        double health = (base + levelHealth() + classHealth() + stats.healthBonus()) * (1.0D + Growth.rankHealth(rank)) - base;
        double pathfinder = soldier.getTraining().has(Skill.PATHFINDER) ? SkillEffects.PATHFINDER_SPEED * Training.power(rank) : 0.0D;
        double spread = stats.spreadMultiplier() * soldier.getSkills().spreadFactor() * (1.0D - soldier.classBonus(ClassBonus.ACCURACY));
        List<Component> totals = new ArrayList<>();
        total(totals, Amount.HEALTH, health);
        total(totals, Amount.DAMAGE, Growth.rankDamage(rank));
        total(totals, Amount.MELEE_DAMAGE, stats.attackBonus());
        total(totals, Amount.DAMAGE_SHARE, RankAbilities.damageDealt(soldier) - 1.0D);
        total(totals, Amount.DAMAGE_TAKEN, RankAbilities.damageTaken(soldier) * soldier.getSkills().shieldWall() - 1.0D);
        total(totals, Amount.ARMOR, Growth.rankArmor(rank) + soldier.classBonus(ClassBonus.ARMOR));
        total(totals, Amount.TOUGHNESS, soldier.classBonus(ClassBonus.TOUGHNESS));
        total(totals, Amount.KNOCKBACK_RESISTANCE,
                Math.min(1.0D, Growth.rankKnockbackResistance(rank) + soldier.classBonus(ClassBonus.KNOCKBACK_RESISTANCE)));
        total(totals, Amount.ATTACK_SPEED, soldier.classBonus(ClassBonus.ATTACK_SPEED));
        total(totals, Amount.DRAW_SPEED, soldier.classBonus(ClassBonus.DRAW_SPEED));
        total(totals, Amount.ACCURACY, 1.0D - spread);
        total(totals, Amount.SPEED, stats.speedBonus() + pathfinder);
        total(totals, Amount.HEALING, soldier.classBonus(ClassBonus.HEALING));
        total(totals, Amount.XP, RankAbilities.xpFactor(soldier) - 1.0D);
        return totals;
    }

    private static void total(List<Component> totals, Amount amount, double value) {
        Component line = amount.describe(value);
        if (line != null) totals.add(line);
    }

    // ---------------------------------------------------------------- putting lines together

    /** Pairs of an {@link Amount} and a number on one line, without those that come to nothing. Null if none are left. */
    @Nullable
    private static Component line(Object... pairs) {
        MutableComponent line = null;
        for (int i = 0; i < pairs.length; i += 2) {
            Component part = ((Amount) pairs[i]).describe(((Number) pairs[i + 1]).doubleValue());
            if (part == null) continue;
            if (line == null) line = Component.empty();
            else line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            line.append(part);
        }
        return line;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("buff.villagerarmy." + key, args).withStyle(ChatFormatting.GREEN);
    }

    private static Component name(RecruitEntity other) {
        return Component.literal(UnitPicks.title(other));
    }

    /** "Within 8 blocks", or how far off it is. */
    private Component reach(RecruitEntity other, double range, boolean near) {
        if (near) return Component.translatable("buff.villagerarmy.note.near", (int) range);
        return Component.translatable("buff.villagerarmy.note.far", (int) range, (int) Math.ceil(other.distanceTo(soldier)));
    }

    private void from(Section section, RecruitEntity other, double range, @Nullable Component effect) {
        boolean near = RankAbilities.near(soldier, other, range);
        add(section, name(other), effect, reach(other, range, near), near);
    }

    private void add(Section section, Component source, @Nullable Component effect) {
        add(section, source, effect, Component.empty(), true);
    }

    private void add(Section section, Component source, @Nullable Component effect, Component note, boolean active) {
        if (effect != null) entries.add(new Entry(section, source, effect, note, active));
    }
}
