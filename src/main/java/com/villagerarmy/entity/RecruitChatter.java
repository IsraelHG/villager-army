package com.villagerarmy.entity;

import com.villagerarmy.Config;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides when a recruit says something on its own: an idle remark now and then, and a line when
 * something happens (spotting an enemy, a kill, eating, getting badly hurt, running out of food or
 * arrows, levelling up). Lines live in the language file as {@code chatter.villagerarmy.<topic>.<n>}.
 *
 * <p>Lines show as speech bubbles. Only what the commander needs to know (low health, stuck, no weapon, food
 * or arrows and the like) also goes to chat, whatever the rank, so small talk never buries it.
 *
 * <p>Soldiers also talk to each other: short conversations of three lines, two soldiers taking turns
 * ({@code conversation.villagerarmy.<n>.1} to {@code .3}), and a word back and forth whenever they
 * hand each other food or arrows.
 *
 * <p>Two limits keep it from getting noisy: each recruit waits a while between lines, and a whole
 * army shares a short gap, so ten soldiers don't all shout at once.
 */
public final class RecruitChatter {
    /**
     * What a line is about, and how many variants the language file has for it. A new topic needs
     * its lines in the lang file as {@code chatter.villagerarmy.<topic>.1} and up; a test checks they're all there.
     */
    public enum Topic {
        IDLE(30), NIGHT(10), RAIN(6), FOLLOW(12), PATROL(12), HOLD(12), FOR_HIRE(10),
        ATTACK(14), AREA_ATTACK(6), PROTECT(6), KILL(12), BATTLE_OVER(8), EAT(10), HURT(10), NO_FOOD(5), NO_AMMO(5),
        LEVEL_UP(6), HIRED(8), PROMOTED(8), DEMOTED(4),
        LEAP(5), STUCK(5), WEAPON_BROKE(5), NO_WEAPON(6), NEW_WEAPON(5),
        LOW_HEALTH(6), SHARE_FOOD(6), THANKS_FOOD(6), SHARE_ARROWS(6), THANKS_ARROWS(6),
        VILLAGE(14), VILLAGE_NIGHT(8), GUARD(8), QUIVER_RELOAD(8), DROP_WEAPON(6),
        NEW_ARMOR(8), TO_COMMANDER(8), DISCARD_GEAR(8),
        // Said to a comrade after a trade up the ranks.
        WORST_GEAR(12), BEST_GEAR(10),
        // Said to a comrade: the line depends on whether the comrade outranks the speaker.
        GIVE_WEAPON(5, Relation.values()), THANKS_WEAPON(5, Relation.values()),
        HAND_UP(6, Relation.UP, Relation.PEER), ACCEPT_UP(6, Relation.DOWN, Relation.PEER),
        GIVE_ARMOR(6, Relation.values()), THANKS_ARMOR(6, Relation.values()),
        ARMOR_UP(8, Relation.UP, Relation.PEER), ARMOR_ACCEPT(8, Relation.DOWN, Relation.PEER),
        WORST_GEAR_REPLY(10, Relation.DOWN, Relation.PEER),
        // Food: found in a chest, passed up or down the ranks, and thrown out.
        FOUND_FOOD(10), TOSS_FOOD(10), FOOD_UP(8, Relation.UP, Relation.PEER), FOOD_ACCEPT(8, Relation.DOWN, Relation.PEER),
        FOOD_DOWN(8, Relation.DOWN, Relation.PEER), LEFTOVERS(10, Relation.UP, Relation.PEER),
        // Rank abilities and skills.
        RALLY(8), FOCUS(6), HORN_CALL(6), HEAL(8), REPAIR(6), LAMP(5), LEARNED(8), SPECIALTY_CHOSEN(6),
        SKILL_READY(6), SPECIALTY_READY(6),
        // Patrol routes.
        ROUTE_START(8), ROUTE_ROUND(8), ROUTE_RESUME(6), ROUTE_DONE(5), ROUTE_OFF_DUTY(6), ROUTE_ON_DUTY(6), ROUTE_LOST(5),
        // Supplies.
        RESTOCK(6), STORE_EXTRA(6), UPKEEP_EMPTY(5), ARMORY_DRAW(8), ARMORY_STORE(8), SUPPLY_START(6), SUPPLY_LOAD(8), SUPPLY_DROP(10),
        SUPPLY_OUT(5), SUPPLY_STUCK(5),
        // Wounded soldiers and the ones who help them. Most of these are said to a comrade.
        DOWN(10), CALL_MEDIC(10), MEDIC_COMING(10), RESCUE_COMING(8), DRAGGING(8), PATCHING(10), PATCHED_UP(12),
        THANKS_COMMANDER(8), THANKS_BANDAGE(6), LOST(8), NO_BANDAGES(5);

