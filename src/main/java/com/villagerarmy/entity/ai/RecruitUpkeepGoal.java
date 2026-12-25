package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.item.BandageItem;
import com.villagerarmy.entity.Quivers;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.Surplus;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.EnumSet;
import java.util.function.Predicate;
import java.util.List;

/**
 * Restocks food and arrows from the army's upkeep chests before running out. It uses the nearest chest
 * that has what it needs, so an empty one sends it on to the next. A couple of soldiers go to a chest
 * at a time and the rest wait their turn.
 */
public class RecruitUpkeepGoal extends Goal {
    /** With fewer meals than this it goes for more, and takes enough for {@link #FULL_MEALS}. */
    private static final int LOW_MEALS = 4;
    private static final int FULL_MEALS = 16;
    private static final int LOW_ARROWS = 16;
    private static final int FULL_ARROWS = 64;
    /** Only Medics carry bandages. */
    private static final int LOW_BANDAGES = 4;
    private static final int FULL_BANDAGES = 16;
    private static final Predicate<ItemStack> BANDAGES = stack -> stack.getItem() instanceof BandageItem;
    /** Checks between looks (one check every other tick), and after a trip that got it nothing. */
    private static final int CHECK_INTERVAL = 20;
    private static final int AFTER_FAILURE = 600;
    /** Ticks between trips just to put something away, so it doesn't walk there for every arrow it finds. */
    private static final int STORE_INTERVAL = 600;

    private final RecruitEntity recruit;
    private int cooldown;
    private DepotVisit visit;
    private long nextStore;
    private int moved;

    public RecruitUpkeepGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        // Not every soldier in the army on the same tick.
        this.cooldown = recruit.getRandom().nextInt(CHECK_INTERVAL);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private int mealsMissing(int low) {
        int meals = SupplyShare.meals(recruit);
        return meals < low ? FULL_MEALS - meals : 0;
    }

