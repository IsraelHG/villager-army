package com.villagerarmy.army;

import com.villagerarmy.Config;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToDoubleFunction;

/**
 * What the army got up to while the commander was away. Battles fought with the commander more than
 * {@link #AWAY} blocks from every soldier in them are added up here. When the commander comes back,
 * the highest-ranking soldier nearby reports: how many fights, how many enemies and of what kind, who
 * killed the most, who did the most damage, the best critical hits and blocks, and who fell. Then the
 * soldier who did best has something to say about it, and someone answers: a junior bragging to its
 * sergeant, or a senior soldier who did best itself and won't let anyone forget it.
 */
public final class AwayReport {
    /** The commander counts as away when farther than this from every soldier in a fight. */
    public static final double AWAY = 24.0D;
    public static final int INTROS = 6;
    public static final int KINDS = 4;
    public static final int MOST_KILLS = 4;
    public static final int MOST_DAMAGE = 4;
    public static final int BOTH = 3;
    public static final int MOST_CRITS = 3;
    public static final int MOST_BLOCKS = 3;
    public static final int FALLEN = 3;
    public static final int NO_LOSSES = 4;
    public static final int SELF_BRAGS = 6;
    public static final int SELF_BRAG_REPLIES = 8;
    public static final int BRAGS = 6;
    public static final int BRAG_REPLIES = 8;
    public static final int TEASES = 10;
    /** Crits or blocks worth a mention. */
    private static final float WORTH_MENTIONING = 3.0F;

    /** One soldier's share of the fighting while the commander was away. */
    static final class Score {
        final UUID id;
        String name;
        Rank rank = Rank.PRIVATE_E1;
        float kills;
        float damage;
        float crits;
        float blocks;

        Score(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** Everything since the commander left. Saved with the world (see {@link ArmyData}), so it waits as long as it has to. */
    static final class Tally {
        int battles;
        int kills;
        final Map<EntityType<?>, Integer> kinds = new LinkedHashMap<>();
        final Map<UUID, Score> scores = new LinkedHashMap<>();
        final List<String> fallen = new ArrayList<>();

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Battles", battles);
            tag.putInt("Kills", kills);
            CompoundTag kindTag = new CompoundTag();
            kinds.forEach((type, count) -> kindTag.putInt(EntityType.getKey(type).toString(), count));
            tag.put("Kinds", kindTag);
            ListTag scoreList = new ListTag();
            for (Score score : scores.values()) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Recruit", score.id);
                entry.putString("Name", score.name);
                entry.putInt("Rank", score.rank.ordinal());
                entry.putFloat("Kills", score.kills);
                entry.putFloat("Damage", score.damage);
                entry.putFloat("Crits", score.crits);
                entry.putFloat("Blocks", score.blocks);
                scoreList.add(entry);
            }
            tag.put("Scores", scoreList);
            ListTag fallenList = new ListTag();
            fallen.forEach(name -> fallenList.add(StringTag.valueOf(name)));
            tag.put("Fallen", fallenList);
            return tag;
        }

        static Tally load(CompoundTag tag) {
            Tally tally = new Tally();
            tally.battles = tag.getInt("Battles");
            tally.kills = tag.getInt("Kills");
            CompoundTag kindTag = tag.getCompound("Kinds");
            for (String id : kindTag.getAllKeys()) {
                // Mobs from a mod that's gone by now are left out.
                EntityType.byString(id).ifPresent(type -> tally.kinds.put(type, kindTag.getInt(id)));
            }
            ListTag scoreList = tag.getList("Scores", Tag.TAG_COMPOUND);
            for (int i = 0; i < scoreList.size(); i++) {
                CompoundTag entry = scoreList.getCompound(i);
                Score score = new Score(entry.getUUID("Recruit"), entry.getString("Name"));
                score.rank = Rank.byId(entry.getInt("Rank"));
                score.kills = entry.getFloat("Kills");
                score.damage = entry.getFloat("Damage");
                score.crits = entry.getFloat("Crits");
                score.blocks = entry.getFloat("Blocks");
                tally.scores.put(score.id, score);
            }
            ListTag fallenList = tag.getList("Fallen", Tag.TAG_STRING);
            for (int i = 0; i < fallenList.size(); i++) tally.fallen.add(fallenList.getString(i));
            return tally;
        }
    }

