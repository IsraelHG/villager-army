package com.villagerarmy;

import com.villagerarmy.army.Achievement;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/**
 * Server-side settings, saved to {@code config/villagerarmy-common.toml}.
 * Class prices and starting gear live in datapacks ({@code data/<namespace>/recruit_classes}).
 */
public final class Config {
    public static final ForgeConfigSpec SPEC;

    // Hiring
    public static final ForgeConfigSpec.IntValue HIRE_COST_PER_FOUR;
    public static final ForgeConfigSpec.IntValue MAX_RECRUITS;

    // Village spawning
    public static final ForgeConfigSpec.BooleanValue SPAWN_ENABLED;
    public static final ForgeConfigSpec.IntValue SPAWN_INTERVAL;
    public static final ForgeConfigSpec.DoubleValue SPAWN_CHANCE;
    public static final ForgeConfigSpec.IntValue SPAWN_MIN_VILLAGERS;
    public static final ForgeConfigSpec.IntValue SPAWN_VILLAGERS_PER_RECRUIT;
    public static final ForgeConfigSpec.IntValue SPAWN_MAX_PER_VILLAGE;
    public static final ForgeConfigSpec.IntValue VILLAGE_RADIUS;

    // Movement
    public static final ForgeConfigSpec.IntValue ROAM_RADIUS;
    public static final ForgeConfigSpec.IntValue PATROL_RADIUS;
    public static final ForgeConfigSpec.IntValue LEASH_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue KEEP_SOLDIERS_ACTIVE;

    // Recruits
    public static final ForgeConfigSpec.ConfigValue<String> OWNER_TITLE;
    public static final ForgeConfigSpec.BooleanValue ALWAYS_SHOW_NAMES;
    public static final ForgeConfigSpec.BooleanValue SPEECH_BUBBLES;
    public static final ForgeConfigSpec.BooleanValue SMALL_TALK_IN_CHAT;
    public static final ForgeConfigSpec.BooleanValue BATTLE_REPORTS;
    public static final ForgeConfigSpec.IntValue CHATTER_SECONDS;

    // Combat
    public static final ForgeConfigSpec.BooleanValue CREDIT_KILLS;
    public static final ForgeConfigSpec.BooleanValue FRIENDLY_FIRE;

    // Leveling
    public static final ForgeConfigSpec.DoubleValue XP_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue HEALTH_PER_LEVEL;
    public static final ForgeConfigSpec.DoubleValue RANK_HEALTH_PERCENT;
    public static final ForgeConfigSpec.DoubleValue RANK_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue RANK_ARMOR_PERCENT;
    public static final ForgeConfigSpec.DoubleValue RANK_KNOCKBACK_PERCENT;
    public static final ForgeConfigSpec.BooleanValue CLASS_BONUSES;

    // Wounded
    public static final ForgeConfigSpec.BooleanValue WOUNDED;
    public static final ForgeConfigSpec.IntValue BLEED_OUT_SECONDS;
    public static final ForgeConfigSpec.BooleanValue FIRST_AID;

    // Commands
    public static final ForgeConfigSpec.IntValue COMMAND_RADIUS;
    public static final ForgeConfigSpec.IntValue FOLLOW_RADIUS;
    public static final ForgeConfigSpec.IntValue HOLD_RANGE;

    // Promotion
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ACHIEVEMENT_WEIGHTS;
    public static final ForgeConfigSpec.BooleanValue PROMOTIONS_NEED_APPROVAL;
    public static final ForgeConfigSpec.BooleanValue WARRANT_OFFICERS;
    public static final ForgeConfigSpec.BooleanValue SENIOR_APPROVAL;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_BATTLES;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_TRAINING;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_LEADERSHIP;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_AWARDS;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_DANGEROUS_KILLS;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_RECENT_FORM;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_CLEAN_RECORD;

    // Army
    public static final ForgeConfigSpec.BooleanValue ORDER_RELAY;
    public static final ForgeConfigSpec.BooleanValue RANK_ABILITIES;
    public static final ForgeConfigSpec.BooleanValue LEADER_BONDS;
    public static final ForgeConfigSpec.IntValue SHIELD_BLOCK_CHANCE;

