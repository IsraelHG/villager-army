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

    // Recruits
    public static final ForgeConfigSpec.ConfigValue<String> OWNER_TITLE;
    public static final ForgeConfigSpec.BooleanValue SPEECH_BUBBLES;
    public static final ForgeConfigSpec.BooleanValue SPEECH_IN_CHAT;
    public static final ForgeConfigSpec.BooleanValue BATTLE_REPORTS;
    public static final ForgeConfigSpec.IntValue CHATTER_SECONDS;

    // Combat
    public static final ForgeConfigSpec.BooleanValue CREDIT_KILLS;
    public static final ForgeConfigSpec.BooleanValue FRIENDLY_FIRE;

    // Commands
    public static final ForgeConfigSpec.IntValue COMMAND_RADIUS;
    public static final ForgeConfigSpec.IntValue FOLLOW_RADIUS;
    public static final ForgeConfigSpec.IntValue HOLD_RANGE;

    // Promotion
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ACHIEVEMENT_WEIGHTS;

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
        b.pop();

        b.push("recruits");
        OWNER_TITLE = b.comment("What recruits call you when they answer an order, as in \"I will follow you, Commander!\".")
                .define("ownerTitle", "Commander");
        SPEECH_BUBBLES = b.comment("Show what recruits say in a speech bubble above their heads.")
                .define("speechBubbles", true);
        SPEECH_IN_CHAT = b.comment("Also send what your NCOs (Corporal and up) say to your chat. Lower ranks only use speech bubbles;",
                        "alerts like a broken weapon or running out of food always reach your chat.")
                .define("speechInChat", true);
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
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