        private final int variants;
        /** For lines said to a comrade, the relations there are lines for; empty for everything else. */
        private final Relation[] relations;

        Topic(int variants, Relation... relations) {
            this.variants = variants;
            this.relations = relations;
        }

        public Relation[] relations() {
            return relations;
        }

        /** The key for a line said to a comrade, for topics that depend on rank. */
        public String key(Relation relation, int variant) {
            return "chatter.villagerarmy." + name().toLowerCase(Locale.ROOT) + "." + relation.name().toLowerCase(Locale.ROOT)
                    + "." + variant;
        }

        /** Lines worth saying whoever else is talking: these don't wait their turn. */
        public boolean important() {
            return switch (this) {
                case NO_FOOD, NO_AMMO, STUCK, WEAPON_BROKE, NO_WEAPON, LOW_HEALTH, PROMOTED, DEMOTED, TO_COMMANDER,
                        SKILL_READY, SPECIALTY_READY, ROUTE_LOST, UPKEEP_EMPTY, SUPPLY_OUT, SUPPLY_STUCK -> true;
                default -> false;
            };
        }

        /**
         * Lines the owner needs to know about, which also go to chat. A promotion or demotion has a message of its
         * own there already, and handing over gear is plain to see.
         */
        public boolean goesToChat() {
            return important() && this != PROMOTED && this != DEMOTED && this != TO_COMMANDER;
        }

        public int variants() {
            return variants;
        }

        public String key(int variant) {
            return "chatter.villagerarmy." + name().toLowerCase(Locale.ROOT) + "." + variant;
        }
    }

    /** How a speaker stands with whoever it's talking to. */
    public enum Relation {
        /** Talking to a higher tier: Sergeant, Corporal, Staff Sergeant and so on. */
        UP,
        /** Talking to someone of the same tier. */
        PEER,
        /** Talking to a lower tier. */
        DOWN;

        public static Relation of(Rank speaker, Rank listener) {
            int diff = listener.tier().compareTo(speaker.tier());
            return diff > 0 ? UP : diff < 0 ? DOWN : PEER;
        }
    }

    /** Conversations for each pair of tiers (who starts, who answers). */
    public static final int RANK_TALKS = 12;
    /** Remarks for each tier when the commander walks up. */
    public static final int COMMANDER_LINES = 15;
    /** Lines for each rank when its detachment rejoins the army. */
    public static final int ARRIVALS = 6;
    /** Answers to an arrival, by how the one answering stands with the one arriving. */
    public static final int ARRIVAL_REPLIES = 10;
    /** Things each rank says when it's in charge of a group, each with its own answer. */
    public static final int LEADERSHIP = 8;
    /** Lines for each tier when the commander calls out its group. */
    public static final int GROUP_CALLS = 8;
    /** Answers from the rest of the group. */
    public static final int GROUP_CALL_REPLIES = 12;
    /** Lines for a soldier taking over the unit of a leader who fell. */
    public static final int TAKE_COMMAND = 8;
    /** The commander counts as arriving after being at least this far away... */
    private static final double COMMANDER_AWAY = 24.0D;
    /** ...and then coming this close. */
    private static final double COMMANDER_NEAR = 7.0D;
    /** One greeting per army this often at most. */
    private static final long COMMANDER_GAP = 2400L;
    private static final Map<UUID, Long> LAST_GREETING_BY_ARMY = new ConcurrentHashMap<>();

