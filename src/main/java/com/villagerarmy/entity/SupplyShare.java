package com.villagerarmy.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;

/**
 * Soldiers look after each other. Every few seconds, out of a fight, a soldier checks the comrades
 * within a few blocks:
 * <ul>
 *   <li><b>Food:</b> evens out, so everyone in the group carries the same, give or take one, and nobody
 *       more than {@link Surplus#MAX_MEALS} while someone else has room.</li>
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
    /** Food evens out until no one has more than this many meals over the one with the least... */
    public static final int FOOD_MARGIN = 1;
    /** ...and arrows until no archer has more than this many over another. */
    public static final int ARROW_MARGIN = 4;
    private static final int CHECK_SECONDS = 4;
    /** Handing over a bite or two after every meal isn't worth a word. */
    private static final int WORTH_SAYING = 3;

    private final RecruitEntity recruit;
    private int timer;

    SupplyShare(RecruitEntity recruit) {
        this.recruit = recruit;
        this.timer = CHECK_SECONDS + Math.floorMod(recruit.getId(), CHECK_SECONDS);
    }

    void tickSecond() {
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
            if (!WeaponShare.drawBest(recruit)) ArmorShare.wearBest(recruit);
            return;
        }
        if (!shareFood(comrades) && !shareArrows(comrades) && !WeaponShare.share(recruit, comrades)) {
            ArmorShare.share(recruit, comrades);
        }
    }

    private List<RecruitEntity> comrades() {
        return recruit.level().getEntitiesOfClass(RecruitEntity.class,
                recruit.getBoundingBox().inflate(recruit.getSkills().supplyRange(RANGE)), other -> other != recruit && other.isFit()
                        && other.isHired() && recruit.getOwnerUUID().equals(other.getOwnerUUID())
                        && other.getTarget() == null && recruit.hasLineOfSight(other));
    }

    // ---------------------------------------------------------------- food

    /** Good meals in a soldier's pack: food that's safe to eat, counted by item. */
    public static int meals(RecruitEntity soldier) {
        return count(soldier.getBackpack(), stack -> soldier.isSafeFood(stack, false));
    }

    /**
     * Evens out food: hands half the difference to the comrade with the least, if that's more than
     * the margin. Round after round, everyone ends up with the same. Nobody is handed more than it
     * may carry.
     */
    private boolean shareFood(List<RecruitEntity> comrades) {
        RecruitEntity hungriest = hungriest(comrades);
        if (hungriest == null) return false;
        int give = Math.min((meals(recruit) - meals(hungriest)) / 2, Surplus.mealsToSpare(hungriest));
        int given = move(recruit.getBackpack(), hungriest.getBackpack(), stack -> recruit.isSafeFood(stack, false), give);
        if (given <= 0) return false;
        if (given >= WORTH_SAYING) handOver(hungriest, RecruitChatter.Topic.SHARE_FOOD, RecruitChatter.Topic.THANKS_FOOD);
        hungriest.getChatter().onFoundFood();
        return true;
    }

    /** Whether someone nearby should get some of its food before any goes in a chest. */
    public boolean canShareFood() {
        return hungriest(comrades()) != null;
    }

    /** Whoever has the least food, if that's enough less than this soldier has and there's room for more. */
    @Nullable
    private RecruitEntity hungriest(List<RecruitEntity> comrades) {
        int slot = recruit.findBackpackSlot(stack -> recruit.isSafeFood(stack, false));
        if (slot < 0) return null;
        ItemStack first = recruit.getBackpack().getItem(slot).copyWithCount(1);
        RecruitEntity hungriest = null;
        int least = Math.min(meals(recruit) - FOOD_MARGIN, Surplus.MAX_MEALS);
        for (RecruitEntity other : comrades) {
            int theirs = meals(other);
            if (theirs >= least || !other.getBackpack().canAddItem(first)) continue;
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
            handOver(neediest, RecruitChatter.Topic.SHARE_ARROWS, RecruitChatter.Topic.THANKS_ARROWS);
            neediest.getChatter().onHasAmmo();
        }
        return given > 0;
    }

    // ---------------------------------------------------------------- helpers

    private void handOver(RecruitEntity to, RecruitChatter.Topic offer, RecruitChatter.Topic thanks) {
        recruit.getLookControl().setLookAt(to);
        to.getLookControl().setLookAt(recruit);
        recruit.swing(InteractionHand.MAIN_HAND);
        recruit.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.2F);
        recruit.getChatter().exchange(offer, to, thanks);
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
    private static int move(SimpleContainer from, SimpleContainer to, Predicate<ItemStack> test, int amount) {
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
