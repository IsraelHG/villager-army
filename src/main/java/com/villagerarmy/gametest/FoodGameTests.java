package com.villagerarmy.gametest;

import com.mojang.authlib.GameProfile;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.FoodShare;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.menu.RecruitEquipmentContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.villagerarmy.gametest.SupplyGameTests.floor;
import static com.villagerarmy.gametest.SupplyGameTests.stack;
import static com.villagerarmy.gametest.SupplyGameTests.upkeep;

/** Two kinds of food for everyone: where it comes from, who gets what, and what's thrown out. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class FoodGameTests {
    private static final String TEMPLATE = "empty";

    /** A soldier with this food in its pack. */
    private static RecruitEntity soldier(GameTestHelper helper, Player owner, int x, Rank rank, ItemStack... food) {
        RecruitEntity soldier = SupplyGameTests.soldier(helper, owner, new BlockPos(x, 1, 2), Items.IRON_SWORD, rank);
        soldier.setNoAi(true);
        for (int i = 0; i < food.length; i++) soldier.getBackpack().setItem(i, food[i]);
        return soldier;
    }

    private static int has(RecruitEntity soldier, Item item) {
        return soldier.getBackpack().countItem(item);
    }

    private static void rounds(int rounds, RecruitEntity... soldiers) {
        for (int i = 0; i < rounds; i++) {
            for (RecruitEntity soldier : soldiers) soldier.getSupplies().checkNow();
        }
    }

    private static int onTheGround(GameTestHelper helper, Item item) {
        AABB area = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(5, 5, 5)));
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(item)).stream()
                .mapToInt(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void soldiersTakeFoodFromChestsTheyPass(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "explorer"));
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 3))));
        helper.getLevel().addNewPlayer(owner);
        BlockPos at = new BlockPos(3, 1, 3);
        helper.setBlock(at, Blocks.CHEST);
        RandomizableContainerBlockEntity chest = (RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(at));
        chest.setItem(0, stack(Items.CARROT, 6));
        chest.setItem(4, stack(Items.BREAD, 5));
        chest.setItem(9, stack(Items.COOKED_BEEF, 7));
        chest.setItem(12, stack(Items.GOLDEN_APPLE, 1));
        chest.setItem(15, stack(Items.IRON_INGOT, 3));
        // Never opened, with nothing more in it than what's there.
        chest.setLootTable(new ResourceLocation(VillagerArmy.MODID, "test/none"), 0L);
        RecruitEntity soldier = SupplyGameTests.soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        // Handed out by the commander, so it's not after a weapon.
        new RecruitEquipmentContainer(soldier).setItem(4, stack(Items.IRON_SWORD, 1));
        soldier.setMode(MovementMode.FOLLOW);
        helper.succeedWhen(() -> {
            helper.assertTrue(has(soldier, Items.BREAD) == 5 && has(soldier, Items.COOKED_BEEF) == 7, "It should take bread and the best of the rest");
            helper.assertTrue(chest.countItem(Items.CARROT) == 6, "It leaves a third kind");
            helper.assertTrue(chest.countItem(Items.GOLDEN_APPLE) == 1 && chest.countItem(Items.IRON_INGOT) == 3, "And everything else");
            helper.getLevel().removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void theBestFoodGoesToTheHighestRank(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity low = soldier(helper, owner, 1, Rank.PRIVATE_E1, stack(Items.BREAD, 10), stack(Items.COOKED_BEEF, 9));
        RecruitEntity middle = soldier(helper, owner, 2, Rank.CORPORAL, stack(Items.BREAD, 10), stack(Items.CARROT, 9));
        RecruitEntity high = soldier(helper, owner, 3, Rank.SERGEANT, stack(Items.BREAD, 10), stack(Items.BAKED_POTATO, 9));
        rounds(6, low, middle, high);
        helper.assertTrue(has(high, Items.COOKED_BEEF) == 9 && has(middle, Items.BAKED_POTATO) == 9 && has(low, Items.CARROT) == 9,
                "Steak for the Sergeant, potatoes for the Corporal, carrots for the Private, got " + FoodShare.side(high) + ", "
                        + FoodShare.side(middle) + " and " + FoodShare.side(low));
        for (RecruitEntity soldier : List.of(low, middle, high)) {
            helper.assertTrue(SupplyShare.meals(soldier) == 19 && has(soldier, Items.BREAD) == 10, "Nothing lost, and everyone keeps their bread");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void everyoneGetsBreadAndSomethingElse(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity baker = soldier(helper, owner, 1, Rank.PRIVATE_E1, stack(Items.BREAD, 20));
        RecruitEntity hunter = soldier(helper, owner, 3, Rank.PRIVATE_E1, stack(Items.COOKED_BEEF, 20));
        rounds(4, baker, hunter);
        for (RecruitEntity soldier : List.of(baker, hunter)) {
            helper.assertTrue(has(soldier, Items.BREAD) == 10 && has(soldier, Items.COOKED_BEEF) == 10, "They should split both, got "
                    + has(soldier, Items.BREAD) + " bread and " + has(soldier, Items.COOKED_BEEF) + " steak");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void leftoversGoDownTheRanksAndThenOut(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity high = soldier(helper, owner, 1, Rank.SERGEANT, stack(Items.BREAD, 10), stack(Items.COOKED_BEEF, 10), stack(Items.BAKED_POTATO, 6));
        RecruitEntity low = soldier(helper, owner, 3, Rank.PRIVATE_E1, stack(Items.BREAD, 10), stack(Items.BEETROOT, 7));
        rounds(1, high, low);
        helper.assertTrue(has(high, Items.BAKED_POTATO) == 0 && has(low, Items.BAKED_POTATO) == 6, "The Private gets what the Sergeant won't eat");
        helper.assertTrue(has(low, Items.BEETROOT) == 7, "It doesn't throw anything out right away");
        rounds(3, high, low);
        helper.assertTrue(has(low, Items.BEETROOT) == 0 && onTheGround(helper, Items.BEETROOT) == 7, "Then its beetroot goes, which nobody wants");
        helper.assertTrue(has(low, Items.BAKED_POTATO) == 6 && has(low, Items.BREAD) == 10 && has(high, Items.COOKED_BEEF) == 10, "And nothing else");
        helper.assertFalse(low.wantsToPickUp(stack(Items.BEETROOT, 1)), "It won't pick more of it up either");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void nobodyThrowsAwayFoodTheyNeed(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity poor = soldier(helper, owner, 2, Rank.PRIVATE_E1, stack(Items.BREAD, 1), stack(Items.COOKED_BEEF, 4), stack(Items.CARROT, 3));
        rounds(5, poor);
        helper.assertTrue(SupplyShare.meals(poor) == 8, "With so little left it keeps everything");
        poor.getBackpack().clearContent();
        poor.getBackpack().setItem(0, stack(Items.BREAD, 10));
        poor.getBackpack().setItem(1, stack(Items.CARROT, 10));
        poor.getBackpack().setItem(2, stack(Items.GOLDEN_APPLE, 2));
        rounds(5, poor);
        helper.assertTrue(has(poor, Items.GOLDEN_APPLE) == 2 && has(poor, Items.CARROT) == 10, "Golden apples are never in the way");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void eatingIsNotTheSameAsHavingNoFood(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity giver = soldier(helper, owner, 1, Rank.PRIVATE_E1, stack(Items.BREAD, 12));
        RecruitEntity eater = soldier(helper, owner, 3, Rank.PRIVATE_E1, stack(Items.BREAD, 12));
        eater.setNoAi(false);
        eater.getFoodData().setFoodLevel(10);
        boolean[] seen = {false};
        helper.onEachTick(() -> {
            if (!eater.isEatingFood()) return;
            // Its only bread is in its hand now.
            seen[0] = true;
            helper.assertTrue(SupplyShare.meals(eater) >= 11, "What it's eating still counts");
            giver.getSupplies().checkNow();
            helper.assertTrue(has(giver, Items.BREAD) == 12, "Nobody gives food to someone who has some");
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(seen[0], "It should have had a bite");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void upkeepChestsGiveBothKinds(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container stores = upkeep(helper, owner, new BlockPos(3, 1, 3), false, stack(Items.CARROT, 20), stack(Items.BREAD, 20),
                stack(Items.COOKED_BEEF, 20));
        // Not short of food, but it has nothing to go with its bread.
        RecruitEntity soldier = soldier(helper, owner, 1, Rank.PRIVATE_E1, stack(Items.BREAD, 12));
        soldier.setNoAi(false);
        helper.succeedWhen(() -> {
            helper.assertTrue(has(soldier, Items.BREAD) == 12 && has(soldier, Items.COOKED_BEEF) == 8, "It should fetch steak to go with its bread, got "
                    + has(soldier, Items.BREAD) + " bread and " + has(soldier, Items.COOKED_BEEF) + " steak");
            helper.assertTrue(has(soldier, Items.CARROT) == 0 && stores.countItem(Items.CARROT) == 20, "And no carrots");
        });
    }
}
