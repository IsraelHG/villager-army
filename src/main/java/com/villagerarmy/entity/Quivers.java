package com.villagerarmy.entity;

import com.villagerarmy.registry.ModTags;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * Quivers from other mods, such as the Supplementaries quiver, which hold several stacks of arrows.
 * A recruit wears one in its quiver slot and shoots from it before touching the arrows in its pack.
 *
 * <p>There's no dependency on any quiver mod: a quiver is any item in the {@code villagerarmy:quivers}
 * tag (or with "quiver" in its name) that stores its contents the standard Forge way, as an item
 * handler. That covers the Supplementaries quiver and most others.
 */
public final class Quivers {
    private Quivers() {}

    /** Whether any item is a quiver by its name. Items don't change once the game is running. */
    @Nullable
    private static Boolean namedQuivers;

    /** Whether the game has any quivers at all. Plain Minecraft doesn't, so the slot stays hidden there. */
    public static boolean exist() {
        var tags = ForgeRegistries.ITEMS.tags();
        if (tags != null && !tags.getTag(ModTags.QUIVERS).isEmpty()) return true;
        if (namedQuivers == null) {
            namedQuivers = ForgeRegistries.ITEMS.getValues().stream().anyMatch(item -> isQuiver(new ItemStack(item)));
        }
        return namedQuivers;
    }

