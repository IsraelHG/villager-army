package com.villagerarmy.entity;

import com.villagerarmy.Config;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;

/**
 * Soldiers look after each other. Every few seconds, out of a fight, a soldier checks the comrades
 * within a few blocks:
 * <ul>
 *   <li><b>Food:</b> evens out once someone has clearly more than a comrade, but not after every bite: both
 *       wait a while before they share again. A comrade with nothing left gets food right away, and nobody
 *       carries more than {@link Surplus#MAX_MEALS} while someone else could do with it. What kinds everyone
 *       carries is up to {@link FoodShare}.</li>
 *   <li><b>Arrows:</b> a soldier with no bow or crossbow passes the arrows it picked up to an archer,
 *       and archers even out among themselves, plain arrows first.</li>
 *   <li><b>Weapons:</b> see {@link WeaponShare}.</li>
 *   <li><b>Armor:</b> see {@link ArmorShare}.</li>
 * </ul>
 * Both of them say something about it.
 */
public final class SupplyShare {
    /** How close two soldiers have to be to hand things over. */
    public static final double RANGE = 8.0D;
    /** Arrows even out until no archer has more than this many over another. */
    public static final int ARROW_MARGIN = 4;
    private static final int CHECK_SECONDS = 4;
    /** Checks before leftovers go on the ground, so a comrade or a chest gets a chance first. */
    private static final int TOSS_AFTER = 3;
    /** Handing over a bite or two after every meal isn't worth a word. */
    private static final int WORTH_SAYING = 3;

    private final RecruitEntity recruit;
    private int timer;
    /** Seconds until this soldier gives or gets food again. */
    private int foodWait;
    /** For how many checks in a row it has had food nobody wants. */
    private int leftoverChecks;

    SupplyShare(RecruitEntity recruit) {
        this.recruit = recruit;
        this.timer = CHECK_SECONDS + Math.floorMod(recruit.getId(), CHECK_SECONDS);
    }

    void tickSecond() {
        if (foodWait > 0) foodWait--;
        if (--timer > 0) return;
        // A Quartermaster on a supply run checks twice as often.
        timer = recruit.getSkills().quickSupplies() ? CHECK_SECONDS / 2 : CHECK_SECONDS;
        checkNow();
    }

    /** Looks around for a comrade to share with, right now. */
    public void checkNow() {
        if (!(recruit.level() instanceof ServerLevel) || !recruit.isHired() || recruit.getTarget() != null
                || recruit.isSleeping() || recruit.isEatingFood()) return;
        List<RecruitEntity> comrades = comrades();
        if (comrades.isEmpty()) {
            if (!tossLeftovers() && !WeaponShare.drawBest(recruit)) ArmorShare.wearBest(recruit);
            return;
        }
        if (!shareFood(comrades) && !FoodShare.share(recruit, comrades) && !tossLeftovers() && !shareArrows(comrades) && !WeaponShare.share(recruit, comrades)) {
            ArmorShare.share(recruit, comrades);
        }
    }

    /** Throws out food nobody wants, once it's been in the pack for a few checks. */
    private boolean tossLeftovers() {
        leftoverChecks = FoodShare.nextToToss(recruit).isEmpty() ? 0 : leftoverChecks + 1;
        if (leftoverChecks < TOSS_AFTER) return false;
        leftoverChecks = 0;
        return FoodShare.tossLeftovers(recruit);
    }

    /** Whoever is close enough to trade with. Not someone who's eating: its food is in its hand, not in its pack. */
    private List<RecruitEntity> comrades() {
        return recruit.level().getEntitiesOfClass(RecruitEntity.class,
                recruit.getBoundingBox().inflate(recruit.getSkills().supplyRange(RANGE)), other -> other != recruit && other.isFit()
                        && other.isHired() && recruit.getOwnerUUID().equals(other.getOwnerUUID())
                        && other.getTarget() == null && !other.isEatingFood() && recruit.hasLineOfSight(other));
    }

    // ---------------------------------------------------------------- food

    /** Good meals a soldier has: food that's safe to eat, counted by item, including what it's eating right now. */
    public static int meals(RecruitEntity soldier) {
        int inHand = soldier.isEatingFood() && soldier.isSafeFood(soldier.getMainHandItem(), false) ? soldier.getMainHandItem().getCount() : 0;
        return inHand + count(soldier.getBackpack(), stack -> soldier.isSafeFood(stack, false));
    }

