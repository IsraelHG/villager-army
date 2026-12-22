package com.villagerarmy.entity.ai;

import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.ArmorShare;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.WeaponCare;
import com.villagerarmy.entity.WeaponShare;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.GearKind;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/**
 * Looks after a soldier's gear at the army's armories, the way a person would:
 * <ul>
 *   <li>Draws a weapon if it lost its own, a better weapon or piece of armor than it has, a fresh one
 *       in place of something about to break, and a shield if it's supposed to carry one. What it
 *       had stays in the armory.</li>
 *   <li>Leaves what it picked up and doesn't need: weapons it doesn't fight with, spares beyond one,
 *       and armor that's no better than what it wears.</li>
 *   <li>Gear the commander put on it stays on it, and the commander's row in the armory isn't touched.</li>
 *   <li>If someone of higher rank nearby could use the same piece, it leaves it for them for a while.</li>
 * </ul>
 */
public class RecruitArmoryGoal extends Goal {
    /** Checks between looks; one check is every other tick. */
    private static final int CHECK_INTERVAL = 100;
    private static final int AFTER_FAILURE = 1200;
    /** Seniors this close to an armory get first pick... */
    private static final double SENIOR_RANGE = 32.0D;
    /** ...for this many of a soldier's checks. */
    private static final int PATIENCE = 4;

    private final RecruitEntity recruit;
    private int cooldown;
    private int deferred;
    private DepotVisit visit;
    private boolean drew;
    private boolean stored;