    private static final long ARMY_GAP_EVENT = 40L;
    private static final long ARMY_GAP_IDLE = 200L;
    /** Minimum gap between two event lines from the same recruit, in ticks. */
    private static final int OWN_GAP_EVENT = 160;
    private static final int UNSET = Integer.MIN_VALUE;
    /** How many conversations the language file has, each three lines long. */
    public static final int CONVERSATIONS = 50;
    private static final double CONVERSATION_RANGE = 6.0D;

    /** Last time anyone in an army spoke, by owner (or the recruit itself while it's for hire). */
    private static final Map<UUID, Long> LAST_LINE_BY_ARMY = new ConcurrentHashMap<>();

    private final RecruitEntity recruit;
    private int idleCooldown;
    private int eventCooldown;
    @Nullable private LivingEntity lastTarget;
    private boolean warnedNoFood;
    private boolean warnedNoAmmo;
    private boolean warnedLowHealth;
    private boolean commanderAway = true;
    /** A line to say a few seconds from now: a reply in a conversation, or a thank-you. */
    private static final class Pending {
        final Component line;
        int seconds;
        /** Who it's said to; it's dropped if they wander off. */
        @Nullable final RecruitEntity partner;
        /** Reaches the commander in chat whatever the rank (reports). */
        final boolean important;

        Pending(Component line, int seconds, @Nullable RecruitEntity partner, boolean important) {
            this.line = line;
            this.seconds = seconds;
            this.partner = partner;
            this.important = important;
        }
    }

    /** Lines waiting their turn. A fight starting drops them all. */
    private final List<Pending> pending = new java.util.ArrayList<>();

    RecruitChatter(RecruitEntity recruit) {
        this.recruit = recruit;
        // Set on the first tick instead of here: the config isn't readable while the game is still loading.
        this.idleCooldown = UNSET;
    }

    private int nextIdleDelay() {
        int seconds = Config.CHATTER_SECONDS.get();
        if (seconds <= 0) return Integer.MAX_VALUE;
        // Anywhere from half to one and a half times the configured average.
        return seconds * 10 + recruit.getRandom().nextInt(seconds * 20 + 1);
    }

    /** Runs once a second from the recruit's tick. */
    void tickSecond() {
        if (idleCooldown == UNSET) idleCooldown = nextIdleDelay();
        if (eventCooldown > 0) eventCooldown = Math.max(0, eventCooldown - 20);

        if (warnedLowHealth && recruit.getHealth() > recruit.getMaxHealth() * 0.6F) warnedLowHealth = false;
        LivingEntity target = recruit.getTarget();
        tickPending(target);
        if (target != null && target != lastTarget && target.isAlive()) {
            if (recruit.getRandom().nextInt(3) == 0) event(Topic.ATTACK);
        }
        lastTarget = target;
        if (target == null) watchForCommander();

        if (idleCooldown != Integer.MAX_VALUE) idleCooldown -= 20;
        if (idleCooldown <= 0 && target == null && !recruit.isSleeping()) {
            if (recruit.getRandom().nextInt(3) == 0 && startConversation()) idleCooldown = nextIdleDelay();
            else if (say(idleTopic(), ARMY_GAP_IDLE)) idleCooldown = nextIdleDelay();
            else idleCooldown = 100; // someone else was talking; try again shortly
        }
    }

    private Topic idleTopic() {
        if (!recruit.isHired()) {
            // Village soldiers talk about village life, and now and then tout for work.
            int roll = recruit.getRandom().nextInt(10);
            if (roll < 4) return Topic.FOR_HIRE;
            return recruit.level().isNight() ? Topic.VILLAGE_NIGHT : Topic.VILLAGE;
        }
        boolean flavour = recruit.getRandom().nextInt(5) < 2;
        if (flavour && recruit.level().isRainingAt(recruit.blockPosition().above())) return Topic.RAIN;
        if (flavour && recruit.level().isNight()) return Topic.NIGHT;
        MovementMode mode = recruit.getMode();
        if (!flavour) {
            if (mode == MovementMode.PATROL) return Topic.PATROL;
            if (mode == MovementMode.FOLLOW) return Topic.FOLLOW;
            if (mode == MovementMode.HOLD) return Topic.HOLD;
        }
        return Topic.IDLE;
    }

