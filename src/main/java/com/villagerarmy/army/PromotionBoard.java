package com.villagerarmy.army;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Decides promotions. Once a minute it sits for every online player's army and, best record first,
 * looks at each soldier who has earned the next rank (everything {@link PromotionRequirements} lists):
 * <ul>
 *   <li>if the army has a free slot at that rank, the soldier is promoted;</li>
 *   <li>if not, but the soldier's whole career clearly beats the weakest one among those holding that rank,
 *       the two swap: the one who was outperformed steps down a rank and the challenger takes it.</li>
 * </ul>
 * Careers are compared by merit: everything a soldier has done since it was hired, not just lately.
 * <p>
 * A Sergeant or above with two skills in its specialty can be appointed a warrant officer, and one
 * with the record for it commissioned; a commission comes first. For ranks that need the commander's
 * approval (senior ranks by default, or all of them with {@code promotionsNeedApproval}), the board only
 * tells the commander who is ready, and nobody takes such a rank by outperforming its holder.
 * <p>
 * Each soldier changes rank at most once per sitting. The commander can also promote a soldier
 * personally (with half the merit, but every other requirement and the slot rules) or demote one, from its screen.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class PromotionBoard {
    static final long REVIEW_TICKS = 1200L;
    /** A challenger needs this many times the merit of the rank holder... */
    static final float OUTPERFORM_RATIO = 1.1F;
    /** ...and at least this many points more. */
    static final int OUTPERFORM_MARGIN = 20;
    /** A commander's own pick needs only this share of the merit. */
    static final float COMMANDER_MERIT_SHARE = 0.5F;
    /** Skills in its first specialty a soldier needs to be appointed a warrant officer. */
    public static final int WARRANT_SKILLS = 2;

    /** Why a soldier can't move up yet. */
    public enum Hold { NONE, TOP, MERIT, LEVEL, SERVICE, GRADE, BATTLES, TRAINING, LEADERSHIP, AWARDS, DANGEROUS, FORM, RECORD, NO_SLOT }

    private PromotionBoard() {}

    /** Sits a board for every online player's army once a minute. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (server.overworld().getGameTime() % REVIEW_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            review(server, player.getUUID());
        }
    }

    /** Every loaded soldier of this commander. */
    static List<RecruitEntity> soldiersOf(MinecraftServer server, UUID owner) {
        List<RecruitEntity> soldiers = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            soldiers.addAll(level.getEntities(ModEntities.RECRUIT.get(),
                    r -> r.isAlive() && owner.equals(r.getOwnerUUID())));
        }
        return soldiers;
    }

    /** One sitting of the board for one army. */
    public static void review(MinecraftServer server, UUID owner) {
        review(server, owner, true);
    }

    /**
     * Reviews one army.
     *
     * @param askFirst whether promotions that need the commander's approval wait for it
     */
    public static void review(MinecraftServer server, UUID owner, boolean askFirst) {
        List<RecruitEntity> soldiers = soldiersOf(server, owner);
        if (soldiers.isEmpty()) return;
        ArmyData army = ArmyData.get(server);
        long now = ServiceRecord.clock(server.overworld());
        for (RecruitEntity soldier : soldiers) {
            ServiceRecord record = soldier.getServiceRecord();
            record.startIfUnknown(now);
            record.catchUpDays(now);
            army.enlist(owner, soldier.getUUID(), soldier.getRank());
            ArmyRoster.remember(soldier);
        }

        soldiers.sort(Comparator.comparingInt((RecruitEntity r) -> r.getServiceRecord().merit()).reversed());
        Set<UUID> changed = new HashSet<>();
        for (RecruitEntity candidate : soldiers) {
            if (changed.contains(candidate.getUUID())) continue;
            Rank next = targetOf(candidate, army, now, 1.0F);
            Hold hold = check(candidate, army, now, 1.0F);
            if (askFirst && next != null && PromotionRequirements.needsApproval(next)) {
                if (hold == Hold.NONE) announceReady(candidate, next);
            } else if (hold == Hold.NONE) {
                promote(candidate, next, null);
                changed.add(candidate.getUUID());
            } else if (hold == Hold.NO_SLOT) {
                RecruitEntity holder = weakestHolder(soldiers, next, changed, now);
                if (holder != null && outperforms(candidate, holder)) {
                    Rank lower = candidate.getRank();
                    demote(holder, lower, candidate);
                    promote(candidate, next, holder);
                    changed.add(candidate.getUUID());
                    changed.add(holder.getUUID());
                }
            }
        }
    }

    /** Who has been announced as ready, and for which rank, so the commander hears it once. */
    private static final java.util.Map<UUID, Rank> ANNOUNCED = new java.util.HashMap<>();

    /**
     * For a rank that waits for the commander (see {@link PromotionRequirements#needsApproval}), the
     * board only tells the commander, once, that the soldier has earned it; the commander makes the
     * promotion from the soldier's screen.
     */
    static void announceReady(RecruitEntity candidate, Rank next) {
        if (ANNOUNCED.get(candidate.getUUID()) == next) return;
        if (ANNOUNCED.size() > 4096) ANNOUNCED.clear();
        ANNOUNCED.put(candidate.getUUID(), next);
        tellOwner(candidate, Component.translatable("message.villagerarmy.ready", candidate.getBaseName(),
                rankName(next), next.payGradeLabel()).withStyle(ChatFormatting.GOLD));
    }

    /**
     * What stands between a soldier and its next rank, or {@link Hold#NONE} if nothing does.
     *
     * @param meritShare share of the rank's merit needed (1 for the board, less for the commander's pick)
     */
    public static Hold check(RecruitEntity soldier, ArmyData army, long now, float meritShare) {
        Rank next = targetOf(soldier, army, now, meritShare);
        if (next == null) return Hold.TOP;
        return checkFor(soldier, next, army, now, meritShare);
    }

    /**
     * The rank a soldier is up for: a commission, for a Sergeant or above who has earned one outright,
     * otherwise the next rank on its ladder (or the commission, once the enlisted ranks run out).
     */
    public static Rank targetOf(RecruitEntity soldier, ArmyData army, long now, float meritShare) {
        Rank rank = soldier.getRank();
        if (rank.canBeCommissioned()
                && checkFor(soldier, Rank.SECOND_LIEUTENANT, army, now, meritShare) == Hold.NONE) {
            return Rank.SECOND_LIEUTENANT;
        }
        if (canBeAppointedWarrant(soldier)
                && checkFor(soldier, Rank.WARRANT_OFFICER_1, army, now, meritShare) == Hold.NONE) {
            return Rank.WARRANT_OFFICER_1;
        }
        return rank.displayNext();
    }

    /** A Sergeant or above with two skills in its first specialty may be appointed a warrant officer. */
    public static boolean canBeAppointedWarrant(RecruitEntity soldier) {
        if (!com.villagerarmy.Config.WARRANT_OFFICERS.get() || !soldier.getRank().canBeAppointedWarrant()) return false;
        com.villagerarmy.entity.skill.Training training = soldier.getTraining();
        return training.skillsIn(training.primary()) >= WARRANT_SKILLS;
    }

    private static Hold checkFor(RecruitEntity soldier, Rank next, ArmyData army, long now, float meritShare) {
        PromotionRequirements.Check unmet = PromotionRequirements.firstUnmet(PromotionRequirements.of(soldier, next, now, meritShare));
        if (unmet != null) return unmet.kind().hold();
        UUID owner = soldier.getOwnerUUID();
        if (owner == null || !army.hasSlot(owner, next)) return Hold.NO_SLOT;
        return Hold.NONE;
    }

    /** Among loaded holders of a rank, the one with the least merit who has held it at least a day. */
    @Nullable
    static RecruitEntity weakestHolder(List<RecruitEntity> soldiers, Rank rank, Set<UUID> changed, long now) {
        RecruitEntity weakest = null;
        for (RecruitEntity soldier : soldiers) {
            if (soldier.getRank() != rank || changed.contains(soldier.getUUID())) continue;
            if (soldier.getServiceRecord().daysInGrade(now) < 1) continue;
            if (weakest == null || soldier.getServiceRecord().merit() < weakest.getServiceRecord().merit()) weakest = soldier;
        }
        return weakest;
    }

    /** Whether a soldier has clearly done more over its whole career than the one holding the rank. */
    static boolean outperforms(RecruitEntity challenger, RecruitEntity holder) {
        int merit = challenger.getServiceRecord().merit();
        int toBeat = holder.getServiceRecord().merit();
        return merit >= toBeat * OUTPERFORM_RATIO && merit >= toBeat + OUTPERFORM_MARGIN;
    }

    // ---------------------------------------------------------------- changing rank

    /** Promotes, with a little ceremony, and tells the commander. */
    static void promote(RecruitEntity soldier, Rank rank, @Nullable RecruitEntity replaced) {
        soldier.setRank(rank);
        if (soldier.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, soldier.getX(), soldier.getY() + 2.2D, soldier.getZ(),
                    12, 0.4D, 0.3D, 0.4D, 0.0D);
        }
        soldier.playSound(SoundEvents.PLAYER_LEVELUP, 0.8F, 1.2F);
        soldier.getChatter().onPromoted();
        if (replaced == null) {
            tellOwner(soldier, Component.translatable("message.villagerarmy.promoted", soldier.getBaseName(),
                    Component.translatable(rank.translationKey()), rank.payGradeLabel()).withStyle(ChatFormatting.GOLD));
        }
    }

    /** Steps a soldier down a rank; if a challenger outperformed it, says so. */
    static void demote(RecruitEntity soldier, Rank rank, @Nullable RecruitEntity challenger) {
        Rank old = soldier.getRank();
        soldier.setRank(rank);
        soldier.getServiceRecord().onDemoted(ServiceRecord.clock(soldier.level()));
        soldier.getChatter().sayNow(com.villagerarmy.entity.RecruitChatter.Topic.DEMOTED);
        if (challenger != null) {
            tellOwner(soldier, Component.translatable("message.villagerarmy.outperformed", challenger.getBaseName(),
                    soldier.getBaseName(), Component.translatable(old.translationKey()),
                    Component.translatable(rank.translationKey()), challenger.getServiceRecord().merit(),
                    soldier.getServiceRecord().merit()).withStyle(ChatFormatting.GOLD));
        }
    }

    private static void tellOwner(RecruitEntity soldier, Component message) {
        if (soldier.getOwner() instanceof ServerPlayer owner) owner.sendSystemMessage(message);
    }

    // ---------------------------------------------------------------- the commander's own decisions

    /** The commander promotes a soldier personally. Returns whether it happened; explains if not. */
    public static boolean commanderPromote(ServerPlayer player, RecruitEntity soldier) {
        MinecraftServer server = player.getServer();
        if (server == null || !soldier.isOwnedBy(player)) return false;
        ArmyData army = ArmyData.get(server);
        long now = ServiceRecord.clock(server.overworld());
        ServiceRecord record = soldier.getServiceRecord();
        record.startIfUnknown(now);
        record.catchUpDays(now);
        army.enlist(player.getUUID(), soldier.getUUID(), soldier.getRank());

        Rank next = targetOf(soldier, army, now, COMMANDER_MERIT_SHARE);
        Hold hold = check(soldier, army, now, COMMANDER_MERIT_SHARE);
        String name = soldier.getBaseName();
        Component reason = switch (hold) {
            case NONE -> null;
            case TOP -> Component.translatable("message.villagerarmy.promote.top", name);
            case MERIT -> Component.translatable("message.villagerarmy.promote.merit", name, rankName(next),
                    record.merit(), (int) Math.ceil(next.meritRequired() * COMMANDER_MERIT_SHARE));
            case LEVEL -> Component.translatable("message.villagerarmy.promote.level", name, next.levelRequired(),
                    soldier.getExperienceLevel());
            case SERVICE -> Component.translatable("message.villagerarmy.promote.service", name,
                    next.daysInServiceRequired(), rankName(next), record.daysInService(now));
            case GRADE -> Component.translatable("message.villagerarmy.promote.grade", name,
                    next.daysInGradeRequired(), rankName(soldier.getRank()), record.daysInGrade(now));
            case BATTLES, TRAINING, LEADERSHIP, AWARDS, DANGEROUS, FORM, RECORD -> unmetReason(soldier, next, now);
            case NO_SLOT -> Component.translatable("message.villagerarmy.promote.slot", rankName(next),
                    army.armySize(player.getUUID()), next.slots(army.armySize(player.getUUID())));
        };
        if (reason != null) {
            player.sendSystemMessage(reason.copy().withStyle(ChatFormatting.RED));
            return false;
        }
        promote(soldier, next, null);
        return true;
    }

    /** "Harold isn't ready for Sergeant: Battles fought 4/12", from the first requirement not met. */
    private static Component unmetReason(RecruitEntity soldier, Rank next, long now) {
        PromotionRequirements.Check unmet = PromotionRequirements.firstUnmet(
                PromotionRequirements.of(soldier, next, now, COMMANDER_MERIT_SHARE));
        Component detail = unmet == null ? Component.empty()
                : Component.translatable(unmet.kind().translationKey(), unmet.have(), unmet.need());
        return Component.translatable("message.villagerarmy.promote.unmet", soldier.getBaseName(), rankName(next), detail);
    }

    /** The commander demotes a soldier one rank. */
    public static boolean commanderDemote(ServerPlayer player, RecruitEntity soldier) {
        if (!soldier.isOwnedBy(player)) return false;
        Rank lower = soldier.getRank().demotion();
        if (lower == null) {
            player.sendSystemMessage(Component.translatable("message.villagerarmy.demote.bottom", soldier.getBaseName())
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        demote(soldier, lower, null);
        player.sendSystemMessage(Component.translatable("message.villagerarmy.demoted", soldier.getBaseName(),
                rankName(lower)).withStyle(ChatFormatting.GOLD));
        return true;
    }

    private static Component rankName(Rank rank) {
        return Component.translatable(rank.translationKey());
    }
}
