package com.villagerarmy.entity;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;

/**
 * Weapons find their way to the right hands. Every few seconds, out of a fight, a soldier does one of:
 * <ol>
 *   <li>draws a better weapon of its own kind from its pack;</li>
 *   <li>hands on a spare: a weapon of another kind goes to a soldier of that kind (a crossbow an
 *       infantryman picked up goes to a crossbowman), worn or not. It goes to whoever it would be an
 *       upgrade for, the highest rank first, and otherwise to whoever carries the fewest of that kind.
 *       A soldier with more spares of its own kind than a comrade passes one over too;</li>
 *   <li>passes its best weapon up the chain of command: if a higher-ranking comrade of the same kind
 *       carries something worse, they trade (or the senior soldier takes it and keeps its old one as
 *       a spare).</li>
 * </ol>
 * "Better" means better enchantments and base damage first, and more durability left only between
 * weapons that are otherwise about the same. Over a few rounds the best weapon ends up with the
 * highest rank, the next best with the next, and so on. A weapon the commander handed a soldier is
 * never traded away, and that soldier never takes another into its hand.
 * <p>
 * A weapon with no room left in any pack goes to the commander if they're close and have room, and
 * is thrown on the ground otherwise, where no soldier picks it up again.
 */
public final class WeaponShare {
    /** Weapons within this share of each other's quality count as the same, and durability decides. */
    private static final double SAME_QUALITY = 0.05D;
    /** Between weapons of the same quality, this much more durability makes one better. */
    private static final double BETTER_DURABILITY = 0.15D;

    private WeaponShare() {}

    /** One round for {@code soldier}, with the comrades near it. Returns whether anything changed hands. */
    public static boolean share(RecruitEntity soldier, List<RecruitEntity> comrades) {
        if (drawBest(soldier)) return true;
        if (passSpare(soldier, comrades)) return true;
        return passUp(soldier, comrades);
    }

    /** How good a weapon is for whatever kind it is; 0 for anything else. */
    public static double rate(ItemStack stack) {
        WeaponCare.Kind kind = WeaponCare.Kind.of(stack);
        return kind == null ? 0.0D : WeaponCare.score(stack, kind);
    }

    /**
     * Whether {@code a} is clearly a better weapon of {@code kind} than {@code b}: better enchantments
     * and base damage, or the same with clearly more durability left. Anything beats nothing.
     */
    public static boolean better(ItemStack a, ItemStack b, WeaponCare.Kind kind) {
        double qa = WeaponCare.quality(a, kind);
        double qb = WeaponCare.quality(b, kind);
        if (qa <= 0.0D) return false;
        if (qb <= 0.0D) return true;
        if (qa > qb * (1.0D + SAME_QUALITY)) return true;
        if (qb > qa * (1.0D + SAME_QUALITY)) return false;
        return WeaponCare.durabilityLeft(a) > WeaponCare.durabilityLeft(b) + BETTER_DURABILITY;
    }

    /** Best first, by the same rule as {@link #better}. */
    public static Comparator<ItemStack> bestFirst(WeaponCare.Kind kind) {
        return (a, b) -> better(a, b, kind) ? -1 : better(b, a, kind) ? 1 : 0;
    }

    private static boolean canTakeWeapons(RecruitEntity soldier) {
        return !soldier.getWeaponCare().isIssued() && !soldier.isEatingFood();
    }

