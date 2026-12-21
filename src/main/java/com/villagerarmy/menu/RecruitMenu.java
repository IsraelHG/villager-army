package com.villagerarmy.menu;

import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.Quivers;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Recruit screen: 4 armor slots left of the recruit with the quiver slot under them, main hand and
 * offhand to its right, a 9-slot backpack and the player's inventory. Synced numbers: food, XP level, XP progress (per mille),
 * service XP, attack damage (tenths) and armor (tenths), the last two worked out on the server
 * because the client doesn't know every attribute bonus.
 */
public class RecruitMenu extends AbstractContainerMenu {
    public static final int EQUIPMENT_SLOTS = 6;
    public static final int BACKPACK_START = EQUIPMENT_SLOTS;
    public static final int QUIVER_SLOT = EQUIPMENT_SLOTS + RecruitEntity.BACKPACK_SIZE;
    public static final int RECRUIT_SLOT_COUNT = QUIVER_SLOT + 1;

    /** Slot layout, shared with the screen. */
    public static final int ARMOR_X = 8;
    public static final int TOP_Y = 20;
    public static final int HANDS_X = 92;
    public static final int GRID_X = 35;
    public static final int BACKPACK_Y = 155;
    public static final int INVENTORY_Y = 187;
    public static final int HOTBAR_Y = 245;

    public static final int DATA_FOOD = 0;
    public static final int DATA_XP_LEVEL = 1;
    public static final int DATA_XP_PROGRESS = 2;
    public static final int DATA_MERIT = 3;
    public static final int DATA_ATTACK_TENTHS = 4;
    public static final int DATA_ARMOR_TENTHS = 5;
    public static final int DATA_FORM = 6;
    public static final int DATA_DAYS_SERVICE = 7;
    public static final int DATA_DAYS_GRADE = 8;
    /** Free slots at the next rank: {@link #SLOTS_UNLIMITED}, or 0 and up. */
    public static final int DATA_SLOTS_FREE = 9;
    public static final int DATA_ARMY_SIZE = 10;
    /** Lifetime totals of each achievement follow, in {@link Achievement} order. */
    private static final int DATA_ACHIEVEMENTS = 11;
    private static final int DATA_COUNT = DATA_ACHIEVEMENTS + Achievement.values().length;
    public static final int SLOTS_UNLIMITED = -1;

    @Nullable
    private final RecruitEntity recruit;
    private final ContainerData data;

    /** Server side. */
    public RecruitMenu(int id, Inventory playerInventory, RecruitEntity recruit) {
        this(id, playerInventory, recruit, new RecruitEquipmentContainer(recruit), recruit.getBackpack(),
                recruit.getQuiverSlot(), serverData(recruit));
    }

    /** Client side, built from the entity id the server sends. */
    public static RecruitMenu fromNetwork(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        Entity entity = playerInventory.player.level().getEntity(buf.readVarInt());
        if (entity instanceof RecruitEntity recruit) {
            return new RecruitMenu(id, playerInventory, recruit, new RecruitEquipmentContainer(recruit),
                    recruit.getBackpack(), recruit.getQuiverSlot(), new SimpleContainerData(DATA_COUNT));
        }
        return new RecruitMenu(id, playerInventory, null, new SimpleContainer(EQUIPMENT_SLOTS),
                new SimpleContainer(RecruitEntity.BACKPACK_SIZE), new SimpleContainer(1), new SimpleContainerData(DATA_COUNT));
    }