    private int arrowsMissing(int low) {
        ItemStack weapon = recruit.getMainHandItem();
        if (!RecruitEntity.isRangedWeapon(weapon)) return 0;
        if (weapon.getItem() instanceof BowItem
                && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, weapon) > 0) return 0;
        int arrows = SupplyShare.arrows(recruit);
        return arrows < low ? FULL_ARROWS - arrows : 0;
    }

    private int bandagesMissing(int low) {
        if (!recruit.isMedic()) return 0;
        int bandages = 0;
        for (int i = 0; i < recruit.getBackpack().getContainerSize(); i++) {
            ItemStack stack = recruit.getBackpack().getItem(i);
            if (BANDAGES.test(stack)) bandages += stack.getCount();
        }
        return bandages < low ? FULL_BANDAGES - bandages : 0;
    }

    @Override
    public boolean canUse() {
        // Counted in calls: goals are only asked every other tick, so tickCount can't be used here.
        if (--cooldown > 0) return false;
        cooldown = CHECK_INTERVAL;
        if (!(recruit.level() instanceof ServerLevel level) || !recruit.isHired()) return false;
        shareOldUpkeep(level);
        boolean food = mealsMissing(LOW_MEALS) > 0;
        boolean arrows = arrowsMissing(LOW_ARROWS) > 0;
        boolean bandages = bandagesMissing(LOW_BANDAGES) > 0;
        boolean mayStore = level.getGameTime() >= nextStore || nextStore > level.getGameTime() + STORE_INTERVAL;
        // Comrades come first; what they can't use goes in the chest.
        boolean extraFood = mayStore && Surplus.meals(recruit) > 0 && !recruit.getSupplies().canShareFood();
        boolean extraArrows = mayStore && Surplus.arrows(recruit, 0) > 0;
        if (!food && !arrows && !bandages && !extraFood && !extraArrows) return false;
        boolean urgent = food && mealsMissing(1) > 0 && recruit.getFoodData().getFoodLevel() <= 14
                || arrows && arrowsMissing(1) > 0;
        double range = Errands.range(recruit, urgent);
        if (range <= 0.0D) return false;

        List<Stock> stocks = SupplyNetwork.near(recruit, DepotType.UPKEEP, range);
        boolean anyLeft = false;
        for (Stock stock : stocks) {
            boolean useful = food && stock.has(recruit::isWantedFood) || arrows && stock.has(Stock.ARROWS)
                    || bandages && stock.has(BANDAGES);
            anyLeft |= useful;
            useful |= extraFood && hasRoom(stock, Surplus.nextMeal(recruit))
                    || extraArrows && hasRoom(stock, Surplus.nextArrows(recruit, arrowReserve(stock)));
            if (!useful || !SupplyNetwork.canVisit(recruit, stock.depot())) continue;
            visit = new DepotVisit(recruit, stock.depot());
            return true;
        }
        if (!stocks.isEmpty() && !anyLeft && urgent && SupplyNetwork.mayWarn(recruit)) {
            recruit.getChatter().sayNow(RecruitChatter.Topic.UPKEEP_EMPTY);
        }
        return false;
    }

    private static boolean hasRoom(Stock stock, ItemStack stack) {
        return !stack.isEmpty() && stock.hasRoomFor(stack);
    }

    /** What an archer has to keep: less if the chest has plain arrows to take in exchange. */
    private static int arrowReserve(Stock stock) {
        return Math.max(0, Surplus.ARROW_RESERVE - stock.count(Quivers::isPlain));
    }

    /** Up to 1.1 each soldier had its own upkeep chest. Those become chests for the whole army. */
    private void shareOldUpkeep(ServerLevel level) {
        BlockPos old = recruit.getOrders().upkeepPos();
        if (old == null || !level.isLoaded(old)) return;
        DepotData data = DepotData.get(level);
        if (SupplyNetwork.itemsAt(level, old) != null && data.at(level, old) == null) {
            data.mark(level, old, recruit.getOwnerUUID(), DepotType.UPKEEP);
        }
        recruit.getOrders().setUpkeepPos(null);
    }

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
        moved = 0;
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
        double distance = Math.sqrt(visit.depot().pos().distToCenterSqr(recruit.position()));
        DepotVisit.State state = visit.tick(MovementHelper.errandPace(recruit, distance > 24.0D), this::restock);
        if (state == DepotVisit.State.UNDER_WAY) return;
        if (moved == 0) cooldown = AFTER_FAILURE;
        stop();
    }

    private void restock(Stock stock) {
        // While it's there, it puts away what it doesn't need and tops up on everything else.
        recruit.refillQuiver();
        int stored = recruit.getSupplies().canShareFood() ? 0 : Surplus.putMeals(recruit, stock::put);
        int food = stock.take(recruit::isWantedFood, mealsMissing(FULL_MEALS), this::pack);
        int arrows = 0;
        // Twice, because the plain arrows it takes can be what makes its last special ones extra.
        for (int i = 0; i < 2; i++) {
            stored += Surplus.putArrows(recruit, arrowReserve(stock), stock::put);
            arrows += stock.take(Quivers::isPlain, arrowsMissing(FULL_ARROWS), recruit::storeArrows);
        }
        arrows += stock.take(Stock.ARROWS, arrowsMissing(FULL_ARROWS), recruit::storeArrows);
        if (stored > 0) nextStore = recruit.level().getGameTime() + STORE_INTERVAL;
        if (food > 0) recruit.getChatter().onFoundFood();
        if (arrows > 0) recruit.getChatter().onHasAmmo();
        int bandages = stock.take(BANDAGES, bandagesMissing(FULL_BANDAGES), this::pack);
        moved = food + arrows + bandages + stored;
        if (moved > stored) recruit.getChatter().event(RecruitChatter.Topic.RESTOCK);
        else if (stored > 0) recruit.getChatter().event(RecruitChatter.Topic.STORE_EXTRA);
    }

    private ItemStack pack(ItemStack stack) {
        if (!recruit.getBackpack().canAddItem(stack)) recruit.tossJunk();
        return recruit.getBackpack().addItem(stack);
    }
}
