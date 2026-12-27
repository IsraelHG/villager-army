package com.villagerarmy.entity;

import com.villagerarmy.Config;
import com.villagerarmy.registry.ModTags;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.UpkeepChests;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Every soldier carries two kinds of food: bread, and one other kind, its side. The sides go by rank. Every few
 * seconds, out of a fight, a soldier does one of:
 * <ol>
 *   <li>gives some of what it has to a comrade without any bread, or without a side;</li>
 *   <li>passes its side up the chain of command, if a higher-ranking comrade has a less filling one;</li>
 *   <li>hands a kind it has no use for to the highest rank that would eat it.</li>
 * </ol>
 * Over a few rounds the highest rank has the most filling food and the lowest rank what's left. What nobody wants
 * goes in an upkeep chest, or on the ground if there's none around (see {@link #tossLeftovers}).
 * <p>
 * Rare food like golden apples isn't part of any of this. A soldier that has some keeps it.
 */
public final class FoodShare {
    /** A side has to be at least this many meals to count as a proper one, or to be worth passing up. */
    public static final int ENOUGH = 4;
    /** With this much of a side, a soldier gives half of it away instead of trading all of it. */
    private static final int PLENTY = 16;
    /** Nobody throws food away if that leaves it with fewer meals than this. */
    public static final int RESERVE = 8;
    /** How much more filling one side has to be than another to be worth a trade. */
    private static final float BETTER = 1.05F;
    /** How far away a comrade can be and still have a say in what's picked up or thrown out. */
    private static final double WANTED_RANGE = 16.0D;

    private FoodShare() {}

    /** One round for {@code soldier}, with the comrades near it. Returns whether anything changed hands. */
    public static boolean share(RecruitEntity soldier, List<RecruitEntity> comrades) {
        return giveBread(soldier, comrades) || giveSide(soldier, comrades) || passUp(soldier, comrades)
                || passLeftovers(soldier, comrades);
    }

    // ---------------------------------------------------------------- what a soldier carries

    /** Food that gets sorted: anything a soldier would eat, except the rare kinds. */
    public static boolean isRation(RecruitEntity soldier, ItemStack stack) {
        return !stack.isEmpty() && soldier.isWantedFood(stack)
                && stack.getRarity() != Rarity.RARE && stack.getRarity() != Rarity.EPIC;
    }

    public static boolean isBread(ItemStack stack) {
        return stack.is(ModTags.BREAD);
    }

    /** How much saturation a meal gives. */
    public static float saturation(RecruitEntity soldier, ItemStack stack) {
        FoodProperties food = stack.getFoodProperties(soldier);
        return food == null ? 0.0F : food.getNutrition() * food.getSaturationModifier() * 2.0F;
    }

    private static float saturation(RecruitEntity soldier, @Nullable Item item) {
        return item == null ? 0.0F : saturation(soldier, new ItemStack(item));
    }

    /** How much bread a soldier has. */
    public static int bread(RecruitEntity soldier) {
        int count = 0;
        for (ItemStack stack : carried(soldier)) {
            if (isBread(stack)) count += stack.getCount();
        }
        return count;
    }