    private RecruitMenu(int id, Inventory playerInventory, @Nullable RecruitEntity recruit,
                        Container equipment, Container backpack, Container quiver, ContainerData data) {
        super(ModMenus.RECRUIT.get(), id);
        this.recruit = recruit;
        this.data = data;

        // Armor column, left of the recruit preview.
        addSlot(new ArmorSlot(equipment, 0, ARMOR_X, TOP_Y, EquipmentSlot.HEAD, InventoryMenu.EMPTY_ARMOR_SLOT_HELMET));
        addSlot(new ArmorSlot(equipment, 1, ARMOR_X, TOP_Y + 18, EquipmentSlot.CHEST, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE));
        addSlot(new ArmorSlot(equipment, 2, ARMOR_X, TOP_Y + 36, EquipmentSlot.LEGS, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS));
        addSlot(new ArmorSlot(equipment, 3, ARMOR_X, TOP_Y + 54, EquipmentSlot.FEET, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS));
        // Hands, right of the preview.
        addSlot(new Slot(equipment, 4, HANDS_X, TOP_Y + 50));
        Slot offhand = new Slot(equipment, 5, HANDS_X, TOP_Y + 68);
        offhand.setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD);
        addSlot(offhand);
        // Backpack.
        for (int i = 0; i < RecruitEntity.BACKPACK_SIZE; i++) {
            addSlot(new Slot(backpack, i, GRID_X + i * 18, BACKPACK_Y));
        }
        // Quiver, under the armor.
        addSlot(new QuiverSlot(quiver, ARMOR_X, TOP_Y + 72, recruit));
        // Player inventory and hotbar.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, GRID_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, GRID_X + col * 18, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    private static ContainerData serverData(RecruitEntity recruit) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_FOOD -> recruit.getFoodData().getFoodLevel();
                    case DATA_XP_LEVEL -> Math.min(recruit.getExperienceLevel(), Short.MAX_VALUE);
                    case DATA_XP_PROGRESS -> (int) (recruit.getExperienceProgress() * 1000.0F);
                    case DATA_MERIT -> clamp(recruit.getServiceRecord().merit());
                    case DATA_FORM -> clamp(Math.round(recruit.getServiceRecord().form()));
                    case DATA_DAYS_SERVICE -> clamp(recruit.getServiceRecord().daysInService(ServiceRecord.clock(recruit.level())));
                    case DATA_DAYS_GRADE -> clamp(recruit.getServiceRecord().daysInGrade(ServiceRecord.clock(recruit.level())));
                    case DATA_SLOTS_FREE -> freeSlots(recruit);
                    case DATA_ARMY_SIZE -> recruit.getOwnerUUID() == null || recruit.getServer() == null ? 0
                            : clamp(ArmyData.get(recruit.getServer()).armySize(recruit.getOwnerUUID()));
                    case DATA_ATTACK_TENTHS -> tenths(recruit.getAttributeValue(Attributes.ATTACK_DAMAGE));
                    case DATA_ARMOR_TENTHS -> tenths(recruit.getAttributeValue(Attributes.ARMOR));
                    default -> index >= DATA_ACHIEVEMENTS && index < DATA_COUNT
                            ? clamp(Math.round(recruit.getServiceRecord().total(Achievement.values()[index - DATA_ACHIEVEMENTS])))
                            : 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    /** A soldier's lifetime total of an achievement, as synced to the screen. */
    public int achievementTotal(Achievement achievement) {
        return getData(DATA_ACHIEVEMENTS + achievement.ordinal());
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(Short.MAX_VALUE, value));
    }

    private static int freeSlots(RecruitEntity recruit) {
        Rank next = recruit.getRank().displayNext();
        if (next == null || !next.isLimited()) return SLOTS_UNLIMITED;
        if (recruit.getOwnerUUID() == null || recruit.getServer() == null) return 0;
        ArmyData army = ArmyData.get(recruit.getServer());
        UUID owner = recruit.getOwnerUUID();
        return clamp(next.slots(army.armySize(owner)) - army.count(owner, next));
    }

    /** Data slots travel as shorts, so values are clamped. */
    private static int tenths(double value) {
        return (int) Math.max(0, Math.min(Short.MAX_VALUE, Math.round(value * 10.0D)));
    }

    /** The recruit this menu shows. */
    @Nullable
    public RecruitEntity getRecruit() {
        return recruit;
    }

    /** A synced value, such as health or days in service, by its {@code DATA_} index. */
    public int getData(int index) {
        return data.get(index);
    }

    @Override
    public boolean stillValid(Player player) {
        // No distance limit: the screen stays open while the recruit walks off. It only closes if the
        // recruit dies or unloads (or changes dimension).
        return recruit != null && recruit.isAlive() && !recruit.isRemoved() && recruit.level() == player.level();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int playerStart = RECRUIT_SLOT_COUNT;
        int playerEnd = this.slots.size();

        if (index < RECRUIT_SLOT_COUNT) {
            if (!moveItemStackTo(stack, playerStart, playerEnd, true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            Slot quiverSlot = this.slots.get(QUIVER_SLOT);
            if (Quivers.isQuiver(stack) && quiverSlot.isActive() && !quiverSlot.hasItem()) {
                moved = moveItemStackTo(stack, QUIVER_SLOT, QUIVER_SLOT + 1, false);
            }
            if (recruit != null) {
                for (int i = 0; i < 4 && !moved; i++) {
                    Slot armor = this.slots.get(i);
                    if (!armor.hasItem() && armor.mayPlace(stack)) {
                        moved = moveItemStackTo(stack, i, i + 1, false);
                    }
                }
            }
            if (!moved && !moveItemStackTo(stack, BACKPACK_START, QUIVER_SLOT, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }

    /**
     * Takes one quiver; the recruit shoots its arrows before the ones in its pack. Only bowmen and
     * crossbowmen have one: for anyone else the slot is hidden.
     */
    private static class QuiverSlot extends Slot {
        @Nullable private final RecruitEntity recruit;

        QuiverSlot(Container container, int x, int y, @Nullable RecruitEntity recruit) {
            super(container, 0, x, y);
            this.recruit = recruit;
        }

        @Override
        public boolean isActive() {
            return recruit == null || recruit.usesQuiver() || hasItem();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Quivers.isQuiver(stack);
        }
    }

    private class ArmorSlot extends Slot {
        private final EquipmentSlot equipmentSlot;

        ArmorSlot(Container container, int index, int x, int y, EquipmentSlot equipmentSlot,
                  net.minecraft.resources.ResourceLocation icon) {
            super(container, index, x, y);
            this.equipmentSlot = equipmentSlot;
            setBackground(InventoryMenu.BLOCK_ATLAS, icon);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return recruit != null && stack.canEquip(equipmentSlot, recruit);
        }
    }
}
