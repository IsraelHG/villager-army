package com.villagerarmy.army;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps score of each army's battles. A battle starts with the first blow one of a player's soldiers
 * lands or takes, and ends after 10 quiet seconds. While it lasts, each soldier collects points in
 * {@link Achievement}s (damage, kills, critical hits, shielding the commander...). When it ends, the
 * best get awards, every soldier's points are turned into merit by their weights, and the commander
 * gets a battle report.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class BattleTracker {
    /** Ten seconds without a blow ends the battle. */
    static final long QUIET_TICKS = 200L;
    /** Battles shorter than this, with fewer than two enemies down, get no report. */
    private static final long REPORT_MIN_TICKS = 100L;
    /** A battle this long counts as a long one. */
    static final long LONG_BATTLE_TICKS = 1200L;
    /** A soldier this close to its commander shields them from arrows just by standing there. */
    private static final double BODYGUARD_RANGE_SQR = 4.0D * 4.0D;
    /** Ending a battle with this share of health or less counts as holding on. */
    private static final float HELD_ON_HEALTH = 0.25F;

    private static final Map<UUID, Battle> BATTLES = new HashMap<>();

    private BattleTracker() {}

    /** One soldier's part in a battle. */
    static final class Fighter {
        final UUID id;
        String name = "";
        final Map<Achievement, Float> points = new EnumMap<>(Achievement.class);

        Fighter(UUID id) {
            this.id = id;
        }

        float points(Achievement achievement) {
            return points.getOrDefault(achievement, 0.0F);
        }
    }

    static final class Battle {
        final long start;
        long lastAction;
        int enemiesDown;
        final Map<UUID, Fighter> fighters = new LinkedHashMap<>();
        /** Enemies down, by kind. */
        final Map<net.minecraft.world.entity.EntityType<?>, Integer> kinds = new LinkedHashMap<>();
        /** Names of the soldiers who fell. */
        final List<String> fallen = new ArrayList<>();
        /** How often a soldier went down, and how often one was patched up. */
        int wounded;
        int saved;
        /** Whether the commander was around for any of it. */
        boolean witnessed;

        Battle(long now) {
            this.start = now;
            this.lastAction = now;
        }
    }

    /**
     * Gives a soldier points in a deed during its army's current battle, starting one if needed.
     * Merit is handed out when the battle ends.
     */
    public static void record(RecruitEntity recruit, Achievement deed, float points) {
        if (points <= 0.0F || deed.kind() != Achievement.Kind.DEED) return;
        Fighter fighter = fighter(recruit);
        if (fighter != null) fighter.points.merge(deed, points, Float::sum);
    }

    @Nullable
    private static Fighter fighter(RecruitEntity recruit) {
        UUID owner = recruit.getOwnerUUID();
        if (owner == null || !recruit.isHired() || !(recruit.level() instanceof ServerLevel level)) return null;
        long now = level.getServer().overworld().getGameTime();
        Battle battle = BATTLES.computeIfAbsent(owner, o -> new Battle(now));
        battle.lastAction = now;
        if (!battle.witnessed) {
            Player commander = recruit.getOwner();
            battle.witnessed = commander != null && commander.distanceToSqr(recruit) <= AwayReport.AWAY * AwayReport.AWAY;
        }
        Fighter fighter = battle.fighters.computeIfAbsent(recruit.getUUID(), Fighter::new);
        fighter.name = recruit.getDisplayName().getString();
        return fighter;
    }

    /** Called when a soldier lands a critical hit. */
    public static void recordCrit(RecruitEntity recruit) {
        record(recruit, Achievement.CRIT, 1.0F);
    }

    /** Counts a soldier going down. */
    public static void recordWounded(RecruitEntity recruit) {
        if (fighter(recruit) != null) BATTLES.get(recruit.getOwnerUUID()).wounded++;
    }

    /** Counts a wounded soldier getting back up. After the battle has ended there's nothing left to count. */
    public static void recordSaved(RecruitEntity recruit) {
        Battle battle = recruit.getOwnerUUID() == null ? null : BATTLES.get(recruit.getOwnerUUID());
        if (battle != null) battle.saved++;
    }

    /** Records damage dealt by soldiers, and counts soldiers who are hit as fighting. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getAmount() <= 0.0F) return;
        if (event.getSource().getEntity() instanceof RecruitEntity recruit && !recruit.isAlliedTo(victim)) {
            record(recruit, Achievement.DAMAGE, Math.min(event.getAmount(), victim.getHealth()));
        }
        if (victim instanceof RecruitEntity recruit && recruit.isHired()) {
            fighter(recruit); // being hit counts as fighting too
            if (event.getSource().getDirectEntity() instanceof Projectile arrow && aimedAtOwner(recruit, arrow)) {
                record(recruit, Achievement.SHIELDED_COMMANDER, 1.0F);
            }
        }
    }

    /** Records shield blocks, and arrows a soldier stopped on the way to its commander. */
    @SubscribeEvent
    public static void onShieldBlock(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof RecruitEntity recruit) || !recruit.isHired()) return;
        record(recruit, Achievement.BLOCK, 1.0F);
        if (event.getDamageSource().getDirectEntity() instanceof Projectile arrow && aimedAtOwner(recruit, arrow)) {
            record(recruit, Achievement.SHIELDED_COMMANDER, 1.0F);
        }
    }

    /** Records kills, the kind of enemy killed, and soldiers who fell. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;
        if (victim instanceof RecruitEntity fallen && fallen.isHired() && fighter(fallen) != null) {
            BATTLES.get(fallen.getOwnerUUID()).fallen.add(fallen.getRank().address().getString() + " " + fallen.getBaseName());
        }
        if (!(event.getSource().getEntity() instanceof RecruitEntity recruit) || !recruit.isHired()) return;
        if (recruit.isAlliedTo(victim)) return;
        record(recruit, Achievement.KILL, 1.0F);
        record(recruit, Achievement.STRONG_FOE, victim.getMaxHealth() / 20.0F);
        if (com.villagerarmy.registry.ModTags.isDangerous(victim)) record(recruit, Achievement.DANGEROUS_FOE, 1.0F);
        Battle battle = recruit.getOwnerUUID() == null ? null : BATTLES.get(recruit.getOwnerUUID());
        if (battle != null) {
            battle.enemiesDown++;
            battle.kinds.merge(victim.getType(), 1, Integer::sum);
        }
        if (victim instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            if (target instanceof Player player && recruit.isOwnedBy(player)) {
                record(recruit, Achievement.DEFENDED_COMMANDER, 1.0F);
            } else if (target instanceof RecruitEntity comrade && comrade != recruit
                    && recruit.getOwnerUUID() != null && recruit.getOwnerUUID().equals(comrade.getOwnerUUID())) {
                record(recruit, Achievement.COVERED_COMRADE, 1.0F);
            }
        }
    }

    /** Whether an arrow was shot by something after the recruit's commander, or flew at them up close. */
    private static boolean aimedAtOwner(RecruitEntity recruit, Projectile arrow) {
        Player owner = recruit.getOwner();
        if (owner == null || arrow.getOwner() == owner) return false;
        if (arrow.getOwner() instanceof Mob shooter && shooter.getTarget() == owner) return true;
        return recruit.distanceToSqr(owner) < BODYGUARD_RANGE_SQR;
    }

    /** Ends battles that have gone quiet, hands out merit and awards, and sends the report. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BATTLES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % 20 != 0) return;
        Iterator<Map.Entry<UUID, Battle>> it = BATTLES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Battle> entry = it.next();
            if (now - entry.getValue().lastAction < QUIET_TICKS && now >= entry.getValue().lastAction) continue;
            it.remove();
            finish(server, entry.getKey(), entry.getValue());
        }
    }

    /** Battles don't carry on into the next world, but what the soldiers earned in them is still theirs. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        finishAll(event.getServer());
    }

    /** Ends every battle straight away. */
    public static void finishAll(MinecraftServer server) {
        Map<UUID, Battle> ended = new HashMap<>(BATTLES);
        BATTLES.clear();
        ended.forEach((owner, battle) -> finish(server, owner, battle));
    }

    // ---------------------------------------------------------------- the end of a battle

    static void finish(MinecraftServer server, UUID owner, Battle battle) {
        List<Fighter> fighters = new ArrayList<>(battle.fighters.values());
        if (fighters.isEmpty()) return;
        long duration = Math.max(0L, battle.lastAction - battle.start);

        // Deeds that depend on the battle as a whole.
        for (Fighter fighter : fighters) {
            fighter.points.put(Achievement.FOUGHT, 1.0F);
            if (duration >= LONG_BATTLE_TICKS) fighter.points.put(Achievement.LONG_BATTLE, 1.0F);
            RecruitEntity recruit = find(server, fighter.id);
            if (recruit != null && recruit.isAlive() && recruit.getHealth() <= recruit.getMaxHealth() * HELD_ON_HEALTH) {
                fighter.points.put(Achievement.HELD_ON, 1.0F);
            }
        }

        // Awards.
        Map<Achievement, Fighter> winners = new EnumMap<>(Achievement.class);
        for (Achievement award : Achievement.values()) {
            if (award.kind() != Achievement.Kind.AWARD || award.rankedBy() == null) continue;
            if (fighters.size() < 2 && !award.soloAllowed()) continue;
            Fighter best = best(fighters, award.rankedBy(), award.minimum());
            if (best != null) {
                best.points.put(award, 1.0F);
                winners.put(award, best);
            }
        }

        // The soldier who did best has a word to say about it.
        fighters.stream()
                .max(java.util.Comparator.comparingInt(f -> Achievement.meritFor(f.points)))
                .map(f -> find(server, f.id))
                .filter(r -> r != null && r.isAlive())
                .ifPresent(r -> r.getChatter().sayNow(com.villagerarmy.entity.RecruitChatter.Topic.BATTLE_OVER));

        // Merit, and the lifetime record.
        for (Fighter fighter : fighters) {
            RecruitEntity recruit = find(server, fighter.id);
            if (recruit == null || !recruit.isAlive()) continue;
            ServiceRecord record = recruit.getServiceRecord();
            record.addMerit(Achievement.meritFor(fighter.points));
            fighter.points.forEach(record::addTotal);
        }

        // Fought without the commander: the soldiers tell them about it when they're back.
        if (AwayReport.commanderAway(server, owner, battle)) {
            AwayReport.add(server, owner, battle);
            return;
        }

        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player == null || !Config.BATTLE_REPORTS.get()) return;
        if (duration < REPORT_MIN_TICKS && battle.enemiesDown < 2) return;
        player.sendSystemMessage(Component.translatable("report.villagerarmy.header", formatDuration(duration),
                battle.enemiesDown, fighters.size()).withStyle(ChatFormatting.GOLD));
        if (battle.wounded > 0) {
            player.sendSystemMessage(Component.translatable("report.villagerarmy.wounded", battle.wounded, battle.saved,
                    battle.fallen.size()).withStyle(ChatFormatting.GRAY));
        }
        winners.forEach((award, winner) -> player.sendSystemMessage(Component.translatable(
                "report.villagerarmy.award." + award.id(), winner.name,
                String.valueOf(Math.round(winner.points(award.rankedBy())))).withStyle(ChatFormatting.GRAY)));
    }

    /** The fighter with the most points in an achievement, if it reaches {@code minimum} and nobody ties it. */
    @Nullable
    static Fighter best(List<Fighter> fighters, Achievement by, float minimum) {
        Fighter best = null;
        boolean tied = false;
        for (Fighter fighter : fighters) {
            float points = fighter.points(by);
            if (best == null || points > best.points(by)) {
                best = fighter;
                tied = false;
            } else if (points == best.points(by)) {
                tied = true;
            }
        }
        return best == null || tied || best.points(by) < minimum ? null : best;
    }

    static String formatDuration(long ticks) {
        long seconds = ticks / 20L;
        return seconds >= 60L ? (seconds / 60L) + "m " + (seconds % 60L) + "s" : seconds + "s";
    }

    @Nullable
    static RecruitEntity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof RecruitEntity recruit) return recruit;
        }
        return null;
    }
}