    private AwayReport() {}

    /** Whether the commander was away from every soldier who fought. */
    static boolean commanderAway(MinecraftServer server, UUID owner, BattleTracker.Battle battle) {
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        // Logged off halfway through: it doesn't need to hear about a fight it was in.
        if (player == null) return !battle.witnessed;
        for (BattleTracker.Fighter fighter : battle.fighters.values()) {
            RecruitEntity soldier = BattleTracker.find(server, fighter.id);
            if (soldier != null && soldier.level() == player.level() && soldier.distanceTo(player) <= AWAY) return false;
        }
        return true;
    }

    /** Adds a finished battle to the tally. */
    static void add(MinecraftServer server, UUID owner, BattleTracker.Battle battle) {
        if (battle.enemiesDown <= 0 && battle.fallen.isEmpty()) return;
        ArmyData data = ArmyData.get(server);
        Tally tally = data.reports().computeIfAbsent(owner, o -> new Tally());
        data.setDirty();
        tally.battles++;
        tally.kills += battle.enemiesDown;
        battle.kinds.forEach((type, count) -> tally.kinds.merge(type, count, Integer::sum));
        tally.fallen.addAll(battle.fallen);
        for (BattleTracker.Fighter fighter : battle.fighters.values()) {
            Score score = tally.scores.computeIfAbsent(fighter.id, id -> new Score(id, fighter.name));
            RecruitEntity soldier = BattleTracker.find(server, fighter.id);
            if (soldier != null) {
                score.name = soldier.getBaseName();
                score.rank = soldier.getRank();
            }
            score.kills += fighter.points(Achievement.KILL);
            score.damage += fighter.points(Achievement.DAMAGE);
            score.crits += fighter.points(Achievement.CRIT);
            score.blocks += fighter.points(Achievement.BLOCK);
        }
    }

    /** Whether there's a report waiting for this commander. */
    public static boolean hasReport(MinecraftServer server, UUID owner) {
        return ArmyData.get(server).reports().containsKey(owner);
    }

    /** Forgets the fights saved up for this owner's next report. */
    public static void clear(MinecraftServer server, UUID owner) {
        ArmyData data = ArmyData.get(server);
        if (data.reports().remove(owner) != null) data.setDirty();
    }

    /** If the commander is back among the soldiers, the senior one nearby reports, and the tally starts over. */
    static void deliverIfBack(ServerPlayer player, List<RecruitEntity> soldiers, double distance) {
        Tally tally = ArmyData.get(player.server).reports().get(player.getUUID());
        if (tally == null) return;
        if (tally.kills <= 0 && tally.fallen.isEmpty()) {
            clear(player.server, player.getUUID());
            return;
        }
        List<RecruitEntity> near = new ArrayList<>();
        boolean back = false;
        for (RecruitEntity soldier : soldiers) {
            if (soldier.level() != player.level()) continue;
            double d = soldier.distanceTo(player);
            if (d <= distance) back = true;
            if (d <= distance + 8.0D) near.add(soldier);
        }
        if (!back) return;
        for (RecruitEntity soldier : near) {
            if (soldier.getTarget() != null) return;
        }
        RecruitEntity reporter = ArmyGathering.senior(near);
        if (reporter == null || reporter.getChatter().isBusy()) return;
        clear(player.server, player.getUUID());
        report(reporter, near, tally);
    }