    /**
     * Hands half the difference to the comrade with the least food, if there's a comrade it should share
     * with now: bread first, then the rest if it's a kind the other can use. Nobody is handed more than it may carry.
     */
    private boolean shareFood(List<RecruitEntity> comrades) {
        RecruitEntity hungriest = hungriest(comrades);
        if (hungriest == null) return false;
        int give = offer(hungriest);
        int given = FoodShare.give(recruit, hungriest, FoodShare::isBread, Math.min(give, breadFor(hungriest)));
        given += FoodShare.give(recruit, hungriest, otherFoodFor(hungriest), give - given);
        if (given <= 0) return false;
        startFoodWait();
        hungriest.getSupplies().startFoodWait();
        if (given >= WORTH_SAYING) handOver(recruit, hungriest, RecruitChatter.Topic.SHARE_FOOD, RecruitChatter.Topic.THANKS_FOOD);
        return true;
    }

    /** Whether someone nearby should get some of its food before any goes in a chest. */
    public boolean canShareFood() {
        List<RecruitEntity> comrades = comrades();
        return hungriest(comrades) != null || FoodShare.canPassLeftovers(recruit, comrades);
    }

    /** What a comrade can use besides bread: more of the kind it already has, or anything if it has none. */
    private Predicate<ItemStack> otherFoodFor(RecruitEntity other) {
        Item side = FoodShare.side(other);
        return stack -> !FoodShare.isBread(stack) && FoodShare.isRation(recruit, stack) && (side == null || stack.is(side));
    }

    private int breadFor(RecruitEntity other) {
        return Math.max(0, FoodShare.bread(recruit) - FoodShare.bread(other)) / 2;
    }

    /**
     * How much food would go to a comrade. Bread evens out with bread, and the rest with the same kind, so
     * nobody gives away its last bread to someone who's short of steak.
     */
    private int offer(RecruitEntity other) {
        Predicate<ItemStack> kind = otherFoodFor(other);
        int rest = Math.max(0, count(recruit.getBackpack(), kind) - count(other.getBackpack(), kind)) / 2;
        int even = (meals(recruit) - meals(other)) / 2;
        return Math.min(Math.min(even, breadFor(other) + rest), Surplus.mealsToSpare(other));
    }

    private void startFoodWait() {
        int seconds = Config.FOOD_SHARE_WAIT.get();
        // A Quartermaster on a supply run shares twice as often.
        foodWait = recruit.getSkills().quickSupplies() ? seconds / 2 : seconds;
    }

    /**
     * Whether a comrade with this much food should get some of this soldier's. One with nothing left always
     * does. Otherwise the difference has to be worth it, and neither may have shared a moment ago, unless
     * this soldier carries more than it may keep.
     */
    private boolean shouldFeed(RecruitEntity other, int mine, int theirs) {
        if (theirs == 0) return mine >= 2;
        if (theirs >= Surplus.MAX_MEALS || mine - theirs < Config.FOOD_SHARE_MARGIN.get()) return false;
        return mine > Surplus.MAX_MEALS || foodWait <= 0 && other.getSupplies().foodWait <= 0;
    }

    /** Whoever has the least food, among those it should share with and who have room for more. */
    @Nullable
    private RecruitEntity hungriest(List<RecruitEntity> comrades) {
        RecruitEntity hungriest = null;
        int mine = meals(recruit);
        int least = Integer.MAX_VALUE;
        for (RecruitEntity other : comrades) {
            int theirs = meals(other);
            if (theirs >= least || !shouldFeed(other, mine, theirs)) continue;
            int offer = offer(other);
            // A bite or two isn't worth the trouble, unless the other has nothing or this soldier has too much.
            if (offer <= 0 || theirs > 0 && mine <= Surplus.MAX_MEALS && offer < Config.FOOD_SHARE_MARGIN.get() / 2) continue;
            int slot = recruit.findBackpackSlot(breadFor(other) > 0 ? FoodShare::isBread : otherFoodFor(other));
            if (slot < 0 || !other.getBackpack().canAddItem(recruit.getBackpack().getItem(slot).copyWithCount(1))) continue;
            least = theirs;
            hungriest = other;
        }
        return hungriest;
    }

    // ---------------------------------------------------------------- arrows

