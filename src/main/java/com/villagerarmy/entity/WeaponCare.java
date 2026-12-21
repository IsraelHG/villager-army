package com.villagerarmy.entity;

import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.Map;

/**
 * Looks after a recruit's weapon:
 * <ul>
 *   <li>Remembers what kind of weapon the soldier fights with (melee, bow or crossbow), even after it
 *       breaks.</li>
 *   <li>When the weapon breaks, the soldier draws a spare of the same kind from its pack if it has
 *       one. If not, it tells its commander straight away and keeps reminding them until it has one.</li>
 *   <li>Knows whether its commander issued the weapon (put it in its hand). An issued weapon is kept;
 *       anything else can be swapped for a better one found in a chest (see the loot goal).</li>
 *   <li>Rates weapons: damage per second for melee weapons, enchantments for bows and crossbows, and
 *       a worn-out weapon counts for less.</li>
 * </ul>
 */
public final class WeaponCare {
    /** Seconds between reminders while the soldier has no weapon. */
    private static final int REMINDER_SECONDS = 45;

    public enum Kind {
        MELEE, BOW, CROSSBOW;

        public boolean matches(ItemStack stack) {
            return switch (this) {
                case MELEE -> stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem
                        || stack.getItem() instanceof TridentItem;
                case BOW -> stack.getItem() instanceof BowItem;
                case CROSSBOW -> stack.getItem() instanceof CrossbowItem;
            };
        }

        /** The kind of weapon a stack is, or null if it isn't one. */
        public static Kind of(ItemStack stack) {
            for (Kind kind : values()) {
                if (kind.matches(stack)) return kind;
            }
            return null;
        }
    }

    private final RecruitEntity recruit;
    private Kind kind = Kind.MELEE;
    private boolean issued;
    private boolean needsWeapon;
    private int reminderSeconds;