    /** How much of one kind of food a soldier has. */
    public static int count(RecruitEntity soldier, @Nullable Item item) {
        int count = 0;
        for (ItemStack stack : carried(soldier)) {
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    /** The kind of food a soldier carries besides bread: the most filling it has enough of. Null if it has none. */
    @Nullable
    public static Item side(RecruitEntity soldier) {
        Map<Item, Integer> kinds = new LinkedHashMap<>();
        for (ItemStack stack : carried(soldier)) {
            if (!isBread(stack)) kinds.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        Item best = null;
        for (Item item : kinds.keySet()) {
            if (best == null || beats(soldier, item, kinds.get(item), best, kinds.get(best))) best = item;
        }
        return best;
    }

    private static boolean beats(RecruitEntity soldier, Item a, int countA, Item b, int countB) {
        if (countA >= ENOUGH != countB >= ENOUGH) return countA >= ENOUGH;
        int filling = Float.compare(saturation(soldier, a), saturation(soldier, b));
        return filling != 0 ? filling > 0 : countA > countB;
    }

    /** All the food that gets sorted, including what the soldier is eating right now. */
    private static List<ItemStack> carried(RecruitEntity soldier) {
        List<ItemStack> food = new ArrayList<>();
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (isRation(soldier, pack.getItem(i))) food.add(pack.getItem(i));
        }
        if (soldier.isEatingFood() && isRation(soldier, soldier.getMainHandItem())) food.add(soldier.getMainHandItem());
        return food;
    }

    /** Whether this is a third kind of food, which is best eaten first. */
    public static boolean isSpare(RecruitEntity soldier, ItemStack stack) {
        return isRation(soldier, stack) && !isBread(stack) && !stack.is(side(soldier));
    }

    /** Whether a soldier has no use for this: a third kind of food, no more filling than its side. */
    public static boolean isLeftover(RecruitEntity soldier, ItemStack stack) {
        if (!isRation(soldier, stack) || isBread(stack)) return false;
        Item side = side(soldier);
        return !stack.is(side) && saturation(soldier, stack) <= saturation(soldier, side);
    }

    /** How many meals a soldier has no use for. */
    public static int leftovers(RecruitEntity soldier) {
        int count = 0;
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (isLeftover(soldier, pack.getItem(i))) count += pack.getItem(i).getCount();
        }
        return count;
    }

    // ---------------------------------------------------------------- who wants what

    /** Whether a soldier would eat this: bread, its own side, or something more filling. */
    public static boolean wants(RecruitEntity soldier, ItemStack stack) {
        if (!isRation(soldier, stack) || Surplus.mealsToSpare(soldier) <= 0) return false;
        if (isBread(stack)) return true;
        Item side = side(soldier);
        return side == null || stack.is(side) || saturation(soldier, stack) > saturation(soldier, side) * BETTER;
    }

    /** Whether a comrade somewhere near would eat this. */
    public static boolean comradeWants(RecruitEntity soldier, ItemStack stack) {
        if (soldier.getOwnerUUID() == null) return false;
        return !soldier.level().getEntitiesOfClass(RecruitEntity.class, soldier.getBoundingBox().inflate(WANTED_RANGE),
                other -> other != soldier && other.isFit() && soldier.getOwnerUUID().equals(other.getOwnerUUID())
                        && wants(other, stack) && other.getBackpack().canAddItem(stack.copyWithCount(1))).isEmpty();
    }

    /** Whether food out in the world is worth taking along, for the soldier itself or for someone with it. */
    public static boolean worthTaking(RecruitEntity soldier, ItemStack stack) {
        return isRation(soldier, stack) && Surplus.mealsToSpare(soldier) > 0
                && (wants(soldier, stack) || comradeWants(soldier, stack));
    }

    /** Whether there's room for this in the soldier's own upkeep chest, or in the main one. */
    public static boolean canStore(RecruitEntity soldier, ItemStack stack) {
        double range = Config.UPKEEP_RANGE.get();
        List<Stock> own = UpkeepChests.ownStocks(soldier, range, d -> false);
        if (own.stream().anyMatch(s -> s.hasRoomFor(stack))) return true;
        Stock main = UpkeepChests.main(soldier, range, own);
        return main != null && main.hasRoomFor(stack);
    }

    // ---------------------------------------------------------------- 1. two kinds for everyone

    private static boolean giveBread(RecruitEntity soldier, List<RecruitEntity> comrades) {
        int mine = bread(soldier);
        if (mine < ENOUGH * 2) return false;
        RecruitEntity taker = null;
        for (RecruitEntity other : comrades) {
            if (bread(other) > 0 || !hasRoom(other, FoodShare::isBread, soldier)) continue;
            if (taker == null || other.outranks(taker)) taker = other;
        }
        if (taker == null || give(soldier, taker, FoodShare::isBread, Math.min(mine / 2, PLENTY)) <= 0) return false;
        SupplyShare.handOver(soldier, taker, RecruitChatter.Topic.SHARE_FOOD, RecruitChatter.Topic.THANKS_FOOD);
        return true;
    }

    private static boolean giveSide(RecruitEntity soldier, List<RecruitEntity> comrades) {
        Item side = side(soldier);
        int mine = count(soldier, side);
        if (side == null || mine < ENOUGH) return false;
        RecruitEntity taker = null;
        for (RecruitEntity other : comrades) {
            // A lower rank only gets some if there's plenty to go around.
            if (side(other) != null || mine < ENOUGH * 2 && !other.outranks(soldier)) continue;
            if (!hasRoom(other, stack -> stack.is(side), soldier)) continue;
            if (taker == null || other.outranks(taker)) taker = other;
        }
        if (taker == null || give(soldier, taker, stack -> stack.is(side), Math.min((mine + 1) / 2, PLENTY)) <= 0) return false;
        if (taker.outranks(soldier)) {
            SupplyShare.handOver(soldier, taker, RecruitChatter.Topic.FOOD_UP, RecruitChatter.Topic.FOOD_ACCEPT);
        } else {
            SupplyShare.handOver(soldier, taker, RecruitChatter.Topic.SHARE_FOOD, RecruitChatter.Topic.THANKS_FOOD);
        }
        return true;
    }

    // ---------------------------------------------------------------- 2. up the chain of command

    private static boolean passUp(RecruitEntity soldier, List<RecruitEntity> comrades) {
        Item mine = side(soldier);
        int amount = count(soldier, mine);
        if (mine == null) return false;
        RecruitEntity senior = null;
        for (RecruitEntity other : comrades) {
            Item theirs = side(other);
            if (theirs == null || !other.outranks(soldier)) continue;
            if (saturation(soldier, mine) <= saturation(soldier, theirs) * BETTER) continue;
            if (amount < ENOUGH && amount < count(other, theirs)) continue;
            if (senior == null || other.outranks(senior)) senior = other;
        }
        if (senior == null) return false;

        Item theirs = side(senior);
        int moved;
        if (amount >= PLENTY && hasRoom(senior, stack -> stack.is(mine), soldier)) {
            // Enough for both. What the senior had goes on down the line.
            moved = give(soldier, senior, stack -> stack.is(mine), amount / 2);
        } else {
            moved = trade(soldier, mine, senior, theirs);
        }
        if (moved <= 0) return false;
        SupplyShare.handOver(soldier, senior, RecruitChatter.Topic.FOOD_UP, RecruitChatter.Topic.FOOD_ACCEPT);
        return true;
    }

    /** Swaps one soldier's side for the other's. Returns how much went from {@code a} to {@code b}. */
    private static int trade(RecruitEntity a, Item mine, RecruitEntity b, Item theirs) {
        int toB = Math.min(count(a, mine), count(b, theirs) + Surplus.mealsToSpare(b));
        int toA = Math.min(count(b, theirs), toB + Surplus.mealsToSpare(a));
        List<ItemStack> fromA = takeOut(a, stack -> stack.is(mine), toB);
        List<ItemStack> fromB = takeOut(b, stack -> stack.is(theirs), toA);
        fromA.forEach(stack -> stow(b, a, stack));
        fromB.forEach(stack -> stow(a, b, stack));
        return toB;
    }

    /** Puts food in a soldier's pack. What doesn't fit goes back to whoever it came from. */
    private static void stow(RecruitEntity to, RecruitEntity from, ItemStack stack) {
        ItemStack rest = to.getBackpack().addItem(stack);
        if (!rest.isEmpty()) rest = from.getBackpack().addItem(rest);
        if (!rest.isEmpty()) from.throwAway(rest);
    }

    // ---------------------------------------------------------------- 3. leftovers

    private static boolean passLeftovers(RecruitEntity soldier, List<RecruitEntity> comrades) {
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (!isLeftover(soldier, stack)) continue;
            RecruitEntity taker = leftoverTaker(stack, comrades);
            if (taker == null) continue;
            Item item = stack.getItem();
            if (give(soldier, taker, s -> s.is(item), Integer.MAX_VALUE) <= 0) continue;
            SupplyShare.handOver(soldier, taker, RecruitChatter.Topic.FOOD_DOWN, RecruitChatter.Topic.LEFTOVERS);
            return true;
        }
        return false;
    }