    /** How many arrows the soldier carries, in its quiver and pack. */
    public static int arrows(RecruitEntity soldier) {
        int count = count(soldier.getBackpack(), stack -> stack.getItem() instanceof ArrowItem);
        IItemHandler quiver = Quivers.handlerOf(soldier.getQuiver());
        if (quiver != null) count += Quivers.arrows(quiver);
        if (soldier.getOffhandItem().getItem() instanceof ArrowItem) count += soldier.getOffhandItem().getCount();
        return count;
    }

    /**
     * Soldiers without a bow pass all their arrows to the archer with the fewest. Archers even out
     * among themselves: half the difference to the one with the least, while it's over the margin.
     * Plain arrows are handed over before special ones.
     */
    private boolean shareArrows(List<RecruitEntity> comrades) {
        boolean archer = recruit.isHoldingRangedWeapon();
        int mine = archer ? arrows(recruit) : count(recruit.getBackpack(), stack -> stack.getItem() instanceof ArrowItem);
        if (mine <= 0) return false;
        RecruitEntity neediest = null;
        int least = Integer.MAX_VALUE;
        for (RecruitEntity other : comrades) {
            if (!other.isHoldingRangedWeapon()) continue;
            int theirs = arrows(other);
            if (theirs < least) {
                least = theirs;
                neediest = other;
            }
        }
        if (neediest == null) return false;
        int give;
        if (archer) {
            if (mine - least <= ARROW_MARGIN) return false;
            give = (mine - least) / 2;
        } else {
            give = mine;
        }
        int given = 0;
        // From the pack first, plain arrows before special ones...
        for (int pass = 0; pass < 2 && given < give; pass++) {
            for (int i = 0; i < recruit.getBackpack().getContainerSize() && given < give; i++) {
                ItemStack stack = recruit.getBackpack().getItem(i);
                if (!(stack.getItem() instanceof ArrowItem) || Quivers.isPlain(stack) != (pass == 0)) continue;
                ItemStack part = stack.split(Math.min(stack.getCount(), give - given));
                int before = part.getCount();
                ItemStack rest = neediest.storeArrows(part);
                given += before - rest.getCount();
                if (!rest.isEmpty()) stack.grow(rest.getCount());
            }
        }
        // ...then out of the quiver.
        IItemHandler quiver = Quivers.handlerOf(recruit.getQuiver());
        if (quiver != null && given < give) {
            for (ItemStack part : Quivers.take(quiver, give - given)) {
                int before = part.getCount();
                ItemStack rest = neediest.storeArrows(part);
                given += before - rest.getCount();
                if (!rest.isEmpty()) recruit.storeArrows(rest);
            }
        }
        recruit.getBackpack().setChanged();
        if (given > 0) {
            handOver(recruit, neediest, RecruitChatter.Topic.SHARE_ARROWS, RecruitChatter.Topic.THANKS_ARROWS);
            neediest.getChatter().onHasAmmo();
        }
        return given > 0;
    }

    // ---------------------------------------------------------------- helpers

    static void handOver(RecruitEntity from, RecruitEntity to, RecruitChatter.Topic offer, RecruitChatter.Topic thanks) {
        from.getLookControl().setLookAt(to);
        to.getLookControl().setLookAt(from);
        from.swing(InteractionHand.MAIN_HAND);
        from.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.2F);
        from.getChatter().exchange(offer, to, thanks);
    }

    private static int count(SimpleContainer container, Predicate<ItemStack> test) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty() && test.test(stack)) count += stack.getCount();
        }
        return count;
    }

    /** Moves up to {@code amount} matching items from one pack to the other; returns how many moved. */
    static int move(SimpleContainer from, SimpleContainer to, Predicate<ItemStack> test, int amount) {
        int moved = 0;
        for (int i = 0; i < from.getContainerSize() && moved < amount; i++) {
            ItemStack stack = from.getItem(i);
            if (stack.isEmpty() || !test.test(stack)) continue;
            ItemStack part = stack.split(Math.min(stack.getCount(), amount - moved));
            int before = part.getCount();
            ItemStack rest = to.addItem(part);
            moved += before - rest.getCount();
            if (!rest.isEmpty()) {
                stack.grow(rest.getCount());
                break;
            }
        }
        from.setChanged();
        return moved;
    }
}