    WeaponCare(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** The kind of weapon the recruit uses. */
    public Kind kind() {
        return kind;
    }

    /** True if the commander put the weapon in the soldier's hand: it won't be swapped. */
    public boolean isIssued() {
        return issued;
    }

    /** True while the soldier is without a weapon of its kind since its last one broke. */
    public boolean needsWeapon() {
        return needsWeapon;
    }

    /** Whether the recruit holds a usable weapon of its kind. */
    public boolean hasWeapon() {
        return kind.matches(recruit.getMainHandItem());
    }

    /** Whatever ends up in the main hand: remember the kind, and stop asking once armed. */
    void onMainHandChanged(ItemStack stack) {
        Kind held = Kind.of(stack);
        if (held != null) {
            kind = held;
            needsWeapon = false;
        }
    }

    /** The commander put something in the soldier's hand from its screen. */
    public void onIssued(ItemStack stack) {
        issued = Kind.of(stack) != null;
        if (issued) needsWeapon = false;
    }

    /** Called when the item in the main hand breaks. */
    void onBroken() {
        issued = false;
        // Draw a spare of the same kind, if there's one in the pack.
        int spare = recruit.findBackpackSlot(kind::matches);
        if (spare >= 0) {
            ItemStack weapon = recruit.getBackpack().removeItemNoUpdate(spare);
            recruit.setItemSlot(EquipmentSlot.MAINHAND, weapon);
            return;
        }
        needsWeapon = true;
        reminderSeconds = REMINDER_SECONDS;
        recruit.getChatter().sayNow(RecruitChatter.Topic.WEAPON_BROKE);
    }

    /** Once a second: remind the commander while unarmed. */
    void tickSecond() {
        if (!needsWeapon || !recruit.isHired()) return;
        if (hasWeapon()) {
            needsWeapon = false;
            return;
        }
        if (--reminderSeconds <= 0) {
            reminderSeconds = REMINDER_SECONDS;
            recruit.getChatter().sayNow(RecruitChatter.Topic.NO_WEAPON);
        }
    }

    // ---------------------------------------------------------------- rating weapons

    /** How good a weapon is for this kind; 0 for anything that isn't one. Higher is better. */
    public static double score(ItemStack stack, Kind kind) {
        if (stack.isEmpty() || !kind.matches(stack)) return 0.0D;
        double score = switch (kind) {
            case MELEE -> meleeDamagePerSecond(stack);
            case BOW -> 2.0D + level(stack, Enchantments.POWER_ARROWS) * 0.6D + level(stack, Enchantments.FLAMING_ARROWS) * 1.0D
                    + level(stack, Enchantments.PUNCH_ARROWS) * 0.4D + level(stack, Enchantments.INFINITY_ARROWS) * 1.5D;
            case CROSSBOW -> 2.5D + level(stack, Enchantments.QUICK_CHARGE) * 0.6D + level(stack, Enchantments.MULTISHOT) * 1.2D
                    + level(stack, Enchantments.PIERCING) * 0.4D;
        };
        // Extras any weapon can have.
        score += level(stack, Enchantments.FIRE_ASPECT) * 0.8D + level(stack, Enchantments.KNOCKBACK) * 0.3D
                + level(stack, Enchantments.SWEEPING_EDGE) * 0.3D + level(stack, Enchantments.MOB_LOOTING) * 0.2D
                + level(stack, Enchantments.UNBREAKING) * 0.3D + level(stack, Enchantments.MENDING) * 0.8D;
        // A nearly broken weapon is worth less.
        if (stack.isDamageableItem()) {
            double left = 1.0D - (double) stack.getDamageValue() / stack.getMaxDamage();
            score *= 0.5D + 0.5D * left;
        }
        return score;
    }

    /**
     * How good a weapon is before wear: its base damage or draw and its enchantments. Two weapons are
     * compared on this first and on durability only when it is about the same.
     */
    public static double quality(ItemStack stack, Kind kind) {
        double score = score(stack, kind);
        if (score <= 0.0D || !stack.isDamageableItem()) return score;
        return score / (0.5D + 0.5D * durabilityLeft(stack));
    }

    /** Share of durability left, 0 to 1 (1 for things that never wear). */
    public static double durabilityLeft(ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 1.0D;
        return 1.0D - (double) stack.getDamageValue() / stack.getMaxDamage();
    }

    /** Damage per swing (with Sharpness and the like) times swings per second, as for a player. */
    private static double meleeDamagePerSecond(ItemStack stack) {
        double damage = 1.0D;
        double speed = 4.0D;
        Multimap<Attribute, AttributeModifier> modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
        for (AttributeModifier modifier : modifiers.get(Attributes.ATTACK_DAMAGE)) {
            if (modifier.getOperation() == AttributeModifier.Operation.ADDITION) damage += modifier.getAmount();
        }
        for (AttributeModifier modifier : modifiers.get(Attributes.ATTACK_SPEED)) {
            if (modifier.getOperation() == AttributeModifier.Operation.ADDITION) speed += modifier.getAmount();
        }
        damage += EnchantmentHelper.getDamageBonus(stack, MobType.UNDEFINED);
        return damage * Math.max(0.2D, speed);
    }

    private static int level(ItemStack stack, Enchantment enchantment) {
        Map<Enchantment, Integer> all = EnchantmentHelper.getEnchantments(stack);
        return all.getOrDefault(enchantment, 0);
    }

    // ---------------------------------------------------------------- saving

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Kind", kind.name());
        tag.putBoolean("Issued", issued);
        tag.putBoolean("NeedsWeapon", needsWeapon);
        return tag;
    }

    void load(CompoundTag tag) {
        try {
            kind = Kind.valueOf(tag.getString("Kind"));
        } catch (IllegalArgumentException e) {
            Kind held = Kind.of(recruit.getMainHandItem());
            kind = held != null ? held : Kind.MELEE;
        }
        issued = tag.getBoolean("Issued");
        needsWeapon = tag.getBoolean("NeedsWeapon");
        reminderSeconds = REMINDER_SECONDS;
    }
}