    /** Whether an item can go in a recruit's quiver slot. */
    public static boolean isQuiver(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModTags.QUIVERS)) return true;
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && id.getPath().contains("quiver") && handlerOf(stack) != null;
    }

    /** The item handler of a quiver, or null if the item doesn't store items. */
    @Nullable
    public static IItemHandler handlerOf(ItemStack quiver) {
        if (quiver.isEmpty()) return null;
        return quiver.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
    }

    /** Arrows left in a quiver. */
    public static int arrows(ItemStack quiver) {
        IItemHandler handler = handlerOf(quiver);
        return handler == null ? 0 : arrows(handler);
    }

    /** Whether there's a plain arrow left. */
    public static boolean hasPlain(IItemHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (isPlain(handler.getStackInSlot(i))) return true;
        }
        return false;
    }

    /** How many arrows the handler holds. */
    public static int arrows(IItemHandler handler) {
        int count = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.getItem() instanceof ArrowItem) count += stack.getCount();
        }
        return count;
    }

    /**
     * Takes one arrow out of a quiver for a shot, or returns null if it's empty. Plain arrows go
     * first; tipped, spectral and other special arrows are saved for when those run out. With
     * {@code free} (an Infinity bow) plain arrows are only looked at, not used up.
     */
    @Nullable
    public static ItemStack takeArrow(IItemHandler handler, boolean free) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (!(stack.getItem() instanceof ArrowItem) || isPlain(stack) != (pass == 0)) continue;
                if (free && isPlain(stack)) return stack.copyWithCount(1);
                ItemStack taken = handler.extractItem(i, 1, false);
                if (!taken.isEmpty()) return taken;
            }
        }
        return null;
    }

    /** A plain arrow, as opposed to tipped, spectral or modded ones with something extra. */
    public static boolean isPlain(ItemStack stack) {
        return stack.is(Items.ARROW);
    }

    /** Order for arrows: plain ones first, then the rest grouped by kind. */
    public static final java.util.Comparator<ItemStack> ARROW_ORDER = java.util.Comparator
            .comparing((ItemStack s) -> !isPlain(s))
            .thenComparing(s -> String.valueOf(ForgeRegistries.ITEMS.getKey(s.getItem())))
            .thenComparing(s -> s.getTag() == null ? "" : s.getTag().toString());

    /**
     * Sorts a quiver: plain arrows in the first slots, special arrows after them, with like arrows
     * stacked together. Returns anything that no longer fits (normally nothing).
     */
    public static java.util.List<ItemStack> sort(IItemHandler handler) {
        java.util.List<ItemStack> arrows = new java.util.ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!(stack.getItem() instanceof ArrowItem)) continue;
            ItemStack taken = handler.extractItem(i, stack.getCount(), false);
            if (!taken.isEmpty()) arrows.add(taken);
        }
        arrows.sort(ARROW_ORDER);
        java.util.List<ItemStack> left = new java.util.ArrayList<>();
        for (ItemStack stack : arrows) {
            ItemStack rest = stack;
            for (int i = 0; i < handler.getSlots() && !rest.isEmpty(); i++) rest = handler.insertItem(i, rest, false);
            if (!rest.isEmpty()) left.add(rest);
        }
        return left;
    }

    /** Takes up to {@code amount} arrows out of a quiver, special arrows last. */
    public static java.util.List<ItemStack> take(IItemHandler handler, int amount) {
        java.util.List<ItemStack> taken = new java.util.ArrayList<>();
        int left = amount;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < handler.getSlots() && left > 0; i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (!(stack.getItem() instanceof ArrowItem) || isPlain(stack) != (pass == 0)) continue;
                ItemStack part = handler.extractItem(i, Math.min(left, stack.getCount()), false);
                left -= part.getCount();
                if (!part.isEmpty()) taken.add(part);
            }
        }
        return taken;
    }

    /**
     * Moves plain arrows from {@code pack} into the quiver, and has special ones make way for them if it's
     * full. Special arrows stay in the pack, where the extra ones get put away. Returns how many moved.
     */
    public static int refill(IItemHandler quiver, net.minecraft.world.Container pack) {
        int moved = 0;
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            if (!isPlain(stack)) continue;
            ItemStack rest = store(quiver, stack.copy());
            moved += stack.getCount() - rest.getCount();
            pack.setItem(i, rest);
            if (rest.isEmpty()) continue;
            int count = rest.getCount();
            if (trade(quiver, pack, i)) moved += count;
        }
        if (moved > 0) for (ItemStack rest : sort(quiver)) {
            // Shouldn't happen, but nothing is ever lost: back into the pack it goes.
            ItemStack spill = rest;
            for (int i = 0; i < pack.getContainerSize() && !spill.isEmpty(); i++) {
                if (pack.getItem(i).isEmpty()) {
                    pack.setItem(i, spill);
                    spill = ItemStack.EMPTY;
                }
            }
        }
        return moved;
    }

    /** Swaps the plain arrows in a slot of the pack for special ones out of the quiver, if it has any. */
    private static boolean trade(IItemHandler quiver, net.minecraft.world.Container pack, int slot) {
        for (int i = 0; i < quiver.getSlots(); i++) {
            ItemStack special = quiver.getStackInSlot(i);
            if (!(special.getItem() instanceof ArrowItem) || isPlain(special)) continue;
            int count = special.getCount();
            if (quiver.extractItem(i, count, true).getCount() < count) continue;
            ItemStack out = quiver.extractItem(i, count, false);
            if (store(quiver, pack.getItem(slot).copy(), true).isEmpty()) {
                store(quiver, pack.getItem(slot).copy());
                pack.setItem(slot, out);
                return true;
            }
            store(quiver, out);
        }
        return false;
    }

    /** Puts arrows into the handler and returns whatever didn't fit. */
    public static ItemStack store(IItemHandler handler, ItemStack arrows) {
        return store(handler, arrows, false);
    }

    private static ItemStack store(IItemHandler handler, ItemStack arrows, boolean simulate) {
        ItemStack rest = arrows;
        // Top up stacks of the same arrow first, then use empty slots.
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int i = 0; i < handler.getSlots() && !rest.isEmpty(); i++) {
                boolean empty = handler.getStackInSlot(i).isEmpty();
                if (empty == (pass == 0)) continue;
                rest = handler.insertItem(i, rest, simulate);
            }
        }
        return rest;
    }
}
