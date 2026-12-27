package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.FoodShare;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.Surplus;
import com.villagerarmy.entity.WeaponCare;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.Lids;
import com.villagerarmy.world.PlacedBlocks;
import com.villagerarmy.world.Structures;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * While following its commander around, a soldier checks chests it passes for food, and for a better weapon
 * of its kind: a better sword or axe for a fighter, a better bow for a bowman. If it finds one it takes
 * it and leaves its old weapon in its place.
 * <ul>
 *   <li>Only when following, out of combat, and with its commander close by (exploring together).</li>
 *   <li>Never a weapon if the commander issued the one it has: what you hand a soldier, it keeps.</li>
 *   <li>Only chests and barrels you didn't place, that are part of a structure or still hold their
 *       loot (dungeons, mineshafts, villages, temples and so on). Your own storage is left alone.</li>
 *   <li>It takes the food it or a comrade nearby would eat, but leaves rare kinds like golden apples for you.</li>
 *   <li>It takes nothing else, and checks each chest only once in a while.</li>
 * </ul>
 */
public class RecruitLootChestGoal extends Goal {
    private static final int SEARCH_RADIUS = 10;
    private static final double OWNER_NEARBY_SQR = 20.0D * 20.0D;
    /** Ticks before the same chest is looked at again. */
    private static final long RECHECK_TICKS = 6000L;
    private static final double REACH_SQR = 2.5D * 2.5D;
    /** How much better a found weapon has to be to be worth the swap. */
    private static final double BETTER_BY = 1.1D;

    private final RecruitEntity recruit;
    private final Long2LongOpenHashMap checked = new Long2LongOpenHashMap();
    private int searchCooldown;
    private BlockPos chest;
    private int slot;
    private int timeout;
    private int openTicks;