    /**
     * When the commander walks up after being away, someone says so: a Private sounds the alarm, a
     * Sergeant tells everyone to look sharp, a senior NCO reports in. One soldier per army at a time.
     */
    private void watchForCommander() {
        if (!recruit.isHired()) return;
        net.minecraft.world.entity.player.Player owner = recruit.getOwner();
        if (owner == null || owner.isSpectator()) {
            commanderAway = true;
            return;
        }
        double distance = owner.distanceToSqr(recruit);
        if (distance > COMMANDER_AWAY * COMMANDER_AWAY) {
            commanderAway = true;
            return;
        }
        if (!commanderAway || distance > COMMANDER_NEAR * COMMANDER_NEAR || !recruit.hasLineOfSight(owner)) return;
        commanderAway = false;
        // A report of what happened while they were away does the greeting instead.
        if (com.villagerarmy.army.AwayReport.hasReport(recruit.getServer(), owner.getUUID())) return;
        long now = recruit.level().getGameTime();
        Long last = LAST_GREETING_BY_ARMY.get(armyOf());
        if (last != null && now - last < COMMANDER_GAP && now >= last) return;
        if (!armyQuiet(ARMY_GAP_EVENT)) return;
        if (LAST_GREETING_BY_ARMY.size() > 512) LAST_GREETING_BY_ARMY.clear();
        LAST_GREETING_BY_ARMY.put(armyOf(), now);
        recruit.getLookControl().setLookAt(owner);
        int variant = 1 + recruit.getRandom().nextInt(COMMANDER_LINES);
        sayLine(Component.translatable(commanderKey(recruit.getRank().tier(), variant), Config.OWNER_TITLE.get(),
                recruit.getRank().address(), recruit.getBaseName()), 0L);
    }

    /** Lang key for a line greeting the commander, by the speaker's tier. */
    public static String commanderKey(Rank.Tier tier, int variant) {
        return "chatter.villagerarmy.commander_near." + tier.name().toLowerCase(Locale.ROOT) + "." + variant;
    }

    /** Something happened worth a remark. Most events only sometimes get one. */
    public void event(Topic topic) {
        if (eventCooldown > 0) return;
        if (say(topic, ARMY_GAP_EVENT)) eventCooldown = OWN_GAP_EVENT;
    }

    /** Says a line on this topic now, if the recruit hasn't just spoken. Used for conversations. */
    public void sayNow(Topic topic) {
        if (say(topic, ARMY_GAP_EVENT)) idleCooldown = Math.max(idleCooldown, 200);
    }

    /**
     * Says a line straight away, however much everyone else is talking: a soldier that's down doesn't
     * wait its turn. {@code to} is the comrade it's said to, or null.
     */
    public void shout(Topic topic, @Nullable RecruitEntity to) {
        markSpoken();
        recruit.say(to == null ? line(topic, recruit.getRandom()) : lineTo(topic, to));
    }

    /** A random line on a topic, said to nobody in particular. */
    public static Component line(Topic topic, RandomSource random) {
        return Component.translatable(topic.key(1 + random.nextInt(topic.variants)), Config.OWNER_TITLE.get());
    }

    /** Sometimes remarks on a kill. */
    public void onKill() {
        if (recruit.getRandom().nextInt(3) == 0) event(Topic.KILL);
    }

    /** Sometimes remarks on eating. */
    public void onStartEating() {
        if (recruit.getRandom().nextInt(3) == 0) event(Topic.EAT);
    }

    /** Says something when badly hurt, once until healed. */
    public void onHurt() {
        if (!warnedLowHealth && recruit.getHealth() < recruit.getMaxHealth() * 0.3F) {
            // Badly hurt: always worth telling the commander, once until it heals up again.
            warnedLowHealth = true;
            say(Topic.LOW_HEALTH, ARMY_GAP_EVENT);
            return;
        }
        if (recruit.getHealth() < recruit.getMaxHealth() * 0.35F && recruit.getRandom().nextInt(2) == 0) event(Topic.HURT);
    }

    // ---------------------------------------------------------------- talking to each other

