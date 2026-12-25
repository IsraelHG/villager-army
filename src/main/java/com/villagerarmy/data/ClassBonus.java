package com.villagerarmy.data;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

/**
 * What a class gets better at with every rank, on top of what every soldier gains. A class lists the
 * ones it has under {@code rank_bonus} in its JSON, with the amount for one rank: percent for all of
 * them except toughness, which is in points.
 *
 * <p>Saved nowhere and sent to screens by position, so the order only has to match between a server
 * and clients of the same version.
 */
public enum ClassBonus {
    /** Swings recharge faster. */
    ATTACK_SPEED(true),
    /** Hits push the soldier back less. */
    KNOCKBACK_RESISTANCE(true),
    /** Gets more out of the armor it wears, on top of what its rank adds. */
    ARMOR(true),
    /** Armor holds up better against heavy hits. Mods that change how armor works may ignore it. */
    TOUGHNESS(false),
    /** Arrows and bolts spread less. */
    ACCURACY(true),
    /** Draws a bow and loads a crossbow faster. */
    DRAW_SPEED(true),
    /** First aid goes faster, and bandages and Field Dressing heal more. */
    HEALING(true);

    private final boolean percent;

    ClassBonus(boolean percent) {
        this.percent = percent;
    }

    /** Turns an amount from a class file into what the game works with: 5 percent is 0.05. */
    public double scaled(double amount) {
        return percent ? amount / 100.0D : amount;
    }

    /** "+5% accuracy" for an amount as it's written in a class file. */
    public MutableComponent describe(double amount) {
        String number = new java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(Locale.ROOT)).format(amount);
        return Component.translatable("class_bonus.villagerarmy." + jsonName(), number);
    }

    /** The name used in class files. */
    public String jsonName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The bonus with this name in a class file, or null. */
    @Nullable
    public static ClassBonus byJsonName(String name) {
        for (ClassBonus bonus : values()) {
            if (bonus.jsonName().equals(name)) return bonus;
        }
        return null;
    }

    /** All of a class's bonuses on one line, or empty if it has none. */
    public static MutableComponent describeAll(Map<ClassBonus, Double> bonuses) {
        MutableComponent line = Component.empty();
        boolean first = true;
        for (ClassBonus bonus : values()) {
            double amount = bonuses.getOrDefault(bonus, 0.0D);
            if (amount == 0.0D) continue;
            if (!first) line.append(", ");
            line.append(bonus.describe(amount));
            first = false;
        }
        return line;
    }
}
