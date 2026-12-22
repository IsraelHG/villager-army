package com.villagerarmy.entity;

import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a soldier on supply duty carries between depots, apart from its own pack so it never eats the
 * army's food on the way. Nine stacks, or eighteen for a Quartermaster.
 */
public final class SupplyLoad {
    public static final int SLOTS = 9;
    public static final int QUARTERMASTER_SLOTS = 18;

    private final RecruitEntity recruit;
    private final SimpleContainer items = new SimpleContainer(QUARTERMASTER_SLOTS);

    SupplyLoad(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Stacks this soldier can carry. */
    public int slots() {
        Training training = recruit.getTraining();
        return training.primary() == Specialty.QUARTERMASTER || training.second() == Specialty.QUARTERMASTER
                ? QUARTERMASTER_SLOTS : SLOTS;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    /** The first thing in the load, or an empty stack. */
    public ItemStack first() {
        for (int i = 0; i < items.getContainerSize(); i++) {
            if (!items.getItem(i).isEmpty()) return items.getItem(i);
        }
        return ItemStack.EMPTY;
    }

    /** Adds a stack, topping up others like it first. Returns what didn't fit. */
    public ItemStack add(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < slots() && !rest.isEmpty(); i++) {
                ItemStack held = items.getItem(i);
                if (pass == 0 && !held.isEmpty() && ItemStack.isSameItemSameTags(held, rest)) {
                    int moved = Math.min(rest.getCount(), held.getMaxStackSize() - held.getCount());
                    if (moved <= 0) continue;
                    held.grow(moved);
                    rest.shrink(moved);
                } else if (pass == 1 && held.isEmpty()) {
                    items.setItem(i, rest.split(rest.getMaxStackSize()));
                }
            }
        }
        update();
        return rest;
    }

    /** Takes everything out of the load. */
    public List<ItemStack> takeAll() {
        List<ItemStack> all = new ArrayList<>(items.removeAllItems());
        all.removeIf(ItemStack::isEmpty);
        update();
        return all;
    }

    private void update() {
        recruit.setCarryingLoad(!isEmpty());
    }

    ListTag save() {
        ListTag list = new ListTag();
        for (int i = 0; i < items.getContainerSize(); i++) {
            if (!items.getItem(i).isEmpty()) list.add(items.getItem(i).save(new CompoundTag()));
        }
        return list;
    }

    void load(CompoundTag tag, String key) {
        items.clearContent();
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), items.getContainerSize()); i++) items.setItem(i, ItemStack.of(list.getCompound(i)));
        update();
    }
}
