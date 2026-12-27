package com.villagerarmy.entity;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What a soldier carries more of than it needs, which belongs in an upkeep chest:
 * <ul>
 *   <li><b>Food:</b> kinds it has no use for (see {@link FoodShare}), then anything over {@link #MAX_MEALS},
 *       bread first.</li>
 *   <li><b>Arrows:</b> anything over one slot of the pack, special arrows first. What's in the quiver
 *       doesn't count, and an archer never goes below {@link #ARROW_RESERVE} arrows for it.</li>
 * </ul>
 */
public final class Surplus {
    /** The most food a soldier carries. */
    public static final int MAX_MEALS = 64;
    /** What an archer keeps, whatever kind and however many slots they take. */
    public static final int ARROW_RESERVE = 64;

    private static final Predicate<ItemStack> ARROWS = stack -> stack.getItem() instanceof ArrowItem;

    private Surplus() {}

    // ---------------------------------------------------------------- food

    public static int meals(RecruitEntity soldier) {
        return Math.max(FoodShare.leftovers(soldier), SupplyShare.meals(soldier) - MAX_MEALS);
    }

    /** How much more food a soldier has room for before it carries too much. */
    public static int mealsToSpare(RecruitEntity soldier) {
        return Math.max(0, MAX_MEALS - SupplyShare.meals(soldier));
    }

    /** The food to put away next, or an empty stack. */
    public static ItemStack nextMeal(RecruitEntity soldier) {
        if (meals(soldier) <= 0) return ItemStack.EMPTY;
        SimpleContainer pack = soldier.getBackpack();
        // Bread first, as long as enough of it is left.
        boolean bread = FoodShare.side(soldier) == null || FoodShare.bread(soldier) - meals(soldier) >= FoodShare.RESERVE;
        ItemStack next = ItemStack.EMPTY;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (FoodShare.isLeftover(soldier, stack)) return stack;
            if (!FoodShare.isRation(soldier, stack) || FoodShare.isBread(stack) != bread) continue;
            // Small stacks first, to free up slots.
            if (next.isEmpty() || stack.getCount() < next.getCount()) next = stack;
        }
        return next;
    }

    /** Hands extra food to {@code into}, which returns what it couldn't take. Returns how much went. */
    public static int putMeals(RecruitEntity soldier, Function<ItemStack, ItemStack> into) {
        return put(soldier, into, () -> nextMeal(soldier), () -> meals(soldier));
    }

    // ---------------------------------------------------------------- arrows

    /**
     * How many arrows a soldier could put away. {@code reserve} is what an archer has to have left; it
     * can be less than usual at a chest with plain arrows, since it takes those in exchange.
     */
    public static int arrows(RecruitEntity soldier, int reserve) {
        SimpleContainer pack = soldier.getBackpack();
        stack(pack);
        int kept = keptSlot(pack);
        int extra = 0;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            if (i != kept && ARROWS.test(pack.getItem(i))) extra += pack.getItem(i).getCount();
        }
        return soldier.isHoldingRangedWeapon() ? Math.max(0, Math.min(extra, SupplyShare.arrows(soldier) - reserve)) : extra;
    }

    /** The arrows to put away next: special ones, then plain ones. An empty stack if there are none. */
    public static ItemStack nextArrows(RecruitEntity soldier, int reserve) {
        if (arrows(soldier, reserve) <= 0) return ItemStack.EMPTY;
        SimpleContainer pack = soldier.getBackpack();
        int kept = keptSlot(pack);
        ItemStack plain = ItemStack.EMPTY;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (i == kept || !ARROWS.test(stack)) continue;
            if (!Quivers.isPlain(stack)) return stack;
            plain = stack;
        }
        return plain;
    }

    /** Hands extra arrows to {@code into}, which returns what it couldn't take. Returns how many went. */
    public static int putArrows(RecruitEntity soldier, int reserve, Function<ItemStack, ItemStack> into) {
        return put(soldier, into, () -> nextArrows(soldier, reserve), () -> arrows(soldier, reserve));
    }

    /** The one slot of arrows that stays in the pack: the biggest stack of plain ones, or else of any. */
    private static int keptSlot(SimpleContainer pack) {
        int kept = -1;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (!ARROWS.test(stack)) continue;
            if (kept < 0) {
                kept = i;
                continue;
            }
            ItemStack best = pack.getItem(kept);
            boolean plain = Quivers.isPlain(stack);
            if (plain != Quivers.isPlain(best) ? plain : stack.getCount() > best.getCount()) kept = i;
        }
        return kept;
    }

    /** Puts arrows of a kind together, so half stacks don't pass for extra ones. */
    private static void stack(SimpleContainer pack) {
        for (int i = 1; i < pack.getContainerSize(); i++) {
            ItemStack from = pack.getItem(i);
            if (!ARROWS.test(from)) continue;
            for (int j = 0; j < i && !from.isEmpty(); j++) {
                ItemStack to = pack.getItem(j);
                if (!ItemStack.isSameItemSameTags(from, to)) continue;
                int moved = Math.min(from.getCount(), to.getMaxStackSize() - to.getCount());
                if (moved <= 0) continue;
                to.grow(moved);
                from.shrink(moved);
                pack.setChanged();
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static int put(RecruitEntity soldier, Function<ItemStack, ItemStack> into,
                           java.util.function.Supplier<ItemStack> next, java.util.function.IntSupplier extra) {
        int moved = 0;
        while (true) {
            ItemStack stack = next.get();
            if (stack.isEmpty()) break;
            int amount = Math.min(stack.getCount(), extra.getAsInt());
            // Offered as a copy and only taken out once it's in the chest, so nothing can get lost.
            int went = amount - into.apply(stack.copyWithCount(amount)).getCount();
            stack.shrink(went);
            moved += went;
            if (went < amount) break;
        }
        if (moved > 0) soldier.getBackpack().setChanged();
        return moved;
    }
}