    /** Weapons of {@code kind} a soldier carries, in hand and in its pack. */
    public static int carried(RecruitEntity soldier, WeaponCare.Kind kind) {
        int count = kind.matches(soldier.getMainHandItem()) ? 1 : 0;
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (kind.matches(pack.getItem(i))) count++;
        }
        return count;
    }

    private static boolean higherRank(RecruitEntity a, RecruitEntity b) {
        if (a.getRank() != b.getRank()) return a.getRank().seniority() > b.getRank().seniority();
        return a.getExperienceLevel() > b.getExperienceLevel();
    }

    // ---------------------------------------------------------------- 1. draw the best one

    /** Swaps the weapon in hand for a better one of the same kind from the pack. */
    public static boolean drawBest(RecruitEntity soldier) {
        if (!canTakeWeapons(soldier)) return false;
        WeaponCare.Kind kind = soldier.getWeaponCare().kind();
        SimpleContainer pack = soldier.getBackpack();
        ItemStack best = soldier.getMainHandItem();
        int slot = -1;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (better(pack.getItem(i), best, kind)) {
                best = pack.getItem(i);
                slot = i;
            }
        }
        if (slot < 0) return false;
        ItemStack held = soldier.getMainHandItem().copy();
        soldier.setItemSlot(EquipmentSlot.MAINHAND, pack.getItem(slot).copy());
        pack.setItem(slot, held);
        return true;
    }

    // ---------------------------------------------------------------- 2. spares

    private static boolean passSpare(RecruitEntity soldier, List<RecruitEntity> comrades) {
        SimpleContainer pack = soldier.getBackpack();
        WeaponCare.Kind mine = soldier.getWeaponCare().kind();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack weapon = pack.getItem(i);
            WeaponCare.Kind kind = WeaponCare.Kind.of(weapon);
            if (kind == null) continue;

            // Someone it would be an upgrade for, the highest rank first.
            RecruitEntity upgrade = null;
            for (RecruitEntity other : comrades) {
                if (other.getWeaponCare().kind() != kind || !canTakeWeapons(other)) continue;
                if (!better(weapon, other.getMainHandItem(), kind)) continue;
                if (upgrade == null || higherRank(other, upgrade)) upgrade = other;
            }
            if (upgrade != null) {
                pack.setItem(i, ItemStack.EMPTY);
                giveIntoHand(upgrade, weapon);
                soldier.getChatter().exchange(RecruitChatter.Topic.GIVE_WEAPON, upgrade, RecruitChatter.Topic.THANKS_WEAPON);
                return true;
            }

            // Otherwise as a spare, to whoever of that kind carries the fewest. A weapon of another
            // kind always goes; one of the soldier's own kind only if the other has two fewer.
            int keep = kind == mine ? carried(soldier, kind) - 1 : Integer.MAX_VALUE;
            RecruitEntity fewest = null;
            int least = Integer.MAX_VALUE;
            for (RecruitEntity other : comrades) {
                if (other.getWeaponCare().kind() != kind || !other.getBackpack().canAddItem(weapon)) continue;
                int theirs = carried(other, kind);
                if (theirs < least || theirs == least && fewest != null && better(fewest.getMainHandItem(), other.getMainHandItem(), kind)) {
                    least = theirs;
                    fewest = other;
                }
            }
            if (fewest == null || least >= keep) continue;
            pack.setItem(i, ItemStack.EMPTY);
            fewest.getBackpack().addItem(weapon);
            soldier.getChatter().exchange(RecruitChatter.Topic.GIVE_WEAPON, fewest, RecruitChatter.Topic.THANKS_WEAPON);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- 3. up the chain of command

    private static boolean passUp(RecruitEntity soldier, List<RecruitEntity> comrades) {
        WeaponCare.Kind kind = soldier.getWeaponCare().kind();
        // The soldier's best weapon of its kind: in hand (if it's its own to give) or in the pack.
        int fromSlot = -1;
        ItemStack best = canTakeWeapons(soldier) ? soldier.getMainHandItem() : ItemStack.EMPTY;
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (better(pack.getItem(i), best, kind)) {
                best = pack.getItem(i);
                fromSlot = i;
            }
        }
        if (best.isEmpty()) return false;

        RecruitEntity senior = null;
        for (RecruitEntity other : comrades) {
            if (other.getWeaponCare().kind() != kind || !canTakeWeapons(other) || !higherRank(other, soldier)) continue;
            if (!better(best, other.getMainHandItem(), kind)) continue;
            if (senior == null || higherRank(other, senior)) senior = other;
        }
        if (senior == null) return false;

        if (fromSlot < 0) {
            // Straight swap, hand to hand.
            ItemStack mine = soldier.getMainHandItem().copy();
            ItemStack theirs = senior.getMainHandItem().copy();
            senior.setItemSlot(EquipmentSlot.MAINHAND, mine);
            soldier.setItemSlot(EquipmentSlot.MAINHAND, theirs);
        } else {
            ItemStack weapon = pack.getItem(fromSlot);
            pack.setItem(fromSlot, ItemStack.EMPTY);
            giveIntoHand(senior, weapon);
        }
        soldier.getChatter().exchange(RecruitChatter.Topic.HAND_UP, senior, RecruitChatter.Topic.ACCEPT_UP);
        if (fromSlot < 0) soldier.getChatter().afterHandUp(senior, comrades);
        return true;
    }

    /** Puts a weapon in a soldier's hand; the one it held goes in its pack, making room if it must. */
    private static void giveIntoHand(RecruitEntity taker, ItemStack weapon) {
        ItemStack old = taker.getMainHandItem().copy();
        taker.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        if (!old.isEmpty()) taker.stowWeapon(old);
    }
}