    /** Says {@code offer} now, and {@code partner} answers with {@code reply} a couple of seconds later. */
    public void exchange(Topic offer, RecruitEntity partner, Topic reply) {
        if (!offer.important() && !armyQuiet(ARMY_GAP_EVENT)) return;
        markSpoken();
        recruit.getLookControl().setLookAt(partner);
        recruit.say(lineTo(offer, partner));
        partner.getChatter().queue(partner.getChatter().lineTo(reply, recruit), 2, recruit);
    }

    /**
     * After handing gear up to {@code senior} and getting worse back: the lowest rank in the group
     * may grumble that it always gets the worst of everything (and hear about it), or the senior, if
     * it's the highest rank around, may remark on the privileges of rank.
     */
    public void afterHandUp(RecruitEntity senior, java.util.List<RecruitEntity> comrades) {
        boolean lowest = comrades.stream().noneMatch(recruit::outranks);
        boolean top = comrades.stream().noneMatch(c -> c != senior && c.outranks(senior)) && senior.outranks(recruit);
        if (lowest && recruit.getRandom().nextInt(2) == 0) {
            queue(lineTo(Topic.WORST_GEAR, senior), 5, senior);
            senior.getChatter().queue(senior.getChatter().lineTo(Topic.WORST_GEAR_REPLY, recruit), 8, recruit);
        } else if (top && recruit.getRandom().nextInt(3) == 0) {
            senior.getChatter().queue(senior.getChatter().lineTo(Topic.BEST_GEAR, recruit), 5, recruit);
        }
    }

    /**
     * A line on {@code topic} said to {@code listener}. Every line gets the same arguments: the
     * commander's title, how to address the listener ("Sergeant"), the speaker's own rank, then the
     * listener's name and the speaker's name.
     */
    Component lineTo(Topic topic, RecruitEntity listener) {
        int variant = 1 + recruit.getRandom().nextInt(topic.variants);
        String key = topic.relations.length == 0 ? topic.key(variant)
                : topic.key(relationTo(topic, listener), variant);
        return Component.translatable(key, talkArgs(listener));
    }

    private Relation relationTo(Topic topic, RecruitEntity listener) {
        Relation relation = Relation.of(recruit.getRank(), listener.getRank());
        for (Relation allowed : topic.relations) {
            if (allowed == relation) return relation;
        }
        return Relation.PEER;
    }

    private Object[] talkArgs(RecruitEntity listener) {
        return talkArgs(recruit, listener);
    }

    /** The arguments every line between two soldiers gets; see {@link #lineTo}. */
    public static Object[] talkArgs(RecruitEntity speaker, RecruitEntity listener) {
        return new Object[]{Config.OWNER_TITLE.get(), listener.getRank().address(), speaker.getRank().address(),
                listener.getBaseName(), speaker.getBaseName()};
    }

    private static String rankName(Rank rank) {
        return rank.name().toLowerCase(Locale.ROOT);
    }

    /**
     * This soldier leads a detachment back to the army and announces itself the way its rank would;
     * {@code host}, in charge of the group it joins, answers.
     */
    public void arrive(RecruitEntity host) {
        int n = 1 + recruit.getRandom().nextInt(ARRIVALS);
        recruit.getLookControl().setLookAt(host);
        queue(Component.translatable(arrivalKey(recruit.getRank(), n), talkArgs(host)), 1, host);
        Relation answer = Relation.of(host.getRank(), recruit.getRank());
        int r = 1 + recruit.getRandom().nextInt(ARRIVAL_REPLIES);
        host.getChatter().queue(Component.translatable(arrivalReplyKey(answer, r), talkArgs(host, recruit)), 4, recruit);
    }

    /** Lang key for the line a group's senior soldier says on rejoining the army. */
    public static String arrivalKey(Rank rank, int variant) {
        return "chatter.villagerarmy.arrive." + rankName(rank) + "." + variant;
    }

    /** Lang key for the main body's answer to an arrival, by how the two ranks compare. */
    public static String arrivalReplyKey(Relation relation, int variant) {
        return "chatter.villagerarmy.arrive_reply." + relation.name().toLowerCase(Locale.ROOT) + "." + variant;
    }

