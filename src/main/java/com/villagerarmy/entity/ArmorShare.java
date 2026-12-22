package com.villagerarmy.entity;

import com.google.common.collect.Multimap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Armor trickles down the chain of command, the way weapons do. Every few seconds, out of a fight, a
 * soldier does one of:
 * <ol>
 *   <li>puts on a better piece from its pack;</li>
 *   <li>hands a spare piece to the comrade it would be an upgrade for, the highest rank first. That
 *       comrade wears it and keeps the piece it took off, which goes on down the line the same way;</li>
 *   <li>passes a piece it wears up the chain: if a higher-ranking comrade wears something worse in
 *       that slot (or nothing), they swap.</li>
 * </ol>
 * Over a few rounds the highest rank wears the best armor, the next rank the next best, and so on down
 * to the lowest rank in whatever is left. "Better" means better protection first (armor, toughness,
 * knockback resistance and enchantments together), and more durability left only between pieces
 * that are otherwise about the same. Armor the commander put on a soldier stays on it, and a piece with
 * the Curse of Binding never moves.
 */
public final class ArmorShare {
    public static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Pieces within this share of each other's quality count as the same, and durability decides. */
    private static final double SAME_QUALITY = 0.05D;
    /** Between pieces of the same quality, this much more durability makes one better. */
    private static final double BETTER_DURABILITY = 0.15D;
    /** A soldier picks up a piece it won't wear if a comrade this close would. */
    private static final double WANTED_RANGE = 16.0D;

    private ArmorShare() {}

    /** One round for {@code soldier}, with the comrades near it. Returns whether anything changed hands. */
    public static boolean share(RecruitEntity soldier, List<RecruitEntity> comrades) {
        if (wearBest(soldier)) return true;
        if (passSpare(soldier, comrades)) return true;
        return passUp(soldier, comrades);
    }

    // ---------------------------------------------------------------- rating armor

    /** The slot a piece of armor goes in, or null if it isn't armor. */
    @Nullable
    public static EquipmentSlot slotOf(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem armor ? armor.getEquipmentSlot() : null;
    }