    // Supply
    public static final ForgeConfigSpec.IntValue UPKEEP_RANGE;
    public static final ForgeConfigSpec.IntValue UPKEEP_FOOD;
    public static final ForgeConfigSpec.IntValue UPKEEP_ARROWS;
    public static final ForgeConfigSpec.IntValue ARMORY_STOCK;
    public static final ForgeConfigSpec.IntValue SUPPLY_RANGE;
    public static final ForgeConfigSpec.IntValue FOOD_SHARE_MARGIN;
    public static final ForgeConfigSpec.IntValue FOOD_SHARE_WAIT;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("hiring");
        HIRE_COST_PER_FOUR = b.comment("Extra emeralds added to every class price for each 4 recruits you already lead.")
                .defineInRange("costPerFourRecruits", 1, 0, 64);
        MAX_RECRUITS = b.comment("Most recruits one player can lead (counts recruits in loaded areas).")
                .defineInRange("maxRecruitsPerPlayer", 50, 1, 1000);
        b.pop();

        b.push("spawning");
        SPAWN_ENABLED = b.comment("Recruits for hire appear in villages.")
                .define("enabled", true);
        SPAWN_INTERVAL = b.comment("Ticks between spawn attempts near each player (20 ticks = 1 second).")
                .defineInRange("intervalTicks", 1200, 100, 72000);
        SPAWN_CHANCE = b.comment("Chance that an attempt in a village below its limit spawns a recruit.")
                .defineInRange("chance", 0.5D, 0.0D, 1.0D);
        SPAWN_MIN_VILLAGERS = b.comment("Villagers needed within the village radius before it counts as a village.")
                .defineInRange("minVillagers", 6, 1, 64);
        SPAWN_VILLAGERS_PER_RECRUIT = b.comment("One recruit for hire per this many villagers.")
                .defineInRange("villagersPerRecruit", 3, 1, 64);
        SPAWN_MAX_PER_VILLAGE = b.comment("Most recruits for hire one village holds at once.")
                .defineInRange("maxPerVillage", 4, 0, 32);
        VILLAGE_RADIUS = b.comment("Radius in blocks used to count villagers and recruits around a village center.")
                .defineInRange("villageRadius", 48, 16, 128);
        b.pop();

        b.push("movement");
        ROAM_RADIUS = b.comment("Size of the loop recruits patrol around you while you stand still (when roaming is on).")
                .defineInRange("roamRadius", 6, 2, 24);
        PATROL_RADIUS = b.comment("Size of the loop recruits walk when ordered to patrol an area.")
                .defineInRange("patrolRadius", 10, 3, 32);
        LEASH_DISTANCE = b.comment("How far a recruit chases an enemy away from you or its post before giving up.")
                .defineInRange("leashDistance", 24, 8, 96);
        HOLD_RANGE = b.comment("How far from its post a recruit holding a position goes after threats. It walks back once",
                        "the fight is over. Never more than leashDistance.")
                .defineInRange("holdRange", 16, 0, 96);
        KEEP_SOLDIERS_ACTIVE = b.comment("Some performance mods (ServerCore, for one) slow mobs far from every player down to one update a",
                        "second, which makes distant soldiers stutter. On, hired soldiers and their mounts always run at",
                        "full speed. Off, those mods may slow them down. Takes effect when a soldier is loaded.")
                .define("keepSoldiersActive", true);
        b.pop();

        b.push("recruits");
        OWNER_TITLE = b.comment("What recruits call you when they answer an order, as in \"I will follow you, Commander!\".")
                .define("ownerTitle", "Commander");
        ALWAYS_SHOW_NAMES = b.comment("Show a soldier's name and rank insignia whenever you can see it. When off, the name only shows",
                        "while you look straight at it, and the insignia the rest of the time.")
                .define("alwaysShowNames", true);
        SPEECH_BUBBLES = b.comment("Show what recruits say in a speech bubble above their heads.")
                .define("speechBubbles", true);
        SMALL_TALK_IN_CHAT = b.comment("Also send everything your NCOs and officers (Corporal and up) say near you to your chat.",
                        "When off, chat only gets what you need to know, like a soldier out of food or stuck, whatever its rank.")
                .define("smallTalkInChat", false);
        BATTLE_REPORTS = b.comment("After each battle, send a short report to chat: how long it lasted and who did best.")
                .define("battleReports", true);
        CHATTER_SECONDS = b.comment("Roughly how many seconds between a recruit's idle remarks. 0 turns idle chatter off;",
                        "recruits still speak up in fights, when eating and so on.")
                .defineInRange("chatterSeconds", 120, 0, 3600);
        b.pop();