    /** Lines of the report, a few seconds apart, then the bragging. */
    static void report(RecruitEntity reporter, List<RecruitEntity> near, Tally tally) {
        String title = Config.OWNER_TITLE.get();
        RecruitChatter chatter = reporter.getChatter();
        int t = 1;
        String tier = tierName(reporter.getRank());
        chatter.queueReport(line("report.intro." + tier, INTROS, reporter, title, tally.battles, tally.kills), t, null);
        if (!tally.kinds.isEmpty()) {
            t += 3;
            chatter.queueReport(line("report.kinds", KINDS, reporter, title, kindList(tally.kinds)), t, null);
        }
        Score killer = best(tally, s -> s.kills);
        Score hitter = best(tally, s -> s.damage);
        if (killer != null && killer == hitter) {
            t += 3;
            chatter.queueReport(line("report.both", BOTH, reporter, title, who(killer), whole(killer.kills), whole(killer.damage)), t, null);
        } else {
            if (killer != null) {
                t += 3;
                chatter.queueReport(line("report.most_kills", MOST_KILLS, reporter, title, who(killer), whole(killer.kills)), t, null);
            }
            if (hitter != null) {
                t += 3;
                chatter.queueReport(line("report.most_damage", MOST_DAMAGE, reporter, title, who(hitter), whole(hitter.damage)), t, null);
            }
        }
        Score critter = best(tally, s -> s.crits);
        if (critter != null && critter.crits >= WORTH_MENTIONING) {
            t += 3;
            chatter.queueReport(line("report.most_crits", MOST_CRITS, reporter, title, who(critter), whole(critter.crits)), t, null);
        }
        Score blocker = best(tally, s -> s.blocks);
        if (blocker != null && blocker.blocks >= WORTH_MENTIONING) {
            t += 3;
            chatter.queueReport(line("report.most_blocks", MOST_BLOCKS, reporter, title, who(blocker), whole(blocker.blocks)), t, null);
        }
        t += 3;
        if (tally.fallen.isEmpty()) {
            chatter.queueReport(line("report.no_losses", NO_LOSSES, reporter, title), t, null);
        } else {
            chatter.queueReport(line("report.fallen", FALLEN, reporter, title, tally.fallen.size(),
                    String.join(", ", tally.fallen)), t, null);
        }
        brag(reporter, near, hitter != null ? hitter : killer, hitter != null, t + 3);
    }

    /** The soldier who did best says so, and someone answers. Only in bubbles: the facts are in chat already. */
    private static void brag(RecruitEntity reporter, List<RecruitEntity> near, @Nullable Score star, boolean byDamage, int t) {
        if (star == null) return;
        RecruitEntity starSoldier = near.stream().filter(r -> r.getUUID().equals(star.id)).findFirst().orElse(null);
        if (starSoldier == null) return;
        String title = Config.OWNER_TITLE.get();
        if (starSoldier == reporter) {
            // The one reporting did best: of course it did. Someone lower down has a word for that.
            reporter.getChatter().queue(line("report.self_brag." + tierName(reporter.getRank()), SELF_BRAGS, reporter,
                    title, "", "", "", "", whole(byDamage ? star.damage : star.kills)), t, null);
            List<RecruitEntity> lower = near.stream().filter(r -> r != reporter
                    && r.getRank().seniority() <= reporter.getRank().seniority()).toList();
            if (lower.isEmpty()) return;
            RecruitEntity heckler = lower.get(reporter.getRandom().nextInt(lower.size()));
            RecruitChatter.Relation relation = upOrPeer(heckler, reporter);
            heckler.getChatter().queue(line("report.self_brag_reply." + relation.name().toLowerCase(java.util.Locale.ROOT),
                    SELF_BRAG_REPLIES, heckler, RecruitChatter.talkArgs(heckler, reporter)), t + 3, reporter);
            return;
        }
        // A soldier below the reporter did best, and brags to them about it.
        String kind = byDamage ? "damage" : "kills";
        Object[] boast = withAmount(RecruitChatter.talkArgs(starSoldier, reporter), whole(byDamage ? star.damage : star.kills));
        starSoldier.getChatter().queue(line("report.brag." + kind + "." + tierName(starSoldier.getRank()), BRAGS,
                starSoldier, boast), t, reporter);
        RecruitChatter.Relation answer = RecruitChatter.Relation.of(reporter.getRank(), starSoldier.getRank());
        if (answer == RecruitChatter.Relation.UP) answer = RecruitChatter.Relation.PEER;
        reporter.getChatter().queue(line("report.brag_reply." + answer.name().toLowerCase(java.util.Locale.ROOT),
                BRAG_REPLIES, reporter, RecruitChatter.talkArgs(reporter, starSoldier)), t + 3, starSoldier);
        // Now and then a comrade has something to add.
        List<RecruitEntity> others = near.stream().filter(r -> r != reporter && r != starSoldier).toList();
        if (!others.isEmpty() && reporter.getRandom().nextBoolean()) {
            RecruitEntity teaser = others.get(reporter.getRandom().nextInt(others.size()));
            teaser.getChatter().queue(line("report.tease", TEASES, teaser, RecruitChatter.talkArgs(teaser, starSoldier)),
                    t + 6, starSoldier);
        }
    }