    /**
     * How well a piece protects, before wear: armor points, toughness, knockback resistance and its
     * enchantments. 0 for anything that isn't armor for that slot, or that's cursed with Binding.
     */
    public static double quality(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty() || slotOf(stack) != slot || level(stack, Enchantments.BINDING_CURSE) > 0) return 0.0D;
        Multimap<Attribute, AttributeModifier> modifiers = stack.getAttributeModifiers(slot);
        double score = 0.1D
                + sum(modifiers, Attributes.ARMOR)
                + sum(modifiers, Attributes.ARMOR_TOUGHNESS) * 0.8D
                + sum(modifiers, Attributes.KNOCKBACK_RESISTANCE) * 10.0D;
        score += level(stack, Enchantments.ALL_DAMAGE_PROTECTION) * 1.25D
                + level(stack, Enchantments.PROJECTILE_PROTECTION) * 0.6D
                + level(stack, Enchantments.BLAST_PROTECTION) * 0.6D
                + level(stack, Enchantments.FIRE_PROTECTION) * 0.6D
                + level(stack, Enchantments.FALL_PROTECTION) * 0.6D
                + level(stack, Enchantments.THORNS) * 0.3D
                + level(stack, Enchantments.RESPIRATION) * 0.2D
                + level(stack, Enchantments.AQUA_AFFINITY) * 0.2D
                + level(stack, Enchantments.DEPTH_STRIDER) * 0.2D
                + level(stack, Enchantments.SOUL_SPEED) * 0.1D
                + level(stack, Enchantments.SWIFT_SNEAK) * 0.1D
                + level(stack, Enchantments.UNBREAKING) * 0.3D
                + level(stack, Enchantments.MENDING) * 0.8D
                - level(stack, Enchantments.VANISHING_CURSE) * 0.3D;
        return Math.max(0.05D, score);
    }

    /**
     * Whether {@code a} is clearly better armor for {@code slot} than {@code b}: better protection, or
     * the same with clearly more durability left. Any armor beats none.
     */
    public static boolean better(ItemStack a, ItemStack b, EquipmentSlot slot) {
        double qa = quality(a, slot);
        double qb = quality(b, slot);
        if (qa <= 0.0D) return false;
        if (qb <= 0.0D) return true;
        if (qa > qb * (1.0D + SAME_QUALITY)) return true;
        if (qb > qa * (1.0D + SAME_QUALITY)) return false;
        return WeaponCare.durabilityLeft(a) > WeaponCare.durabilityLeft(b) + BETTER_DURABILITY;
    }

    private static double sum(Multimap<Attribute, AttributeModifier> modifiers, Attribute attribute) {
        double total = 0.0D;
        for (AttributeModifier modifier : modifiers.get(attribute)) {
            if (modifier.getOperation() == AttributeModifier.Operation.ADDITION) total += modifier.getAmount();
        }
        return total;
    }

    private static int level(ItemStack stack, Enchantment enchantment) {
        Map<Enchantment, Integer> all = EnchantmentHelper.getEnchantments(stack);
        return all.getOrDefault(enchantment, 0);
    }

    /** Whether a soldier's armor in this slot is its own to change: not put on by the commander, not cursed. */
    public static boolean canChange(RecruitEntity soldier, EquipmentSlot slot) {
        if (!soldier.isHired() || soldier.isArmorIssued(slot)) return false;
        return level(soldier.getItemBySlot(slot), Enchantments.BINDING_CURSE) == 0;
    }

    private static boolean higherRank(RecruitEntity a, RecruitEntity b) {
        if (a.getRank() != b.getRank()) return a.getRank().seniority() > b.getRank().seniority();
        return a.getExperienceLevel() > b.getExperienceLevel();
    }

    // ---------------------------------------------------------------- picking up

    /** Whether armor on the ground is worth picking up: better than what the soldier wears, or a comrade nearby would wear it. */
    public static boolean wanted(RecruitEntity soldier, ItemStack stack) {
        EquipmentSlot slot = slotOf(stack);
        if (slot == null || quality(stack, slot) <= 0.0D) return false;
        if (canChange(soldier, slot) && better(stack, soldier.getItemBySlot(slot), slot)) return true;
        if (!soldier.getBackpack().canAddItem(stack) || soldier.getOwnerUUID() == null) return false;
        return !soldier.level().getEntitiesOfClass(RecruitEntity.class, soldier.getBoundingBox().inflate(WANTED_RANGE),
                other -> other != soldier && other.isAlive() && soldier.getOwnerUUID().equals(other.getOwnerUUID())
                        && canChange(other, slot) && better(stack, other.getItemBySlot(slot), slot)).isEmpty();
    }

    /** Puts on a piece of armor; the one it wore goes in its pack, or to the commander if there's no room. */
    public static void wear(RecruitEntity soldier, ItemStack piece) {
        EquipmentSlot slot = slotOf(piece);
        if (slot == null) return;
        ItemStack old = soldier.getItemBySlot(slot).copy();
        soldier.setItemSlot(slot, piece);
        soldier.setArmorIssued(slot, false);
        if (!old.isEmpty()) soldier.stowGear(old);
    }

    // ---------------------------------------------------------------- 1. put on the best one

    /** Puts on any piece from the pack that's better than what the soldier wears in that slot. */
    public static boolean wearBest(RecruitEntity soldier) {
        SimpleContainer pack = soldier.getBackpack();
        for (EquipmentSlot slot : SLOTS) {
            if (!canChange(soldier, slot)) continue;
            int best = -1;
            ItemStack bestPiece = soldier.getItemBySlot(slot);
            for (int i = 0; i < pack.getContainerSize(); i++) {
                if (better(pack.getItem(i), bestPiece, slot)) {
                    best = i;
                    bestPiece = pack.getItem(i);
                }
            }
            if (best < 0) continue;
            ItemStack worn = soldier.getItemBySlot(slot).copy();
            soldier.setItemSlot(slot, pack.getItem(best).copy());
            pack.setItem(best, worn);
            if (soldier.getRandom().nextInt(2) == 0) soldier.getChatter().event(RecruitChatter.Topic.NEW_ARMOR);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- 2. spares

    private static boolean passSpare(RecruitEntity soldier, List<RecruitEntity> comrades) {
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack piece = pack.getItem(i);
            EquipmentSlot slot = slotOf(piece);
            if (slot == null) continue;
            RecruitEntity upgrade = null;
            for (RecruitEntity other : comrades) {
                if (!canChange(other, slot) || !better(piece, other.getItemBySlot(slot), slot)) continue;
                if (upgrade == null || higherRank(other, upgrade)) upgrade = other;
            }
            if (upgrade == null) continue;
            pack.setItem(i, ItemStack.EMPTY);
            wear(upgrade, piece);
            soldier.getChatter().exchange(RecruitChatter.Topic.GIVE_ARMOR, upgrade, RecruitChatter.Topic.THANKS_ARMOR);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- 3. up the chain of command

    private static boolean passUp(RecruitEntity soldier, List<RecruitEntity> comrades) {
        for (EquipmentSlot slot : SLOTS) {
            if (!canChange(soldier, slot)) continue;
            ItemStack mine = soldier.getItemBySlot(slot);
            if (mine.isEmpty()) continue;
            RecruitEntity senior = null;
            for (RecruitEntity other : comrades) {
                if (!higherRank(other, soldier) || !canChange(other, slot)) continue;
                if (!better(mine, other.getItemBySlot(slot), slot)) continue;
                if (senior == null || higherRank(other, senior)) senior = other;
            }
            if (senior == null) continue;
            ItemStack given = mine.copy();
            ItemStack theirs = senior.getItemBySlot(slot).copy();
            senior.setItemSlot(slot, given);
            soldier.setItemSlot(slot, theirs);
            soldier.getChatter().exchange(RecruitChatter.Topic.ARMOR_UP, senior, RecruitChatter.Topic.ARMOR_ACCEPT);
            soldier.getChatter().afterHandUp(senior, comrades);
            return true;
        }
        return false;
    }
}