        b.push("combat");
        CREDIT_KILLS = b.comment("Credit a hired recruit's kills to its owner so victims drop XP and player-only loot.",
                        "Uses a stand-in player when the owner is offline.")
                .define("creditKillsToOwner", true);
        FRIENDLY_FIRE = b.comment("Let recruits' arrows hurt their owner. Recruits never hurt each other, and you can't hurt your own.")
                .define("friendlyFire", false);
        SHIELD_BLOCK_CHANCE = b.comment("Chance (in percent) that a soldier with a shield blocks a melee hit from the front.",
                        "Arrows it sees coming don't depend on this.")
                .defineInRange("shieldBlockChance", 35, 0, 100);
        b.pop();

        b.push("leveling");
        XP_MULTIPLIER = b.comment("How much XP soldiers get. 2 is twice as much.")
                .defineInRange("xpMultiplier", 1.0D, 0.1D, 100.0D);
        HEALTH_PER_LEVEL = b.comment("Health each level adds for a soldier with average Vitality (2 is a heart). There is no top level.",
                        "The best Vitality gets a quarter more, the worst a quarter less.")
                .defineInRange("healthPerLevel", 1.0D, 0.0D, 20.0D);
        RANK_HEALTH_PERCENT = b.comment("How much of its health, in percent, each rank adds.")
                .defineInRange("rankHealthPercent", 4.0D, 0.0D, 100.0D);
        RANK_DAMAGE = b.comment("Damage each rank adds, with any weapon.")
                .defineInRange("rankDamage", 0.25D, 0.0D, 10.0D);
        RANK_ARMOR_PERCENT = b.comment("How much of the armor it wears, in percent, each rank adds.")
                .defineInRange("rankArmorPercent", 4.0D, 0.0D, 100.0D);
        RANK_KNOCKBACK_PERCENT = b.comment("Knockback resistance each rank adds, in percent. At 100 in total nothing pushes a soldier back.")
                .defineInRange("rankKnockbackPercent", 2.0D, 0.0D, 100.0D);
        CLASS_BONUSES = b.comment("Each class also gets better at its own trade with every rank, like accuracy for a Bowman.",
                        "The amounts are in the class files, so a data pack can change them.")
                .define("classBonuses", true);
        b.pop();

        b.push("wounded");
        WOUNDED = b.comment("A hired soldier that takes a killing blow goes down wounded instead of dying, and can be patched up.",
                        "Turn this off and soldiers die straight away.")
                .define("enabled", true);
        BLEED_OUT_SECONDS = b.comment("Seconds a wounded soldier has before it bleeds out. Going down again within 10 minutes halves it.")
                .defineInRange("bleedOutSeconds", 120, 15, 3600);
        FIRST_AID = b.comment("Soldiers who aren't Medics give first aid too, once the fighting around them is over.",
                        "Turn this off to leave it to Medics and yourself.")
                .define("soldiersGiveFirstAid", true);
        b.pop();

        b.push("commands");
        COMMAND_RADIUS = b.comment("How far away (in blocks) your recruits hear orders.")
                .defineInRange("commandRadius", 96, 8, 512);
        FOLLOW_RADIUS = b.comment("How far away (in blocks) your recruits hear Follow me, so you can call in soldiers you left",
                        "behind. Recruits further away than the simulation distance aren't moving and won't come.")
                .defineInRange("followRadius", 192, 8, 512);
        b.pop();