    @Nullable
    private static RecruitEntity leftoverTaker(ItemStack stack, List<RecruitEntity> comrades) {
        RecruitEntity taker = null;
        for (RecruitEntity other : comrades) {
            if (!wants(other, stack) || !other.getBackpack().canAddItem(stack.copyWithCount(1))) continue;
            if (taker == null || other.outranks(taker)) taker = other;
        }
        return taker;
    }

    /** Whether someone nearby would take a leftover off this soldier's hands. */
    static boolean canPassLeftovers(RecruitEntity soldier, List<RecruitEntity> comrades) {
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (isLeftover(soldier, pack.getItem(i)) && leftoverTaker(pack.getItem(i), comrades) != null) return true;
        }
        return false;
    }

    /** The first leftover nobody near wants and no upkeep chest has room for, or an empty stack. */
    static ItemStack nextToToss(RecruitEntity soldier) {
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (!isLeftover(soldier, stack) || SupplyShare.meals(soldier) - stack.getCount() < RESERVE) continue;
            if (!comradeWants(soldier, stack) && !canStore(soldier, stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Throws out food nobody has a use for, one kind at a time, as long as there's enough left to eat. */
    static boolean tossLeftovers(RecruitEntity soldier) {
        ItemStack next = nextToToss(soldier);
        if (next.isEmpty()) return false;
        Item item = next.getItem();
        int spare = SupplyShare.meals(soldier) - RESERVE;
        for (ItemStack stack : takeOut(soldier, s -> s.is(item), spare)) soldier.throwAway(stack);
        soldier.getChatter().event(RecruitChatter.Topic.TOSS_FOOD);
        return true;
    }

    // ---------------------------------------------------------------- helpers

    /** Whether {@code taker} may carry more food, and has a place for the kind {@code giver} would hand over. */
    private static boolean hasRoom(RecruitEntity taker, Predicate<ItemStack> kind, RecruitEntity giver) {
        if (Surplus.mealsToSpare(taker) <= 0) return false;
        int slot = giver.findBackpackSlot(kind);
        return slot >= 0 && taker.getBackpack().canAddItem(giver.getBackpack().getItem(slot).copyWithCount(1));
    }

    /** Hands over up to {@code amount} meals of a kind, and no more than the other may carry. Returns how many went. */
    static int give(RecruitEntity from, RecruitEntity to, Predicate<ItemStack> kind, int amount) {
        int given = SupplyShare.move(from.getBackpack(), to.getBackpack(), kind, Math.min(amount, Surplus.mealsToSpare(to)));
        if (given > 0) to.getChatter().onFoundFood();
        return given;
    }

    private static List<ItemStack> takeOut(RecruitEntity soldier, Predicate<ItemStack> kind, int amount) {
        List<ItemStack> out = new ArrayList<>();
        SimpleContainer pack = soldier.getBackpack();
        for (int i = 0; i < pack.getContainerSize() && amount > 0; i++) {
            ItemStack stack = pack.getItem(i);
            if (stack.isEmpty() || !kind.test(stack)) continue;
            ItemStack part = pack.removeItem(i, amount);
            amount -= part.getCount();
            out.add(part);
        }
        return out;
    }
}
