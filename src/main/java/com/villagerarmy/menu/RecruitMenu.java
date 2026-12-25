package com.villagerarmy.menu;

import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.PromotionBoard;
import com.villagerarmy.army.PromotionRequirements;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.Quivers;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.Growth;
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
    /** The high bits of merit, which can pass what one data slot holds. */
    private static final int DATA_MERIT_HIGH = 11;
    /** Lifetime totals of each achievement follow, in {@link Achievement} order. */
    private static final int DATA_ACHIEVEMENTS = 12;
    /** The rank the soldier is up for, plus one (0 at the top). */
    private static final int DATA_TARGET = DATA_ACHIEVEMENTS + Achievement.values().length;
    /** 1 when that rank waits for the commander's approval. */
    private static final int DATA_APPROVAL = DATA_TARGET + 1;
    /** One bit per {@link PromotionRequirements.Kind} that applies to that rank. */
    private static final int DATA_CHECK_MASK = DATA_TARGET + 2;
    /** What it has and what it needs for each requirement, four slots each (two wide values). */
    private static final int DATA_CHECKS = DATA_TARGET + 3;
    /** Damage its rank adds, in hundredths. */
    public static final int DATA_RANK_DAMAGE = DATA_CHECKS + 4 * PromotionRequirements.Kind.values().length;
    /** Knockback resistance its rank adds, in tenths of a percent. */
    public static final int DATA_RANK_KNOCKBACK = DATA_RANK_DAMAGE + 1;
    /** What each {@link ClassBonus} comes to at its rank, in hundredths. */
    private static final int DATA_CLASS_BONUS = DATA_RANK_DAMAGE + 2;
    private static final int DATA_COUNT = DATA_CLASS_BONUS + ClassBonus.values().length;
    /** Data slots travel as shorts, so a wide value is split into two slots of 15 bits. */
    private static final int WIDE_BITS = 15;
    private static final int WIDE_MASK = (1 << WIDE_BITS) - 1;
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
            // Worked out at most once a tick, however many slots are read.
            private long checkedAt = Long.MIN_VALUE;
            @Nullable private Rank target;
            private final int[] checks = new int[1 + 2 * PromotionRequirements.Kind.values().length];

            private void refresh() {
                long tick = recruit.level().getGameTime();
                if (tick == checkedAt) return;
                checkedAt = tick;
                java.util.Arrays.fill(checks, 0);
                target = null;
                if (recruit.getServer() == null) return;
                ArmyData army = ArmyData.get(recruit.getServer());
                long now = ServiceRecord.clock(recruit.level());
                target = PromotionBoard.targetOf(recruit, army, now, 1.0F);
                if (target == null) return;
                for (PromotionRequirements.Check check : PromotionRequirements.of(recruit, target, now, 1.0F)) {
                    int k = check.kind().ordinal();
                    checks[0] |= 1 << k;
                    checks[1 + 2 * k] = Math.max(0, check.have());
                    checks[2 + 2 * k] = Math.max(0, check.need());
                }
            }

            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_FOOD -> recruit.getFoodData().getFoodLevel();
                    case DATA_XP_LEVEL -> Math.min(recruit.getExperienceLevel(), Short.MAX_VALUE);
                    case DATA_XP_PROGRESS -> (int) (recruit.getExperienceProgress() * 1000.0F);
                    case DATA_MERIT -> recruit.getServiceRecord().merit() & WIDE_MASK;
                    case DATA_MERIT_HIGH -> recruit.getServiceRecord().merit() >>> WIDE_BITS & WIDE_MASK;
                    case DATA_FORM -> clamp(Math.round(recruit.getServiceRecord().form()));
                    case DATA_DAYS_SERVICE -> clamp(recruit.getServiceRecord().daysInService(ServiceRecord.clock(recruit.level())));
                    case DATA_DAYS_GRADE -> clamp(recruit.getServiceRecord().daysInGrade(ServiceRecord.clock(recruit.level())));
                    case DATA_SLOTS_FREE -> { refresh(); yield freeSlots(recruit, target); }
                    case DATA_ARMY_SIZE -> recruit.getOwnerUUID() == null || recruit.getServer() == null ? 0
                            : clamp(ArmyData.get(recruit.getServer()).armySize(recruit.getOwnerUUID()));
                    case DATA_ATTACK_TENTHS -> tenths(recruit.getAttributeValue(Attributes.ATTACK_DAMAGE));
                    case DATA_ARMOR_TENTHS -> tenths(recruit.getAttributeValue(Attributes.ARMOR));
                    default -> {
                        if (index == DATA_RANK_DAMAGE) yield clamp((int) Math.round(Growth.rankDamage(recruit.getRank()) * 100.0D));
                        if (index == DATA_RANK_KNOCKBACK) yield tenths(Growth.rankKnockbackResistance(recruit.getRank()) * 100.0D);
                        if (index >= DATA_CLASS_BONUS && index < DATA_COUNT) {
                            yield clamp((int) Math.round(100.0D * Growth.classBonus(RecruitClassManager.getOrFallback(recruit.getRecruitClassId()),
                                    ClassBonus.values()[index - DATA_CLASS_BONUS], recruit.getRank())));
                        }
                        if (index >= DATA_ACHIEVEMENTS && index < DATA_TARGET) {
                            yield clamp(Math.round(recruit.getServiceRecord().total(Achievement.values()[index - DATA_ACHIEVEMENTS])));
                        }
                        if (index == DATA_TARGET || index == DATA_APPROVAL || index == DATA_CHECK_MASK) {
                            refresh();
                            if (index == DATA_TARGET) yield target == null ? 0 : target.ordinal() + 1;
                            if (index == DATA_APPROVAL) yield target != null && PromotionRequirements.needsApproval(target) ? 1 : 0;
                            yield checks[0];
                        }
                        if (index >= DATA_CHECKS && index < DATA_RANK_DAMAGE) {
                            refresh();
                            int offset = index - DATA_CHECKS;
                            int value = checks[1 + offset / 2];
                            yield offset % 2 == 0 ? value & WIDE_MASK : value >>> WIDE_BITS & WIDE_MASK;
                        }
                        yield 0;
                    }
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

    /** The soldier's merit, put back together from its two slots. */
    public int merit() {
        return getData(DATA_MERIT) | getData(DATA_MERIT_HIGH) << WIDE_BITS;
    }

    /** What the soldier's class gives it at its rank, in the units of its class file. */
    public java.util.Map<ClassBonus, Double> classBonuses() {
        java.util.Map<ClassBonus, Double> bonuses = new java.util.EnumMap<>(ClassBonus.class);
        for (ClassBonus bonus : ClassBonus.values()) bonuses.put(bonus, getData(DATA_CLASS_BONUS + bonus.ordinal()) / 100.0D);
        return bonuses;
    }

    /** The rank the soldier is up for: a commission or warrant when it has earned one, else the next rank. */
    @Nullable
    public Rank target() {
        int id = getData(DATA_TARGET);
        return id <= 0 ? null : Rank.byId(id - 1);
    }

    /** Whether that rank waits for the commander's approval. */
    public boolean targetNeedsApproval() {
        return getData(DATA_APPROVAL) == 1;
    }

    /** Every requirement for that rank, as synced from the server. */
    public java.util.List<PromotionRequirements.Check> checks() {
        java.util.List<PromotionRequirements.Check> list = new java.util.ArrayList<>();
        int mask = getData(DATA_CHECK_MASK);
        for (PromotionRequirements.Kind kind : PromotionRequirements.Kind.values()) {
            if ((mask & 1 << kind.ordinal()) == 0) continue;
            int base = DATA_CHECKS + 4 * kind.ordinal();
            list.add(new PromotionRequirements.Check(kind, getData(base) | getData(base + 1) << WIDE_BITS,
                    getData(base + 2) | getData(base + 3) << WIDE_BITS));
        }
        return list;
    }

    /** A soldier's lifetime total of an achievement, as synced to the screen. */
    public int achievementTotal(Achievement achievement) {
        return getData(DATA_ACHIEVEMENTS + achievement.ordinal());
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(Short.MAX_VALUE, value));
    }

    private static int freeSlots(RecruitEntity recruit, @Nullable Rank next) {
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
            return hasItem() || Quivers.exist() && (recruit == null || recruit.usesQuiver());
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