    /** This soldier, in charge of its group, says something a leader of its rank would, and {@code listener} answers. */
    public void lead(RecruitEntity listener) {
        if (!armyQuiet(ARMY_GAP_IDLE)) return;
        int n = 1 + recruit.getRandom().nextInt(LEADERSHIP);
        String key = leadKey(recruit.getRank(), n);
        queue(Component.translatable(key, talkArgs(listener)), 1, listener);
        listener.getChatter().queue(Component.translatable(key + ".reply", talkArgs(listener, recruit)), 4, recruit);
    }

    /** Lang key for a leadership line by a soldier of this rank. */
    public static String leadKey(Rank rank, int variant) {
        return "chatter.villagerarmy.lead." + rankName(rank) + "." + variant;
    }

    /**
     * The commander called out a group and this soldier, the highest rank in it, answers for it;
     * someone else in the group chimes in.
     */
    public void answerGroupCall(Component groupName, @Nullable RecruitEntity other) {
        int n = 1 + recruit.getRandom().nextInt(GROUP_CALLS);
        queue(Component.translatable(groupCallKey(recruit.getRank().tier(), n), Config.OWNER_TITLE.get(),
                recruit.getRank().address(), recruit.getBaseName(), groupName), 1, null);
        if (other != null) {
            int r = 1 + recruit.getRandom().nextInt(GROUP_CALL_REPLIES);
            Object[] args = java.util.Arrays.copyOf(talkArgs(other, recruit), 6);
            args[5] = groupName;
            other.getChatter().queue(Component.translatable("chatter.villagerarmy.group_called_reply." + r, args), 3, recruit);
        }
    }

    /** Lang key for the answer when the commander calls a group. */
    public static String groupCallKey(Rank.Tier tier, int variant) {
        return "chatter.villagerarmy.group_called." + tier.name().toLowerCase(Locale.ROOT) + "." + variant;
    }

    /** Starts a conversation with a comrade close by, if there is one. Returns whether it did. */
    private boolean startConversation() {
        if (!pending.isEmpty()) return false;
        RecruitEntity partner = conversationPartner();
        if (partner == null || partner.getChatter().isBusy()) return false;
        // Hired soldiers mostly talk the way their ranks talk to each other; the rest of the time, about anything.
        boolean byRank = recruit.isHired() && recruit.getRandom().nextInt(5) < 3;
        Rank.Tier mine = recruit.getRank().tier();
        Rank.Tier theirs = partner.getRank().tier();
        int n = 1 + recruit.getRandom().nextInt(byRank ? RANK_TALKS : CONVERSATIONS);
        Object[] toPartner = talkArgs(partner);
        Object[] toMe = partner.getChatter().talkArgs(recruit);
        Component first = Component.translatable(byRank ? rankTalkKey(mine, theirs, n, 1) : conversationKey(n, 1), toPartner);
        if (!sayLine(first, ARMY_GAP_IDLE)) return false;
        recruit.getLookControl().setLookAt(partner);
        partner.getChatter().queue(Component.translatable(byRank ? rankTalkKey(mine, theirs, n, 2) : conversationKey(n, 2), toMe), 3, recruit);
        queue(Component.translatable(byRank ? rankTalkKey(mine, theirs, n, 3) : conversationKey(n, 3), toPartner), 6, partner);
        return true;
    }

    /** A conversation started by a soldier of tier {@code from} with one of tier {@code to}. */
    public static String rankTalkKey(Rank.Tier from, Rank.Tier to, int conversation, int line) {
        return "rankchat.villagerarmy." + from.name().toLowerCase(Locale.ROOT) + "_" + to.name().toLowerCase(Locale.ROOT)
                + "." + conversation + "." + line;
    }

    /** Lang key for one line of a general conversation. */
    public static String conversationKey(int conversation, int line) {
        return "conversation.villagerarmy." + conversation + "." + line;
    }

    @Nullable
    private RecruitEntity conversationPartner() {
        List<RecruitEntity> near = recruit.level().getEntitiesOfClass(RecruitEntity.class,
                recruit.getBoundingBox().inflate(CONVERSATION_RANGE), this::sameArmy);
        return near.isEmpty() ? null : near.get(recruit.getRandom().nextInt(near.size()));
    }