    /** Checks loot chests nearby for food and a better weapon while following the owner. */
    public RecruitLootChestGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (--searchCooldown > 0) return false;
        searchCooldown = 40 + recruit.getRandom().nextInt(20);
        if (!canLoot(recruit) || recruit.getWeaponCare().isIssued() && Surplus.mealsToSpare(recruit) <= 0) return false;
        return findChest();
    }

    /** Whether the soldier is free to go looking: following and unhurried. */
    static boolean canLoot(RecruitEntity recruit) {
        if (!(recruit.level() instanceof ServerLevel) || !recruit.isHired()) return false;
        if (recruit.getMode() != MovementMode.FOLLOW || recruit.getTarget() != null || recruit.isPassenger()) return false;
        if (recruit.isMovementBusy() || recruit.isEatingFood()) return false;
        Player owner = recruit.getOwner();
        return owner != null && owner.level() == recruit.level() && owner.distanceToSqr(recruit) < OWNER_NEARBY_SQR;
    }

    private boolean findChest() {
        ServerLevel level = (ServerLevel) recruit.level();
        long now = level.getGameTime();
        checked.long2LongEntrySet().removeIf(e -> now - e.getLongValue() > RECHECK_TICKS);
        BlockPos origin = recruit.blockPosition();
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-SEARCH_RADIUS, -3, -SEARCH_RADIUS),
                origin.offset(SEARCH_RADIUS, 3, SEARCH_RADIUS))) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (!(entity instanceof ChestBlockEntity) && !(entity instanceof BarrelBlockEntity)) continue;
            if (checked.containsKey(pos.asLong())) continue;
            double distance = pos.distToCenterSqr(recruit.position());
            if (distance >= bestDistance) continue;
            if (!mayLoot(level, pos, (RandomizableContainerBlockEntity) entity)) {
                checked.put(pos.asLong(), now);
                continue;
            }
            bestDistance = distance;
            chest = pos.immutable();
        }
        return chest != null;
    }

    /** Only chests out in the world: not yours, and part of a structure or never opened. */
    public static boolean mayLoot(ServerLevel level, BlockPos pos, RandomizableContainerBlockEntity container) {
        if (PlacedBlocks.get(level).isPlaced(pos) || DepotData.get(level).at(level, pos) != null) return false;
        boolean unopened = container.saveWithoutMetadata().contains("LootTable");
        return unopened || Structures.insideStructure(level, pos);
    }

    @Override
    public boolean canContinueToUse() {
        return chest != null && timeout > 0 && canLoot(recruit) || openTicks > 0;
    }

    @Override
    public void start() {
        timeout = 200;
        openTicks = 0;
        slot = -1;
    }

    @Override
    public void stop() {
        if (chest != null) {
            checked.put(chest.asLong(), recruit.level().getGameTime());
            if (openTicks > 0) setOpen(false);
        }
        chest = null;
        openTicks = 0;
        recruit.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (chest == null) return;
        timeout--;
        Vec3 center = Vec3.atCenterOf(chest);
        recruit.getLookControl().setLookAt(center.x, center.y, center.z);
        if (openTicks > 0) {
            // Rummage for a moment with the lid up, then take what it came for and close it.
            if (--openTicks == 10) {
                boolean food = takeFood();
                if (!takeWeapon() && food) recruit.getChatter().event(RecruitChatter.Topic.FOUND_FOOD);
            }
            if (openTicks == 0) {
                setOpen(false);
                finish();
            }
            return;
        }
        if (recruit.position().distanceToSqr(center) > REACH_SQR) {
            MovementHelper.moveTowards(recruit, center, MovementHelper.WALK);
            return;
        }
        recruit.getNavigation().stop();
        slot = findBetterWeapon();
        if (slot < 0 && !hasFood()) {
            finish();
            return;
        }
        setOpen(true);
        openTicks = 25;
    }

    /** Done with this chest: leave it be for a good while. */
    private void finish() {
        checked.put(chest.asLong(), recruit.level().getGameTime());
        chest = null;
    }

    /** The slot of the best weapon in the chest if it beats the soldier's own, else -1. */
    private int findBetterWeapon() {
        if (!(recruit.level() instanceof ServerLevel level)
                || !(level.getBlockEntity(chest) instanceof RandomizableContainerBlockEntity container)) return -1;
        // Opening it is what fills an unopened chest with its loot, as for a player.
        container.unpackLootTable(null);
        if (recruit.getWeaponCare().isIssued()) return -1;
        WeaponCare.Kind kind = recruit.getWeaponCare().kind();
        double best = WeaponCare.score(recruit.getMainHandItem(), kind) * BETTER_BY;
        int bestSlot = -1;
        for (int i = 0; i < container.getContainerSize(); i++) {
            double score = WeaponCare.score(container.getItem(i), kind);
            if (score > best) {
                best = score;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private boolean hasFood() {
        if (!(recruit.level().getBlockEntity(chest) instanceof RandomizableContainerBlockEntity container)) return false;
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (canPack(container.getItem(i))) return true;
        }
        return false;
    }

    private boolean canPack(ItemStack stack) {
        return FoodShare.worthTaking(recruit, stack) && recruit.getBackpack().canAddItem(stack.copyWithCount(1));
    }

    /** Takes all the food someone here would eat, as much as it may carry. Returns whether it got any. */
    private boolean takeFood() {
        if (!(recruit.level().getBlockEntity(chest) instanceof RandomizableContainerBlockEntity container)) return false;
        boolean took = false;
        // The most filling food first, so it doesn't take carrots along only to find steak under them.
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) slots.add(i);
        slots.sort(Comparator.comparingDouble(i -> -FoodShare.saturation(recruit, container.getItem(i))));
        for (int i : slots) {
            ItemStack stack = container.getItem(i);
            if (!canPack(stack)) continue;
            int amount = Math.min(stack.getCount(), Surplus.mealsToSpare(recruit));
            ItemStack rest = recruit.getBackpack().addItem(stack.copyWithCount(amount));
            if (rest.getCount() == amount) continue;
            container.removeItem(i, amount - rest.getCount());
            took = true;
        }
        if (!took) return false;
        container.setChanged();
        recruit.swing(InteractionHand.MAIN_HAND);
        recruit.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.2F);
        recruit.getChatter().onFoundFood();
        return true;
    }

    /** Swaps its weapon for the one it found. Returns whether it did. */
    private boolean takeWeapon() {
        if (slot < 0 || !(recruit.level().getBlockEntity(chest) instanceof RandomizableContainerBlockEntity container)) return false;
        ItemStack found = container.getItem(slot);
        if (found.isEmpty()) return false;
        ItemStack old = recruit.getMainHandItem().copy();
        container.setItem(slot, old);
        container.setChanged();
        recruit.setItemSlot(EquipmentSlot.MAINHAND, found.copy());
        recruit.swing(InteractionHand.MAIN_HAND);
        recruit.getChatter().sayNow(RecruitChatter.Topic.NEW_WEAPON);
        return true;
    }

    private void setOpen(boolean open) {
        if (recruit.level() instanceof ServerLevel level) Lids.setOpen(level, chest, open);
    }
}
