package com.villagerarmy.army;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.entity.WeaponCare;
import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Something about a soldier its commander may want to know or do something about, worst first. */
public enum SoldierNeed {
    WOUNDED(ChatFormatting.RED),
    HURT(ChatFormatting.RED),
    NO_WEAPON(ChatFormatting.RED),
    NO_ARROWS(ChatFormatting.RED),
    HUNGRY(ChatFormatting.RED),
    NO_FOOD(ChatFormatting.GOLD),
    WORN_GEAR(ChatFormatting.GOLD),
    PROMOTION(ChatFormatting.GREEN),
    SKILL(ChatFormatting.GREEN);

    /** Share of its health a soldier has to be under to count as hurt. */
    private static final float HURT_HEALTH = 0.4F;
    /** The food level at which it's hungry: three drumsticks. */
    private static final int HUNGRY_FOOD = 6;
    /** Share of durability at which a piece of gear is about to break. */
    private static final double WORN = 0.15D;

    private final ChatFormatting color;

    SoldierNeed(ChatFormatting color) {
        this.color = color;
    }

    /** Red for trouble, gold for something to look after, green for good news waiting on the commander. */
    public ChatFormatting color() {
        return color;
    }

    /** Lang key for what's wrong. */
    public String translationKey() {
        return "screen.villagerarmy.army.need." + name().toLowerCase(Locale.ROOT);
    }

    /** Everything a soldier needs right now, one bit each. */
    static int of(RecruitEntity soldier, boolean readyForPromotion) {
        int bits = 0;
        if (soldier.isDown()) bits |= WOUNDED.bit();
        else if (soldier.getHealth() < soldier.getMaxHealth() * HURT_HEALTH) bits |= HURT.bit();
        if (soldier.getWeapon().isEmpty() || soldier.getWeaponCare().needsWeapon()) bits |= NO_WEAPON.bit();
        UnitType type = soldier.getUnitType();
        if ((type == UnitType.BOWMEN || type == UnitType.CROSSBOWMEN) && !soldier.hasAmmo()) bits |= NO_ARROWS.bit();
        if (soldier.getFoodData().getFoodLevel() <= HUNGRY_FOOD) bits |= HUNGRY.bit();
        if (SupplyShare.meals(soldier) == 0) bits |= NO_FOOD.bit();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (WeaponCare.durabilityLeft(soldier.getItemBySlot(slot)) < WORN) bits |= WORN_GEAR.bit();
        }
        if (readyForPromotion) bits |= PROMOTION.bit();
        if (soldier.getTraining().canLearnMore(soldier.getRank())) bits |= SKILL.bit();
        return bits;
    }

    /** The needs in a set of bits, worst first. */
    public static List<SoldierNeed> in(int bits) {
        List<SoldierNeed> needs = new ArrayList<>();
        for (SoldierNeed need : values()) {
            if ((bits & need.bit()) != 0) needs.add(need);
        }
        return needs;
    }

    /** This need's bit. */
    public int bit() {
        return 1 << ordinal();
    }
}