    public RecruitArmoryGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.cooldown = recruit.getRandom().nextInt(CHECK_INTERVAL);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (--cooldown > 0) return false;
        cooldown = CHECK_INTERVAL;
        double range = Errands.range(recruit, recruit.getWeaponCare().needsWeapon());
        if (range <= 0.0D) return false;
        List<Stock> armories = SupplyNetwork.near(recruit, DepotType.ARMORY, range);
        if (armories.isEmpty()) return false;
        // Better gear first, wherever it is; then the nearest armory with room for what it doesn't need.
        for (Stock stock : armories) {
            if (SupplyNetwork.canVisit(recruit, stock.depot()) && wantsAnythingIn(stock)) return go(stock.depot());
        }
        int spare = surplusSlot(recruit);
        if (spare < 0) return false;
        ItemStack gear = recruit.getBackpack().getItem(spare);
        for (Stock stock : armories) {
            if (!stock.hasRoomFor(gear)) continue;
            return SupplyNetwork.canVisit(recruit, stock.depot()) && go(stock.depot());
        }
        return false;
    }

    private boolean go(Depot depot) {
        visit = new DepotVisit(recruit, depot);
        return true;
    }

    // ---------------------------------------------------------------- what it could use

    private boolean wantsAnythingIn(Stock stock) {
        boolean left = false;
        for (GearKind kind : GearKind.values()) {
            int slot = pick(recruit, stock, kind);
            if (slot < 0) continue;
            if (deferred < PATIENCE && seniorWants(stock.items().getStackInSlot(slot), stock.depot())) {
                left = true;
                continue;
            }
            deferred = 0;
            return true;
        }
        if (left) deferred++;
        return false;
    }

    /** The armory slot holding the best piece of this kind that would do the soldier good, or -1. */
    public static int pick(RecruitEntity soldier, Stock stock, GearKind kind) {
        Predicate<ItemStack> useful = stack -> GearKind.of(stack) == kind && isUpgrade(soldier, stack);
        return stock.best(useful, GearKind::rate);
    }

    /** Whether a soldier would be better off with this piece than with what it has. */
    public static boolean isUpgrade(RecruitEntity soldier, ItemStack stack) {
        GearKind kind = GearKind.of(stack);
        if (kind == null || !GearKind.isUsable(stack)) return false;
        WeaponCare.Kind weapon = WeaponCare.Kind.of(stack);
        if (weapon != null) {
            if (soldier.getWeaponCare().isIssued() || soldier.isEatingFood() || soldier.getWeaponCare().kind() != weapon) return false;
            ItemStack held = soldier.getMainHandItem();
            return WeaponShare.better(stack, held, weapon) || !GearKind.isUsable(held);
        }
        if (kind == GearKind.SHIELD) {
            ItemStack offhand = soldier.getOffhandItem();
            if (offhand.isEmpty()) return carriesShield(soldier);
            return soldier.hasShield() && !GearKind.isUsable(offhand);
        }
        EquipmentSlot slot = ArmorShare.slotOf(stack);
        if (slot == null || !ArmorShare.canChange(soldier, slot) || ArmorShare.quality(stack, slot) <= 0.0D) return false;
        ItemStack worn = soldier.getItemBySlot(slot);
        return ArmorShare.better(stack, worn, slot) || !GearKind.isUsable(worn);
    }

    /** Whether the soldier's class is trained with a shield. */
    private static boolean carriesShield(RecruitEntity soldier) {
        return RecruitClassManager.get(soldier.getRecruitClassId())
                .map(c -> c.equipment().containsKey(EquipmentSlot.OFFHAND)).orElse(false);
    }

    private boolean seniorWants(ItemStack stack, Depot depot) {
        return !recruit.level().getEntitiesOfClass(RecruitEntity.class,
                new net.minecraft.world.phys.AABB(depot.pos()).inflate(SENIOR_RANGE), other -> other != recruit && other.isAlive()
                        && recruit.getOwnerUUID() != null && recruit.getOwnerUUID().equals(other.getOwnerUUID())
                        && other.getRank().seniority() > recruit.getRank().seniority()
                        && Errands.range(other, false) > 0.0D && isUpgrade(other, stack)).isEmpty();
    }

    // ---------------------------------------------------------------- what it can do without

    /** The pack slot of a piece of gear the soldier has no use for, or -1. */
    public static int surplusSlot(RecruitEntity soldier) {
        SimpleContainer pack = soldier.getBackpack();
        WeaponCare.Kind mine = soldier.getWeaponCare().kind();
        int spare = -1; // the best weapon of its own kind: that one it keeps
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack stack = pack.getItem(i);
            GearKind kind = GearKind.of(stack);
            if (kind == null) continue;
            if (WeaponCare.Kind.of(stack) != mine) {
                // Armor it's about to put on isn't surplus.
                EquipmentSlot slot = ArmorShare.slotOf(stack);
                if (slot != null && ArmorShare.canChange(soldier, slot)
                        && ArmorShare.better(stack, soldier.getItemBySlot(slot), slot)) continue;
                return i;
            }
            if (spare < 0) {
                spare = i;
                continue;
            }
            return WeaponShare.better(stack, pack.getItem(spare), mine) ? spare : i;
        }
        return -1;
    }

    // ---------------------------------------------------------------- the trip

    @Override
    public boolean canContinueToUse() {
        return visit != null && recruit.getTarget() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        drew = false;
        stored = false;
        SupplyNetwork.setVisiting(recruit, visit.depot(), true);
    }

    @Override
    public void stop() {
        if (visit == null) return;
        SupplyNetwork.setVisiting(recruit, visit.depot(), false);
        visit.stop();
        visit = null;
    }

    @Override
    public void tick() {
        if (visit == null) return;
        double distance = recruit.position().distanceTo(Vec3.atCenterOf(visit.depot().pos()));
        DepotVisit.State state = visit.tick(MovementHelper.errandPace(recruit, false), this::handle);
        if (state == DepotVisit.State.UNDER_WAY) return;
        if (!drew && !stored) cooldown = AFTER_FAILURE;
        stop();
    }

    private void handle(Stock stock) {
        boolean senior = deferred < PATIENCE;
        for (GearKind kind : GearKind.values()) {
            int slot = pick(recruit, stock, kind);
            if (slot < 0 || senior && seniorWants(stock.items().getStackInSlot(slot), stock.depot())) continue;
            drew |= stock.takeFrom(slot, 1, stack -> {
                equip(stack, stock);
                return ItemStack.EMPTY;
            }) > 0;
        }
        deferred = 0;
        stored = putAway(recruit, stock);
        if (drew) recruit.getChatter().event(RecruitChatter.Topic.ARMORY_DRAW);
        else if (stored) recruit.getChatter().event(RecruitChatter.Topic.ARMORY_STORE);
    }

    /** Puts a piece on, and leaves what it replaces in the armory. */
    private void equip(ItemStack stack, Stock stock) {
        EquipmentSlot armor = ArmorShare.slotOf(stack);
        EquipmentSlot slot = armor != null ? armor : GearKind.of(stack) == GearKind.SHIELD ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        ItemStack old = recruit.getItemBySlot(slot).copy();
        recruit.setItemSlot(slot, stack);
        if (armor != null) recruit.setArmorIssued(armor, false);
        if (old.isEmpty()) return;
        ItemStack rest = stock.put(old);
        if (!rest.isEmpty()) recruit.stowGear(rest);
    }

    /** Puts everything the soldier can do without in the armory. Returns whether anything went in. */
    public static boolean putAway(RecruitEntity soldier, Stock stock) {
        boolean any = false;
        for (int i = 0; i < soldier.getBackpack().getContainerSize(); i++) {
            int slot = surplusSlot(soldier);
            if (slot < 0) break;
            ItemStack gear = soldier.getBackpack().getItem(slot);
            if (!stock.hasRoomFor(gear)) break;
            soldier.getBackpack().setItem(slot, stock.put(gear));
            any = true;
        }
        return any;
    }
}