    private boolean sameArmy(RecruitEntity other) {
        if (other == recruit || !other.isFit() || other.getTarget() != null || other.isSleeping()) return false;
        UUID mine = recruit.getOwnerUUID();
        return mine == null ? !other.isHired() : mine.equals(other.getOwnerUUID());
    }

    /** Says {@code line} in {@code seconds} seconds, to {@code partner} if given. */
    public void queue(Component line, int seconds, @Nullable RecruitEntity partner) {
        pending.add(new Pending(line, seconds, partner, false));
    }

    /** Like {@link #queue}, but the commander gets it in chat whatever the soldier's rank. */
    public void queueReport(Component line, int seconds, @Nullable RecruitEntity partner) {
        pending.add(new Pending(line, seconds, partner, true));
    }

    /** Whether this soldier has lines waiting to be said. */
    public boolean isBusy() {
        return !pending.isEmpty();
    }

    private void tickPending(@Nullable LivingEntity target) {
        if (pending.isEmpty()) return;
        if (target != null || recruit.isSleeping()) {
            pending.clear();
            return;
        }
        java.util.Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending next = it.next();
            boolean partnerGone = next.partner != null && (!next.partner.isFit()
                    || next.partner.distanceToSqr(recruit) > 16.0D * 16.0D);
            if (partnerGone) {
                it.remove();
                continue;
            }
            if (--next.seconds > 0) continue;
            it.remove();
            if (next.partner != null) recruit.getLookControl().setLookAt(next.partner);
            if (next.important) recruit.alert(next.line);
            else recruit.say(next.line);
            markSpoken();
        }
    }

    /** Says something on reaching a new level. */
    public void onLevelUp() {
        event(Topic.LEVEL_UP);
    }

    /** Says something on being promoted. */
    public void onPromoted() {
        eventCooldown = 0;
        event(Topic.PROMOTED);
    }

    /** Hungry with nothing to eat: a useful hint for the owner, said once until food turns up. */
    public void onNoFood() {
        if (warnedNoFood) return;
        warnedNoFood = true;
        eventCooldown = 0;
        event(Topic.NO_FOOD);
    }

    /** Says something on picking up food after running out. */
    public void onFoundFood() {
        warnedNoFood = false;
    }

    /** Tells the owner the recruit is out of arrows, once until it has some again. */
    public void onNoAmmo() {
        if (warnedNoAmmo) return;
        warnedNoAmmo = true;
        eventCooldown = 0;
        event(Topic.NO_AMMO);
    }

    /** Clears the out-of-arrows warning. */
    public void onHasAmmo() {
        warnedNoAmmo = false;
    }

    private UUID armyOf() {
        return recruit.isHired() && recruit.getOwnerUUID() != null ? recruit.getOwnerUUID() : recruit.getUUID();
    }

    /** Whether the army has been quiet long enough for another line. */
    private boolean armyQuiet(long armyGap) {
        long now = recruit.level().getGameTime();
        Long last = LAST_LINE_BY_ARMY.get(armyOf());
        return last == null || now - last >= armyGap || now < last;
    }

    private void markSpoken() {
        if (LAST_LINE_BY_ARMY.size() > 512) LAST_LINE_BY_ARMY.clear();
        LAST_LINE_BY_ARMY.put(armyOf(), recruit.level().getGameTime());
    }

    private boolean say(Topic topic, long armyGap) {
        // Important lines always get through; everything else waits its turn.
        if (!topic.important() && !armyQuiet(armyGap)) return false;
        markSpoken();
        int variant = 1 + recruit.getRandom().nextInt(topic.variants);
        Component line = Component.translatable(topic.key(variant), Config.OWNER_TITLE.get());
        if (topic.goesToChat()) recruit.alert(line);
        else recruit.say(line);
        return true;
    }

    private boolean sayLine(Component line, long armyGap) {
        if (!armyQuiet(armyGap)) return false;
        markSpoken();
        recruit.say(line);
        return true;
    }
}
