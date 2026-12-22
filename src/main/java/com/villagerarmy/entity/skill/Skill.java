package com.villagerarmy.entity.skill;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Skills, three to a {@link Specialty}. Each one is a single bit in a soldier's {@link Training}, so
 * skills are saved by their position in this list: new ones only ever go on the end. See
 * {@link SkillEffects} for what each does.
 */
public enum Skill {
    // Infantry
    SHIELD_WALL(Specialty.INFANTRY),
    CLEAVE(Specialty.INFANTRY),
    CHARGE(Specialty.INFANTRY),
    // Marksman
    LONG_SHOT(Specialty.MARKSMAN),
    HEADSHOT(Specialty.MARKSMAN),
    THRIFTY(Specialty.MARKSMAN),
    // Medic
    FIELD_DRESSING(Specialty.MEDIC),
    SPLASH_HEALING(Specialty.MEDIC),
    TRIAGE(Specialty.MEDIC),
    // Scout
    KEEN_EYES(Specialty.SCOUT),
    QUIET_STEP(Specialty.SCOUT),
    PATHFINDER(Specialty.SCOUT),
    // Quartermaster
    RATIONING(Specialty.QUARTERMASTER),
    SUPPLY_RUN(Specialty.QUARTERMASTER),
    FIELD_REPAIR(Specialty.QUARTERMASTER),
    // Signal
    RELAY(Specialty.SIGNAL),
    HORN_CALL(Specialty.SIGNAL),
    LONG_LINE(Specialty.SIGNAL),
    // Cavalry
    MOUNTED_CHARGE(Specialty.CAVALRY),
    STEADY_HORSE(Specialty.CAVALRY),
    RIDER(Specialty.CAVALRY),
    // Engineer
    SAPPER(Specialty.ENGINEER),
    LAMPLIGHTER(Specialty.ENGINEER),
    ARMORER(Specialty.ENGINEER);

    private final Specialty specialty;

    Skill(Specialty specialty) {
        this.specialty = specialty;
    }

    /** The specialty this skill belongs to. */
    public Specialty specialty() {
        return specialty;
    }

    /** This skill's bit in {@link Training#skillBits()}. */
    public int bit() {
        return 1 << ordinal();
    }

    /** Lang key for the skill's name; {@code .desc} is added for what it does. */
    public String translationKey() {
        return "skill.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }

    /** The skill with this id, or null for an unknown id. */
    @Nullable
    public static Skill byId(int id) {
        Skill[] values = values();
        return id >= 0 && id < values.length ? values[id] : null;
    }
}
