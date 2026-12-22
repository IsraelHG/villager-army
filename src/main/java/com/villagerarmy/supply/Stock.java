package com.villagerarmy.supply;

import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * What's in a depot, and moving things in and out. Works through Forge item handlers, so any mod's
 * chest or barrel will do, and leaves an armory's reserved row alone.
 */
public record Stock(Depot depot, IItemHandler items) {
    public static final Predicate<ItemStack> ARROWS = stack -> stack.getItem() instanceof ArrowItem;

    /** How many matching items there are. */
    public int count(Predicate<ItemStack> test) {
        int count = 0;
        for (int i = depot.firstSlot(); i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty() && test.test(stack)) count += stack.getCount();
        }
        return count;
    }

    /** How many usable pieces of a kind of gear there are. */
    public int count(GearKind kind) {
        return count(stack -> GearKind.of(stack) == kind && GearKind.isUsable(stack));
    }

    /** Whether there is any matching item. */
    public boolean has(Predicate<ItemStack> test) {
        return best(test, stack -> 0.0D) >= 0;
    }

    /** The slot of the matching item that scores highest, or -1. */
    public int best(Predicate<ItemStack> test, ToDoubleFunction<ItemStack> score) {
        int best = -1;
        double highest = Double.NEGATIVE_INFINITY;
        for (int i = depot.firstSlot(); i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (stack.isEmpty() || !test.test(stack)) continue;
            double value = score.applyAsDouble(stack);
            if (value > highest) {
                highest = value;
                best = i;
            }
        }
        return best;
    }

    /**
     * Moves up to {@code amount} matching items out, handing each stack to {@code into}, which returns
     * what it couldn't take. Returns how many moved. Nothing is lost: whatever doesn't fit stays.
     */
    public int take(Predicate<ItemStack> test, int amount, Function<ItemStack, ItemStack> into) {
        int moved = 0;
        for (int i = depot.firstSlot(); i < items.getSlots() && moved < amount; i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty() && test.test(stack)) moved += takeFrom(i, amount - moved, into);
        }
        return moved;
    }

    /** {@link #take}, from one slot. */
    public int takeFrom(int slot, int amount, Function<ItemStack, ItemStack> into) {
        ItemStack out = items.extractItem(slot, amount, false);
        if (out.isEmpty()) return 0;
        int had = out.getCount();
        ItemStack rest = into.apply(out.copy());
        int left = rest.getCount();
        // Straight back where it came from: there was room for it a moment ago.
        if (left > 0) items.insertItem(slot, rest.copy(), false);
        return had - left;
    }

    /** Puts a stack in, topping up matching stacks first. Returns what didn't fit. */
    public ItemStack put(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int i = depot.firstSlot(); i < items.getSlots() && !rest.isEmpty(); i++) {
                if (items.getStackInSlot(i).isEmpty() == (pass == 0)) continue;
                rest = items.insertItem(i, rest, false);
            }
        }
        return rest;
    }

    /** Whether at least part of a stack would fit. */
    public boolean hasRoomFor(ItemStack stack) {
        for (int i = depot.firstSlot(); i < items.getSlots(); i++) {
            if (items.insertItem(i, stack.copy(), true).getCount() < stack.getCount()) return true;
        }
        return false;
    }

    /** Whether there's an empty slot soldiers may use. */
    public boolean hasEmptySlot() {
        for (int i = depot.firstSlot(); i < items.getSlots(); i++) {
            if (items.getStackInSlot(i).isEmpty()) return true;
        }
        return false;
    }
}
