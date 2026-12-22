package com.villagerarmy.supply;

import com.villagerarmy.entity.ArmorShare;
import com.villagerarmy.entity.WeaponCare;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

import javax.annotation.Nullable;

/** The kinds of gear an armory stocks. */
public enum GearKind {
    MELEE, BOW, CROSSBOW, SHIELD, HELMET, CHESTPLATE, LEGGINGS, BOOTS;

    /** Gear with a smaller share of its durability left than this isn't worth drawing or carrying home. */
    public static final double WORN_OUT = 0.1D;

    /** What kind of gear a stack is, or null if it isn't any. */
    @Nullable
    public static GearKind of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        WeaponCare.Kind weapon = WeaponCare.Kind.of(stack);
        if (weapon != null) {
            return switch (weapon) {
                case MELEE -> MELEE;
                case BOW -> BOW;
                case CROSSBOW -> CROSSBOW;
            };
        }
        if (stack.getItem() instanceof ShieldItem) return SHIELD;
        EquipmentSlot slot = ArmorShare.slotOf(stack);
        if (slot == null) return null;
        return switch (slot) {
            case HEAD -> HELMET;
            case CHEST -> CHESTPLATE;
            case LEGS -> LEGGINGS;
            case FEET -> BOOTS;
            default -> null;
        };
    }

    /** Whether a piece still has some life in it. */
    public static boolean isUsable(ItemStack stack) {
        return WeaponCare.durabilityLeft(stack) >= WORN_OUT;
    }

    /** How good a piece is next to others of its kind, wear included. Higher is better. */
    public static double rate(ItemStack stack) {
        WeaponCare.Kind weapon = WeaponCare.Kind.of(stack);
        if (weapon != null) return WeaponCare.score(stack, weapon);
        EquipmentSlot slot = ArmorShare.slotOf(stack);
        double quality = slot == null ? 1.0D : ArmorShare.quality(stack, slot);
        return quality * (0.5D + 0.5D * WeaponCare.durabilityLeft(stack));
    }
}
