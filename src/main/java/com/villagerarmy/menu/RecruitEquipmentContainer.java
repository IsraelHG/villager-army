package com.villagerarmy.menu;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Exposes a recruit's armor and hand slots as a container, so menu slots can edit them. */
public class RecruitEquipmentContainer implements Container {
    public static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private final RecruitEntity recruit;

    /** Wraps the recruit's armor and hand slots as a container. */
    public RecruitEquipmentContainer(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    @Override
    public int getContainerSize() {
        return SLOTS.length;
    }

    @Override
    public boolean isEmpty() {
        for (EquipmentSlot slot : SLOTS) {
            if (!recruit.getItemBySlot(slot).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int index) {
        return recruit.getItemBySlot(SLOTS[index]);
    }

    @Override
    public ItemStack removeItem(int index, int count) {
        ItemStack current = getItem(index);
        if (current.isEmpty() || count <= 0) return ItemStack.EMPTY;
        ItemStack taken = current.split(count);
        setItem(index, current);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        ItemStack current = getItem(index);
        recruit.setItemSlot(SLOTS[index], ItemStack.EMPTY);
        return current;
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        recruit.setItemSlot(SLOTS[index], stack);
        // A weapon the commander hands over is theirs to choose: the soldier won't swap it.
        if (SLOTS[index] == EquipmentSlot.MAINHAND) recruit.getWeaponCare().onIssued(stack);
        // So is armor they put on: it stays on that soldier.
        recruit.setArmorIssued(SLOTS[index], !stack.isEmpty());
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return recruit.isAlive() && !recruit.isRemoved() && recruit.level() == player.level();
    }

    @Override
    public void clearContent() {
        for (EquipmentSlot slot : SLOTS) {
            recruit.setItemSlot(slot, ItemStack.EMPTY);
        }
    }
}