    private static RecruitChatter.Relation upOrPeer(RecruitEntity speaker, RecruitEntity listener) {
        RecruitChatter.Relation relation = RecruitChatter.Relation.of(speaker.getRank(), listener.getRank());
        return relation == RecruitChatter.Relation.DOWN ? RecruitChatter.Relation.PEER : relation;
    }

    private static Object[] withAmount(Object[] args, String amount) {
        Object[] out = java.util.Arrays.copyOf(args, args.length + 1);
        out[args.length] = amount;
        return out;
    }

    /** The lang key part for a rank's tier, such as {@code nco} or {@code officer}. */
    public static String tierName(Rank rank) {
        return rank.tier().name().toLowerCase(java.util.Locale.ROOT);
    }

    private static Component line(String key, int variants, RecruitEntity speaker, Object... args) {
        int n = 1 + speaker.getRandom().nextInt(variants);
        return Component.translatable("chatter.villagerarmy." + key + "." + n, args);
    }

    /** "Specialist Ann" */
    private static Component who(Score score) {
        return Component.translatable("chatter.villagerarmy.report.who", score.rank.address(), score.name);
    }

    private static String whole(float value) {
        return String.valueOf(Math.round(value));
    }

    /** "6 Zombie, 2 Skeleton and 1 Creeper", most first. */
    private static Component kindList(Map<EntityType<?>, Integer> kinds) {
        List<Map.Entry<EntityType<?>, Integer>> sorted = new ArrayList<>(kinds.entrySet());
        sorted.sort(Map.Entry.<EntityType<?>, Integer>comparingByValue().reversed());
        MutableComponent list = Component.empty();
        int shown = Math.min(sorted.size(), 5);
        for (int i = 0; i < shown; i++) {
            if (i > 0) list.append(i == shown - 1 && sorted.size() <= 5
                    ? Component.translatable("chatter.villagerarmy.report.and") : Component.literal(", "));
            Map.Entry<EntityType<?>, Integer> entry = sorted.get(i);
            list.append(Component.translatable("chatter.villagerarmy.report.kind", entry.getValue(), entry.getKey().getDescription()));
        }
        if (sorted.size() > 5) {
            int rest = sorted.stream().skip(5).mapToInt(Map.Entry::getValue).sum();
            list.append(Component.translatable("chatter.villagerarmy.report.others", rest));
        }
        return list;
    }

    @Nullable
    private static Score best(Tally tally, ToDoubleFunction<Score> by) {
        return tally.scores.values().stream().filter(s -> by.applyAsDouble(s) > 0.0D)
                .max(Comparator.comparingDouble(by)).orElse(null);
    }
}