        b.push("promotion");
        ACHIEVEMENT_WEIGHTS = b.comment("Merit each achievement is worth, per point, as achievement=weight. Most count one point each",
                        "time (a kill, a critical hit); damage counts each point of damage dealt. Some have a cap per battle.",
                        "Leave an achievement out to use its default. Set one to 0 to stop it counting.")
                .defineList("achievementWeights", Achievement.defaultWeights(), Achievement::isValidEntry);
        PROMOTIONS_NEED_APPROVAL = b.comment("The promotion board only tells you who is ready, and you promote them yourself from their screen.",
                        "Off: the board promotes soldiers on its own as they earn it.")
                .define("promotionsNeedApproval", false);
        WARRANT_OFFICERS = b.comment("Sergeants and above with two skills in their specialty can be appointed warrant officers.")
                .define("warrantOfficers", true);
        SENIOR_APPROVAL = b.comment("Promotions to Sergeant First Class and above, and every warrant and commission, wait for you:",
                        "the board tells you who is ready and you promote them yourself. Lower ranks stay automatic.")
                .define("seniorPromotionsNeedApproval", true);
        REQUIRE_BATTLES = b.comment("Each rank needs a number of battles fought.")
                .define("requireBattles", true);
        REQUIRE_TRAINING = b.comment("A soldier with an empty skill slot can't be promoted.")
                .define("requireTraining", true);
        REQUIRE_LEADERSHIP = b.comment("Leadership ranks from Sergeant up need days spent leading a unit.")
                .define("requireLeadership", true);
        REQUIRE_AWARDS = b.comment("Higher ranks need battle awards (most kills, most damage, most crits, bodyguard).")
                .define("requireAwards", true);
        REQUIRE_DANGEROUS_KILLS = b.comment("Senior ranks need kills of dangerous enemies: the villagerarmy:dangerous_enemies tag,",
                        "or anything hostile with 80 or more health.")
                .define("requireDangerousKills", true);
        REQUIRE_RECENT_FORM = b.comment("A soldier must have earned merit lately (its form) to be promoted, so idle soldiers don't coast up.")
                .define("requireRecentForm", true);
        REQUIRE_CLEAN_RECORD = b.comment("A demoted soldier waits 10 days before its next promotion, and a leader who lost 3 or more",
                        "soldiers in the last 7 days waits for its next leadership rank.")
                .define("requireCleanRecord", true);
        b.pop();

        b.push("army");
        ORDER_RELAY = b.comment("Leaders pass your orders down the chain of command to soldiers beyond commandRadius:",
                        "NCOs 24 blocks, officers 32, a Colonel 64, signallers with Relay 48 to everyone.")
                .define("orderRelay", true);
        RANK_ABILITIES = b.comment("Ranks give bonuses to the soldiers under them, like a Sergeant's rally or a General's",
                        "army-wide damage bonus. Off: ranks only lead and talk.")
                .define("rankAbilities", true);
        LEADER_BONDS = b.comment("Soldiers fight better near a leader they have served under for a while: 1% more damage and",
                        "1% less damage taken for every 2 days, up to 5%.")
                .define("leaderBonds", true);
        b.pop();

        b.push("supply");
        UPKEEP_RANGE = b.comment("How far (in blocks) a soldier goes to an upkeep chest or armory. One following you only goes to",
                        "ones nearby, once you stand still.")
                .defineInRange("range", 64, 8, 256);
        UPKEEP_FOOD = b.comment("Meals a soldier on supply duty keeps in every upkeep chest. It tops one up once it is down to half.")
                .defineInRange("upkeepFood", 64, 0, 1728);
        UPKEEP_ARROWS = b.comment("Arrows a soldier on supply duty keeps in every upkeep chest.")
                .defineInRange("upkeepArrows", 128, 0, 1728);
        ARMORY_STOCK = b.comment("Pieces of each kind of gear (melee weapons, bows, crossbows, shields and each armor piece) a soldier",
                        "on supply duty keeps in every armory. 0 leaves armories alone.")
                .defineInRange("armoryStock", 2, 0, 16);
        SUPPLY_RANGE = b.comment("How far (in blocks) from its post a soldier on supply duty looks after chests and armories.")
                .defineInRange("supplyDutyRange", 128, 16, 512);
        FOOD_SHARE_MARGIN = b.comment("How many more meals than a comrade a soldier has to carry before it shares them.",
                        "A comrade with no food at all always gets some.")
                .defineInRange("foodShareMargin", 8, 2, 64);
        FOOD_SHARE_WAIT = b.comment("Seconds before two soldiers who shared food do so again. Soldiers with no food don't have to wait.")
                .defineInRange("foodShareWait", 120, 0, 3600);
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
