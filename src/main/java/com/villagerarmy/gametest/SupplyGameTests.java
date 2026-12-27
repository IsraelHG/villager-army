package com.villagerarmy.gametest;

import com.villagerarmy.entity.Quivers;
import com.villagerarmy.entity.Surplus;
import net.minecraft.world.SimpleContainer;
import net.minecraftforge.items.ItemStackHandler;
import com.mojang.authlib.GameProfile;
import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.block.ArmoryBlockEntity;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.SupplyLoad;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.ai.RecruitArmoryGoal;
import com.villagerarmy.entity.ai.RecruitLootChestGoal;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.registry.ModBlocks;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotService;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.GearKind;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import com.villagerarmy.supply.SupplyPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Upkeep chests, armories and supply duty. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class SupplyGameTests {
    private static final String TEMPLATE = "empty";

    // ---------------------------------------------------------------- setting up

    /** Lays a floor, and forgets depots an earlier run left in this spot of the saved test world. */
    static void floor(GameTestHelper helper) {
        TestGround.await(helper, 5);
        DepotData data = DepotData.get(helper.getLevel());
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(4, 4, 4))) {
            Depot old = data.at(helper.getLevel(), helper.absolutePos(pos));
            if (old != null) data.unmark(helper.getLevel(), old);
            if (pos.getY() == 0) helper.setBlock(pos, Blocks.STONE);
        }
    }

    /** Hired, holding its post, with nothing but a weapon. */
    static RecruitEntity soldier(GameTestHelper helper, Player owner, BlockPos pos, Item weapon, Rank rank) {
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), pos);
        recruit.hire(owner);
        recruit.getBackpack().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) recruit.setItemSlot(slot, ItemStack.EMPTY);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        recruit.setRank(rank);
        recruit.holdAt(recruit.blockPosition(), 0.0F);
        return recruit;
    }

    /** Places a depot and stocks it, from the first slot soldiers may use. */
    private static Container depot(GameTestHelper helper, Player owner, BlockPos pos, Block block, DepotType type, boolean main,
                                   ItemStack... items) {
        helper.setBlock(pos, block);
        BlockPos at = helper.absolutePos(pos);
        DepotData data = DepotData.get(helper.getLevel());
        data.mark(helper.getLevel(), at, owner.getUUID(), type);
        if (main) data.setMain(helper.getLevel(), data.at(helper.getLevel(), at), true);
        Container container = (Container) helper.getLevel().getBlockEntity(at);
        int first = type == DepotType.ARMORY ? Depot.RESERVED_SLOTS : 0;
        for (int i = 0; i < items.length; i++) container.setItem(first + i, items[i]);
        return container;
    }

    static Container upkeep(GameTestHelper helper, Player owner, BlockPos pos, boolean main, ItemStack... items) {
        return depot(helper, owner, pos, Blocks.CHEST, DepotType.UPKEEP, main, items);
    }

    private static Container armory(GameTestHelper helper, Player owner, BlockPos pos, boolean main, ItemStack... items) {
        return depot(helper, owner, pos, ModBlocks.ARMORY.get(), DepotType.ARMORY, main, items);
    }

    private static Stock stock(GameTestHelper helper, BlockPos pos) {
        BlockPos at = helper.absolutePos(pos);
        return SupplyNetwork.stock(helper.getLevel(), DepotData.get(helper.getLevel()).at(helper.getLevel(), at));
    }

    private static int food(GameTestHelper helper, BlockPos pos) {
        return stock(helper, pos).count(DepotService::isFood);
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack worn(Item item, int percentLeft) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() * (100 - percentLeft) / 100);
        return stack;
    }

    private static SupplyPlanner.Run plan(RecruitEntity soldier) {
        return SupplyPlanner.plan(soldier, soldier.position(), SupplyLoad.SLOTS, d -> false);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    // ---------------------------------------------------------------- marking depots

    @GameTest(template = TEMPLATE)
    public static void ordersMarkChestsAndChooseTheMainOne(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = player(helper, "supplier");
        ServerPlayer other = player(helper, "stranger");
        BlockPos a = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos b = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.CHEST);
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.BARREL);
        DepotData data = DepotData.get(helper.getLevel());

        expect(helper, DepotService.execute(owner, OrderType.UPKEEP, helper.absolutePos(BlockPos.ZERO)), "no_container");
        expect(helper, DepotService.execute(owner, OrderType.UPKEEP, a), "depot.marked");
        expect(helper, DepotService.execute(owner, OrderType.UPKEEP, a), "depot.already");
        expect(helper, DepotService.execute(other, OrderType.UPKEEP, a), "depot.taken");
        expect(helper, DepotService.execute(other, OrderType.CLEAR_UPKEEP, a), "depot.taken");
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, a), "depot.main");
        // Choosing a chest that wasn't marked marks it too, and there's only ever one main one.
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, b), "depot.main");
        helper.assertTrue(!data.at(helper.getLevel(), a).main() && data.at(helper.getLevel(), b).main(),
                "The new main chest replaces the old one");
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, b), "depot.not_main");
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, b), "depot.main");

        DepotData loaded = DepotData.load(data.save(new CompoundTag()));
        helper.assertTrue(loaded.of(owner.getUUID()).size() == 2 && loaded.of(owner.getUUID()).equals(data.of(owner.getUUID())),
                "Depots are saved with the world");
        expect(helper, DepotService.execute(owner, OrderType.CLEAR_UPKEEP, a), "depot.cleared");
        expect(helper, DepotService.execute(owner, OrderType.CLEAR_UPKEEP, a), "depot.not_marked");

        // A chest that's broken is forgotten the next time anyone looks for it.
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.AIR);
        helper.assertTrue(SupplyNetwork.near(helper.getLevel(), owner.getUUID(), DepotType.UPKEEP, Vec3.atCenterOf(b), 32.0D).isEmpty()
                && data.of(owner.getUUID()).isEmpty(), "A broken chest is no longer a depot");
        helper.succeed();
    }

    private static void expect(GameTestHelper helper, Component message, String key) {
        String got = ((TranslatableContents) message.getContents()).getKey();
        helper.assertTrue(got.equals("order.villagerarmy.result." + key), "Expected " + key + ", got " + got);
    }

    @GameTest(template = TEMPLATE)
    public static void depotOrdersNeedNoSoldiers(GameTestHelper helper) {
        ServerPlayer owner = player(helper, "alone");
        owner.setPos(helper.absoluteVec(new Vec3(2.0D, 1.0D, 2.0D)));
        expect(helper, OrderService.execute(owner, OrderType.SUPPLY_DUTY, List.of()), "none_in_range");
        for (OrderType order : List.of(OrderType.UPKEEP, OrderType.CLEAR_UPKEEP, OrderType.MAIN_SUPPLY)) {
            String key = ((TranslatableContents) OrderService.execute(owner, order, List.of()).getContents()).getKey();
            helper.assertTrue(!key.endsWith("none_in_range"), order + " works with nobody around");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void doubleChestIsOneDepot(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos left = new BlockPos(1, 1, 2);
        BlockPos right = new BlockPos(2, 1, 2);
        // Facing north, so the half to the east is the left one.
        helper.setBlock(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.setBlock(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.RIGHT));
        BlockPos a = helper.absolutePos(left);
        BlockPos b = helper.absolutePos(right);
        helper.assertTrue(b.equals(DepotData.otherHalf(helper.getLevel(), a)) && a.equals(DepotData.otherHalf(helper.getLevel(), b)),
                "The two halves should be joined");
        DepotData data = DepotData.get(helper.getLevel());
        data.mark(helper.getLevel(), a, owner.getUUID(), DepotType.UPKEEP);
        data.mark(helper.getLevel(), b, owner.getUUID(), DepotType.UPKEEP);
        helper.assertTrue(data.of(owner.getUUID()).size() == 1, "Marking the other half changes nothing");
        ((Container) helper.getLevel().getBlockEntity(b)).setItem(0, stack(Items.BREAD, 10));
        helper.assertTrue(food(helper, left) == 10 && stock(helper, right).items().getSlots() == 54, "Both halves count");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void newChestInAnOldSpotStartsFresh(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = player(helper, "former");
        ServerPlayer next = player(helper, "newcomer");
        BlockPos pos = new BlockPos(2, 1, 2);
        BlockPos at = helper.absolutePos(pos);
        upkeep(helper, owner, pos, true);
        helper.getLevel().destroyBlock(at, false);
        helper.setBlock(pos, Blocks.CHEST);
        DepotData data = DepotData.get(helper.getLevel());
        helper.assertTrue(data.at(helper.getLevel(), at) == null, "A new chest isn't the old depot");
        expect(helper, DepotService.execute(next, OrderType.UPKEEP, at), "depot.marked");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void halfADoubleChestStaysMarked(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos left = new BlockPos(1, 1, 2);
        BlockPos right = new BlockPos(2, 1, 2);
        helper.setBlock(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.setBlock(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.RIGHT));
        DepotData data = DepotData.get(helper.getLevel());
        BlockPos marked = helper.absolutePos(left);
        data.mark(helper.getLevel(), marked, owner.getUUID(), DepotType.UPKEEP);
        data.setMain(helper.getLevel(), data.at(helper.getLevel(), marked), true);
        helper.getLevel().destroyBlock(marked, false);
        Depot depot = data.at(helper.getLevel(), helper.absolutePos(right));
        helper.assertTrue(depot != null && depot.main() && data.of(owner.getUUID()).size() == 1,
                "The half that's left is still the main chest");
        helper.getLevel().destroyBlock(helper.absolutePos(right), false);
        helper.assertTrue(data.of(owner.getUUID()).isEmpty(), "Until that's gone too");
        helper.succeed();
    }

    // ---------------------------------------------------------------- upkeep

    /** Goals are only asked every other tick, so about half of all soldiers used to never restock. */
    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void everySoldierRestocks(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, new BlockPos(2, 1, 2), false, stack(Items.BREAD, 64), stack(Items.ARROW, 64),
                stack(Items.ARROW, 64), stack(Items.ARROW, 64));
        List<RecruitEntity> soldiers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            soldiers.add(soldier(helper, owner, new BlockPos(i * 2, 1, 0), Items.BOW, Rank.PRIVATE_E1));
        }
        helper.succeedWhen(() -> {
            for (RecruitEntity s : soldiers) {
                helper.assertTrue(SupplyShare.meals(s) >= 8 && SupplyShare.arrows(s) >= 32, "Everyone should have stocked up, got "
                        + SupplyShare.meals(s) + " meals and " + SupplyShare.arrows(s) + " arrows");
            }
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void nearestChestFirst(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, new BlockPos(0, 1, 0), false, stack(Items.BREAD, 64));
        upkeep(helper, owner, new BlockPos(4, 1, 4), false, stack(Items.BREAD, 64));
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        helper.succeedWhen(() -> {
            helper.assertTrue(SupplyShare.meals(soldier) == 16, "It takes a full pack of 16 meals");
            helper.assertTrue(food(helper, new BlockPos(0, 1, 0)) == 48, "Out of the nearest chest");
            helper.assertTrue(food(helper, new BlockPos(4, 1, 4)) == 64, "And not the other");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void emptyChestSendsThemToTheNext(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, new BlockPos(0, 1, 0), false, stack(Items.ROTTEN_FLESH, 64));
        upkeep(helper, owner, new BlockPos(4, 1, 4), false, stack(Items.COOKED_BEEF, 20));
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        helper.succeedWhen(() -> {
            helper.assertTrue(SupplyShare.meals(soldier) == 16, "It goes on to the next chest");
            helper.assertTrue(soldier.findBackpackSlot(s -> s.is(Items.ROTTEN_FLESH)) < 0, "Nobody takes rotten flesh");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void onlyAFewVisitAChestAtOnce(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, new BlockPos(2, 1, 2), false);
        Depot depot = stock(helper, new BlockPos(2, 1, 2)).depot();
        List<RecruitEntity> soldiers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            soldiers.add(soldier(helper, owner, new BlockPos(i * 2, 1, 0), Items.IRON_SWORD, Rank.PRIVATE_E1));
            soldiers.get(i).setNoAi(true);
        }
        SupplyNetwork.setVisiting(soldiers.get(0), depot, true);
        helper.assertTrue(SupplyNetwork.canVisit(soldiers.get(1), depot), "There's room for a second");
        SupplyNetwork.setVisiting(soldiers.get(1), depot, true);
        helper.assertTrue(!SupplyNetwork.canVisit(soldiers.get(2), depot), "The third waits");
        helper.assertTrue(SupplyNetwork.canVisit(soldiers.get(1), depot), "Those already there stay");
        SupplyNetwork.setVisiting(soldiers.get(0), depot, false);
        helper.assertTrue(SupplyNetwork.canVisit(soldiers.get(2), depot), "Until one is done");
        SupplyNetwork.setDelivering(soldiers.get(0), depot, true);
        helper.assertTrue(!SupplyNetwork.canDeliver(soldiers.get(1), depot), "One delivery at a time");
        helper.succeed();
    }

    /** Up to 1.1 every soldier had an upkeep chest of its own. */
    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void oldUpkeepOrdersBecomeSharedChests(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        helper.setBlock(new BlockPos(4, 1, 4), Blocks.CHEST);
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.getOrders().setUpkeepPos(helper.absolutePos(new BlockPos(4, 1, 4)));
        helper.succeedWhen(() -> {
            helper.assertTrue(DepotData.get(helper.getLevel()).of(owner.getUUID(), DepotType.UPKEEP).size() == 1,
                    "The chest is marked for everyone");
            helper.assertTrue(soldier.getOrders().upkeepPos() == null, "And the old order is done with");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 300)
    public static void medicsRestockBandages(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Item bandage = com.villagerarmy.registry.ModItems.BANDAGE.get();
        Container chest = upkeep(helper, owner, new BlockPos(4, 1, 4), true, new ItemStack(bandage, 16), new ItemStack(Items.BREAD, 64),
                new ItemStack(bandage, 16));
        RecruitEntity medic = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        medic.setTraining(com.villagerarmy.entity.skill.Training.of(com.villagerarmy.entity.skill.Specialty.MEDIC, null, 0));
        RecruitEntity other = soldier(helper, owner, new BlockPos(1, 1, 3), Items.IRON_SWORD, Rank.PRIVATE_E1);
        for (RecruitEntity soldier : new RecruitEntity[]{medic, other}) soldier.getBackpack().addItem(new ItemStack(Items.BREAD, 16));
        helper.succeedWhen(() -> {
            helper.assertTrue(medic.getBackpack().countItem(bandage) == 16, "The Medic fetches bandages");
            helper.assertTrue(chest.countItem(bandage) == 16 && other.getBackpack().countItem(bandage) == 0, "Nobody else does");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void nobodyLootsADepot(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, Blocks.CHEST);
        BlockPos at = helper.absolutePos(pos);
        RandomizableContainerBlockEntity chest = (RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(at);
        chest.setLootTable(new ResourceLocation("chests/simple_dungeon"), 1L);
        helper.assertTrue(RecruitLootChestGoal.mayLoot(helper.getLevel(), at, chest), "An unopened chest is fair game");
        DepotData.get(helper.getLevel()).mark(helper.getLevel(), at, owner.getUUID(), DepotType.UPKEEP);
        helper.assertTrue(!RecruitLootChestGoal.mayLoot(helper.getLevel(), at, chest), "Not once it's an upkeep chest");
        helper.succeed();
    }

    /**
     * Swapping weapons from inside a goal used to change the list of goals while the game was going
     * through it, which crashed the world.
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void takingAWeaponFromAChestIsSafe(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = player(helper, "explorer");
        owner.setPos(helper.absoluteVec(new Vec3(0.5D, 1.0D, 0.5D)));
        helper.getLevel().addNewPlayer(owner);
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, Blocks.CHEST);
        RandomizableContainerBlockEntity chest = (RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        ResourceLocation smith = new ResourceLocation("chests/village/village_weaponsmith");
        // A seed that puts a sword in it.
        long seed = 0L;
        do {
            chest.clearContent();
            chest.setLootTable(smith, ++seed);
            chest.unpackLootTable(null);
        } while (!chest.hasAnyMatching(s -> s.is(Items.IRON_SWORD)) && seed < 500L);
        chest.clearContent();
        chest.setLootTable(smith, seed);
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.WOODEN_SWORD, Rank.PRIVATE_E1);
        soldier.getBackpack().setItem(0, stack(Items.BREAD, 16));
        soldier.setMode(MovementMode.FOLLOW);
        helper.succeedWhen(() -> {
            helper.assertTrue(soldier.getMainHandItem().is(Items.IRON_SWORD), "It should take the sword");
            helper.getLevel().removePlayerImmediately(owner, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }

    // ---------------------------------------------------------------- planning supply runs

    @GameTest(template = TEMPLATE)
    public static void mainChestFillsTheLowestOne(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container main = upkeep(helper, owner, new BlockPos(0, 1, 0), true, stack(Items.BREAD, 64), stack(Items.BREAD, 64),
                stack(Items.ARROW, 64));
        Container low = upkeep(helper, owner, new BlockPos(4, 1, 0), false, stack(Items.BREAD, 20), stack(Items.ARROW, 64),
                stack(Items.ARROW, 64));
        Container lower = upkeep(helper, owner, new BlockPos(4, 1, 4), false, stack(Items.BREAD, 4), stack(Items.ARROW, 64),
                stack(Items.ARROW, 40));
        RecruitEntity runner = soldier(helper, owner, new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        runner.setNoAi(true);
        SupplyPlanner.Run run = plan(runner);
        helper.assertTrue(run != null && run.from().main() && run.to().pos().equals(helper.absolutePos(new BlockPos(4, 1, 4))),
                "The lowest one first: " + run);
        helper.assertTrue(run.food() == Config.UPKEEP_FOOD.get() - 4 && run.arrows() == Config.UPKEEP_ARROWS.get() - 104,
                "Filled up on both: " + run);
        lower.setItem(0, stack(Items.BREAD, 64));
        run = plan(runner);
        helper.assertTrue(run != null && run.food() == Config.UPKEEP_FOOD.get() - 20 && run.arrows() == 0, "Then the next: " + run);
        low.setItem(0, stack(Items.BREAD, 40));
        helper.assertTrue(plan(runner) == null, "Over half full is fine: " + plan(runner));

        // With nothing left in the main chest, the soldier says so and evens out what there is.
        main.clearContent();
        low.setItem(0, ItemStack.EMPTY);
        helper.assertTrue(SupplyPlanner.isMainOut(runner, runner.position()), "The main chest is out");
        run = plan(runner);
        helper.assertTrue(run != null && !run.from().main() && run.food() == 32, "Half of the difference: " + run);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void withoutAMainChestTheyEvenOut(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, new BlockPos(0, 1, 0), false, stack(Items.BREAD, 64), stack(Items.ARROW, 10));
        Container poor = upkeep(helper, owner, new BlockPos(4, 1, 0), false, stack(Items.BREAD, 10));
        RecruitEntity runner = soldier(helper, owner, new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        runner.setNoAi(true);
        SupplyPlanner.Run run = plan(runner);
        helper.assertTrue(run != null && run.food() == 27 && run.arrows() == 0,
                "Half the difference in food; ten arrows aren't worth a trip: " + run);
        poor.setItem(0, stack(Items.BREAD, 37));
        helper.assertTrue(plan(runner) == null, "About even is even enough");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armoriesAreStockedFromTheMainOne(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container main = armory(helper, owner, new BlockPos(0, 1, 0), true, new ItemStack(Items.IRON_CHESTPLATE),
                new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.BOW), worn(Items.IRON_SWORD, 3));
        main.setItem(0, new ItemStack(Items.DIAMOND_HELMET)); // the commander's own row
        Container post = armory(helper, owner, new BlockPos(4, 1, 4), false);
        RecruitEntity runner = soldier(helper, owner, new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        runner.setNoAi(true);
        SupplyPlanner.Run run = plan(runner);
        helper.assertTrue(run != null && run.from().main() && !run.surplus(), "Outposts are stocked from the main armory");
        helper.assertTrue(run.gear().equals(Map.of(GearKind.CHESTPLATE, 2, GearKind.BOW, 1)),
                "Two of each, nothing from the top row and nothing about to break: " + run.gear());

        // Looted gear piling up at an outpost goes the other way.
        for (int i = 0; i < 9; i++) post.setItem(9 + i, new ItemStack(Items.GOLDEN_BOOTS));
        for (int i = 9; i < main.getContainerSize(); i++) main.setItem(i, ItemStack.EMPTY);
        run = plan(runner);
        helper.assertTrue(run != null && run.to().main() && run.surplus() && run.gear().equals(Map.of(GearKind.BOOTS, 3)),
                "Everything over three times its share goes back: " + run);
        helper.succeed();
    }

    // ---------------------------------------------------------------- supply duty

    @GameTest(template = TEMPLATE, timeoutTicks = 900)
    public static void supplySoldierDeliversTheGoods(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos mainChest = new BlockPos(0, 1, 0);
        BlockPos postChest = new BlockPos(4, 1, 4);
        upkeep(helper, owner, mainChest, true, stack(Items.BREAD, 64), stack(Items.BREAD, 64),
                stack(Items.ARROW, 64), stack(Items.ARROW, 64), stack(Items.ARROW, 64));
        upkeep(helper, owner, postChest, false);
        armory(helper, owner, new BlockPos(4, 1, 0), true, new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.BOW));
        armory(helper, owner, new BlockPos(0, 1, 4), false);
        RecruitEntity runner = soldier(helper, owner, new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        // Its own needs are seen to, so everything that moves is the army's.
        runner.getBackpack().setItem(0, stack(Items.BREAD, 16));
        runner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        runner.setMode(MovementMode.SUPPLY);
        helper.succeedWhen(() -> {
            int arrows = stock(helper, postChest).count(Stock.ARROWS);
            helper.assertTrue(food(helper, postChest) == 64 && arrows == 128,
                    "The chest should be filled, has " + food(helper, postChest) + " food and " + arrows + " arrows");
            helper.assertTrue(food(helper, mainChest) == 64 && stock(helper, mainChest).count(Stock.ARROWS) == 64,
                    "Out of the main one, with nothing lost");
            Stock rack = stock(helper, new BlockPos(0, 1, 4));
            helper.assertTrue(rack.count(GearKind.CHESTPLATE) == 1 && rack.count(GearKind.BOW) == 1, "And the armory stocked");
            helper.assertTrue(runner.getSupplyLoad().isEmpty() && !runner.isCarryingLoad(), "Nothing left on its back");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void loadIsKeptAndPutAwayOffDuty(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos chest = new BlockPos(4, 1, 4);
        upkeep(helper, owner, chest, false);
        RecruitEntity runner = soldier(helper, owner, new BlockPos(0, 1, 0), Items.IRON_SWORD, Rank.PRIVATE_E1);
        runner.getBackpack().setItem(0, stack(Items.BREAD, 16));
        helper.assertTrue(runner.getSupplyLoad().add(stack(Items.BREAD, 40)).isEmpty() && runner.isCarryingLoad(), "It carries a load");
        CompoundTag tag = new CompoundTag();
        runner.addAdditionalSaveData(tag);
        RecruitEntity loaded = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(2, 1, 0));
        loaded.readAdditionalSaveData(tag);
        helper.assertTrue(loaded.getSupplyLoad().first().getCount() == 40 && loaded.isCarryingLoad(), "The load is saved");
        loaded.discard();
        // It's holding a post, not on supply duty (any more), but still brings the load where it belongs.
        helper.succeedWhen(() -> helper.assertTrue(food(helper, chest) == 40 && runner.getSupplyLoad().isEmpty(),
                "The load should end up in the chest"));
    }

    @GameTest(template = TEMPLATE)
    public static void quartermastersCarryDouble(GameTestHelper helper) {
        floor(helper);
        RecruitEntity runner = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.SERGEANT);
        runner.setNoAi(true);
        helper.assertTrue(runner.getSupplyLoad().slots() == SupplyLoad.SLOTS, "Nine stacks for most");
        ItemStack rest = ItemStack.EMPTY;
        for (int i = 0; i < 10; i++) rest = runner.getSupplyLoad().add(stack(Items.BREAD, 64));
        helper.assertTrue(rest.getCount() == 64, "The tenth stack doesn't fit");
        runner.setTraining(Training.of(Specialty.QUARTERMASTER, null, 0));
        helper.assertTrue(runner.getSupplyLoad().slots() == SupplyLoad.QUARTERMASTER_SLOTS && runner.getSupplyLoad().add(rest).isEmpty(),
                "It does for a Quartermaster");
        // Killed on the way, it drops what it carried.
        runner.hurt(runner.damageSources().fellOutOfWorld(), 10000.0F);
        int bread = helper.getLevel().getEntitiesOfClass(ItemEntity.class, runner.getBoundingBox().inflate(4.0D)).stream()
                .filter(e -> e.getItem().is(Items.BREAD)).mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertTrue(bread == 640, "All of it is dropped, got " + bread);
        helper.succeed();
    }

    // ---------------------------------------------------------------- armories

    @GameTest(template = TEMPLATE, timeoutTicks = 900)
    public static void soldiersDrawGearAndLeaveTheirOld(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos pos = new BlockPos(2, 1, 4);
        Container rack = armory(helper, owner, pos, false, new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.IRON_CHESTPLATE),
                worn(Items.NETHERITE_SWORD, 3), new ItemStack(Items.BOW), new ItemStack(Items.SHIELD));
        rack.setItem(0, new ItemStack(Items.NETHERITE_CHESTPLATE)); // reserved
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 1), Items.STONE_SWORD, Rank.PRIVATE_E1);
        soldier.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        soldier.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        soldier.getBackpack().setItem(0, stack(Items.BREAD, 16));
        // Picked up on the battlefield: no use to it.
        soldier.getBackpack().setItem(1, new ItemStack(Items.CROSSBOW));
        soldier.getBackpack().setItem(2, worn(Items.GOLDEN_HELMET, 40));
        helper.succeedWhen(() -> {
            helper.assertTrue(soldier.getMainHandItem().is(Items.DIAMOND_SWORD), "It draws the best sword that isn't about to break");
            helper.assertTrue(soldier.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "And better armor, but not the commander's");
            helper.assertTrue(soldier.getOffhandItem().isEmpty(), "A shield only if it's trained with one");
            helper.assertTrue(rack.getItem(0).is(Items.NETHERITE_CHESTPLATE), "The top row isn't touched");
            for (Item left : List.of(Items.STONE_SWORD, Items.LEATHER_CHESTPLATE, Items.CROSSBOW, Items.GOLDEN_HELMET, Items.BOW)) {
                helper.assertTrue(stock(helper, pos).has(s -> s.is(left)), left + " should be in the armory");
            }
            helper.assertTrue(soldier.findBackpackSlot(s -> GearKind.of(s) != null) < 0, "Its pack is clear of gear");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void armoryRespectsIssuedGearAndSpares(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        armory(helper, owner, new BlockPos(2, 1, 4), false, new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.SHIELD));
        Stock rack = stock(helper, new BlockPos(2, 1, 4));
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 1), Items.STONE_SWORD, Rank.PRIVATE_E1);
        soldier.setNoAi(true);
        helper.assertTrue(RecruitArmoryGoal.pick(soldier, rack, GearKind.MELEE) >= 0
                && RecruitArmoryGoal.pick(soldier, rack, GearKind.CHESTPLATE) >= 0, "It would like both");
        soldier.getWeaponCare().onIssued(soldier.getMainHandItem());
        soldier.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        soldier.setArmorIssued(EquipmentSlot.CHEST, true);
        helper.assertTrue(RecruitArmoryGoal.pick(soldier, rack, GearKind.MELEE) < 0
                && RecruitArmoryGoal.pick(soldier, rack, GearKind.CHESTPLATE) < 0, "But what the commander gave it, it keeps");

        // One spare of its own kind stays in the pack, the better one.
        soldier.getBackpack().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        helper.assertTrue(RecruitArmoryGoal.surplusSlot(soldier) < 0, "One spare is worth keeping");
        soldier.getBackpack().setItem(1, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(RecruitArmoryGoal.surplusSlot(soldier) == 0, "A second isn't, and the worse one goes");

        // A shieldman that lost its shield gets another.
        RecruitEntity shieldman = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        shieldman.setNoAi(true);
        shieldman.applyClass(RecruitClassManager.get(new ResourceLocation(VillagerArmy.MODID, "shieldman")).orElseThrow());
        helper.assertTrue(RecruitArmoryGoal.pick(shieldman, rack, GearKind.SHIELD) < 0, "It has one already");
        shieldman.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        helper.assertTrue(RecruitArmoryGoal.pick(shieldman, rack, GearKind.SHIELD) >= 0, "It replaces a lost shield");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armorIsWorthPickingUpWithAnArmoryNearby(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.setNoAi(true);
        soldier.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        ItemStack drop = worn(Items.LEATHER_CHESTPLATE, 50);
        helper.assertTrue(!soldier.wantsToPickUp(drop), "Nobody needs it, and there's nowhere to put it");
        armory(helper, owner, new BlockPos(3, 1, 3), false);
        helper.assertTrue(soldier.wantsToPickUp(drop), "With an armory around it's worth taking home");
        helper.assertTrue(!soldier.wantsToPickUp(worn(Items.LEATHER_CHESTPLATE, 4)), "Not if it's falling apart");
        helper.succeed();
    }

    /** Placing an armory adds it to the army; breaking it takes it away and drops what was in it. */
    @GameTest(template = TEMPLATE)
    public static void armoryBlockLooksAfterItself(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = player(helper, "armorer");
        ServerPlayer stranger = player(helper, "thief");
        BlockPos pos = new BlockPos(2, 1, 2);
        BlockPos at = helper.absolutePos(pos);
        helper.setBlock(pos, ModBlocks.ARMORY.get());
        ModBlocks.ARMORY.get().setPlacedBy(helper.getLevel(), at, helper.getBlockState(pos), owner, new ItemStack(ModBlocks.ARMORY.get()));
        DepotData data = DepotData.get(helper.getLevel());
        helper.assertTrue(data.of(owner.getUUID(), DepotType.ARMORY).size() == 1, "Placing it is enough");
        expect(helper, DepotService.execute(owner, OrderType.UPKEEP, at), "depot.is_armory");
        expect(helper, DepotService.execute(stranger, OrderType.MAIN_SUPPLY, at), "depot.taken");
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, at), "depot.main");

        ArmoryBlockEntity rack = (ArmoryBlockEntity) helper.getLevel().getBlockEntity(at);
        helper.assertTrue(rack.belongsTo(owner) && !rack.belongsTo(stranger), "Only its owner opens it");
        rack.setItem(12, new ItemStack(Items.DIAMOND_SWORD));
        rack.setItem(0, new ItemStack(Items.GOLDEN_APPLE));
        ArmoryBlockEntity copy = new ArmoryBlockEntity(at, helper.getBlockState(pos));
        copy.load(rack.saveWithoutMetadata());
        helper.assertTrue(copy.getItem(12).is(Items.DIAMOND_SWORD) && copy.belongsTo(owner) && !copy.belongsTo(stranger),
                "Its gear and owner are saved");
        helper.getLevel().destroyBlock(at, true);
        helper.assertTrue(data.of(owner.getUUID()).isEmpty(), "Breaking it removes it");
        for (Item item : List.of(Items.DIAMOND_SWORD, Items.GOLDEN_APPLE, ModBlocks.ARMORY.get().asItem())) {
            helper.assertItemEntityPresent(item, pos, 2.0D);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- putting extras away

    private static int carried(RecruitEntity soldier, Item item) {
        return soldier.getBackpack().countItem(item);
    }

    private static int arrowSlots(RecruitEntity soldier) {
        int slots = 0;
        for (int i = 0; i < soldier.getBackpack().getContainerSize(); i++) {
            if (Stock.ARROWS.test(soldier.getBackpack().getItem(i))) slots++;
        }
        return slots;
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void extraArrowsGoInTheChest(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        BlockPos chest = new BlockPos(3, 1, 3);
        Container stores = upkeep(helper, owner, chest, false);
        RecruitEntity archer = soldier(helper, owner, new BlockPos(1, 1, 1), Items.BOW, Rank.PRIVATE_E1);
        archer.getBackpack().setItem(0, stack(Items.BREAD, 10));
        archer.getBackpack().setItem(1, stack(Items.SPECTRAL_ARROW, 20));
        archer.getBackpack().setItem(2, stack(Items.ARROW, 30));
        archer.getBackpack().setItem(3, stack(Items.ARROW, 64));
        helper.succeedWhen(() -> {
            helper.assertTrue(arrowSlots(archer) == 1 && carried(archer, Items.ARROW) == 64, "It keeps one slot of plain arrows");
            helper.assertTrue(stores.countItem(Items.SPECTRAL_ARROW) == 20 && stores.countItem(Items.ARROW) == 30, "And puts the rest away");
            helper.assertTrue(carried(archer, Items.BREAD) == 10, "Its lunch isn't extra");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void specialArrowsAreTradedForPlainOnes(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container stores = upkeep(helper, owner, new BlockPos(3, 1, 3), false, stack(Items.ARROW, 64), stack(Items.ARROW, 64));
        RecruitEntity archer = soldier(helper, owner, new BlockPos(1, 1, 1), Items.BOW, Rank.PRIVATE_E1);
        archer.getBackpack().setItem(0, stack(Items.BREAD, 10));
        archer.getBackpack().setItem(1, stack(Items.SPECTRAL_ARROW, 40));
        archer.getBackpack().setItem(2, stack(Items.ARROW, 3));
        helper.succeedWhen(() -> {
            helper.assertTrue(carried(archer, Items.ARROW) == 64 && carried(archer, Items.SPECTRAL_ARROW) == 0, "It leaves with plain arrows");
            helper.assertTrue(stores.countItem(Items.SPECTRAL_ARROW) == 40 && stores.countItem(Items.ARROW) == 67, "The special ones are in the chest");
        });
    }

    /** With no plain arrows to be had, an archer keeps enough special ones and doesn't walk back and forth over it. */
    @GameTest(template = TEMPLATE)
    public static void archersKeepEnoughToShoot(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity archer = soldier(helper, owner, new BlockPos(1, 1, 1), Items.BOW, Rank.PRIVATE_E1);
        archer.setNoAi(true);
        archer.getBackpack().setItem(0, stack(Items.ARROW, 3));
        archer.getBackpack().setItem(1, stack(Items.SPECTRAL_ARROW, 64));
        archer.getBackpack().setItem(2, stack(Items.SPECTRAL_ARROW, 30));
        List<ItemStack> away = new ArrayList<>();
        Surplus.putArrows(archer, Surplus.ARROW_RESERVE, s -> {
            away.add(s);
            return ItemStack.EMPTY;
        });
        helper.assertTrue(SupplyShare.arrows(archer) == 64 && carried(archer, Items.ARROW) == 3, "It keeps 64, the plain ones among them");
        helper.assertTrue(away.stream().mapToInt(ItemStack::getCount).sum() == 33, "The rest goes, and none get lost");
        helper.assertTrue(Surplus.arrows(archer, Surplus.ARROW_RESERVE) == 0, "After that there's nothing more to put away");
        archer.setItemSlot(EquipmentSlot.MAINHAND, stack(Items.IRON_SWORD, 1));
        Surplus.putArrows(archer, Surplus.ARROW_RESERVE, s -> ItemStack.EMPTY);
        helper.assertTrue(arrowSlots(archer) == 1, "A swordsman keeps one slot, however few that is");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void extraFoodGoesInTheChest(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container stores = upkeep(helper, owner, new BlockPos(3, 1, 3), false);
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.getBackpack().setItem(0, stack(Items.COOKED_BEEF, 50));
        soldier.getBackpack().setItem(1, stack(Items.BREAD, 40));
        soldier.getBackpack().setItem(2, stack(Items.CARROT, 20));
        helper.succeedWhen(() -> {
            helper.assertTrue(SupplyShare.meals(soldier) == 64 && carried(soldier, Items.COOKED_BEEF) == 50, "It keeps 64, the filling food first");
            helper.assertTrue(stores.countItem(Items.BREAD) == 26, "And puts the rest away");
            helper.assertTrue(stores.countItem(Items.CARROT) == 20, "With all of the third kind");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void comradesGetFoodBeforeTheChest(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container stores = upkeep(helper, owner, new BlockPos(3, 1, 3), false);
        RecruitEntity rich = soldier(helper, owner, new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        RecruitEntity poor = soldier(helper, owner, new BlockPos(2, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        for (int i = 0; i < 3; i++) rich.getBackpack().setItem(i, stack(Items.BREAD, 50));
        helper.succeedWhen(() -> {
            helper.assertTrue(SupplyShare.meals(rich) == 64 && SupplyShare.meals(poor) == 64, "Both carry all they may, got "
                    + SupplyShare.meals(rich) + " and " + SupplyShare.meals(poor));
            helper.assertTrue(stores.countItem(Items.BREAD) == 22, "Only what neither can carry goes in the chest");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void nobodyPicksUpTooMuchFood(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.getBackpack().setItem(0, stack(Items.BREAD, 50));
        ItemEntity drop = helper.spawnItem(Items.BREAD, 2.5F, 1.2F, 2.5F);
        drop.setItem(stack(Items.BREAD, 40));
        helper.succeedWhen(() -> {
            helper.assertTrue(SupplyShare.meals(soldier) == 64, "It takes what it may carry");
            helper.assertTrue(drop.isAlive() && drop.getItem().getCount() == 26, "And leaves the rest lying there");
            helper.assertFalse(soldier.wantsToPickUp(stack(Items.BREAD, 1)), "It wants no more");
            helper.assertTrue(soldier.wantsToPickUp(stack(Items.ARROW, 1)), "Arrows are another matter");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void soldiersPickThingsUpWithoutMobGriefing(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.setNoAi(true);
        ItemEntity bread = helper.spawnItem(Items.BREAD, 2.5F, 1.2F, 2.5F);
        ItemEntity dirt = helper.spawnItem(Items.DIRT, 2.5F, 1.2F, 2.5F);
        GameRules.BooleanValue griefing = helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        boolean before = griefing.get();
        griefing.set(false, helper.getLevel().getServer());
        try {
            soldier.aiStep();
        } finally {
            griefing.set(before, helper.getLevel().getServer());
        }
        helper.assertTrue(!bread.isAlive() && SupplyShare.meals(soldier) == 1, "It should pick the bread up all the same");
        helper.assertTrue(dirt.isAlive(), "But still only what it can use");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aFullChestLosesNothing(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(1, 1, 1), Items.IRON_SWORD, Rank.PRIVATE_E1);
        soldier.setNoAi(true);
        for (int i = 0; i < 2; i++) soldier.getBackpack().setItem(i, stack(Items.BREAD, 60));
        int[] room = {10};
        int moved = Surplus.putMeals(soldier, s -> {
            int in = Math.min(room[0], s.getCount());
            room[0] -= in;
            return s.copyWithCount(s.getCount() - in);
        });
        helper.assertTrue(moved == 10 && SupplyShare.meals(soldier) == 110, "What doesn't fit stays in the pack");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void quiversAreForPlainArrows(GameTestHelper helper) {
        ItemStackHandler quiver = new ItemStackHandler(2);
        SimpleContainer pack = new SimpleContainer(4);
        quiver.setStackInSlot(0, stack(Items.SPECTRAL_ARROW, 30));
        quiver.setStackInSlot(1, stack(Items.ARROW, 60));
        pack.setItem(0, stack(Items.SPECTRAL_ARROW, 5));
        pack.setItem(1, stack(Items.ARROW, 64));
        Quivers.refill(quiver, pack);
        helper.assertTrue(Quivers.arrows(quiver) == 124 && quiver.getStackInSlot(0).is(Items.ARROW) && quiver.getStackInSlot(1).is(Items.ARROW),
                "The special arrows make way for plain ones");
        helper.assertTrue(pack.countItem(Items.SPECTRAL_ARROW) == 35 && pack.countItem(Items.ARROW) == 0, "And wait in the pack");
        pack.setItem(2, stack(Items.ARROW, 10));
        Quivers.refill(quiver, pack);
        helper.assertTrue(Quivers.arrows(quiver) == 128 && pack.countItem(Items.ARROW) == 6, "A full quiver takes what fits");
        helper.succeed();
    }

    // ---------------------------------------------------------------- texts

    @GameTest(template = TEMPLATE)
    public static void supplyTextsAreAllThere(GameTestHelper helper) throws IOException {
        String lang;
        try (InputStream in = SupplyGameTests.class.getResourceAsStream("/assets/villagerarmy/lang/en_us.json")) {
            lang = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> keys = new ArrayList<>(List.of("block.villagerarmy.armory", "container.villagerarmy.armory",
                "message.villagerarmy.armory.not_yours"));
        for (DepotType type : DepotType.values()) {
            keys.add(type.translationKey(false));
            keys.add(type.translationKey(true));
        }
        keys.add("depot.villagerarmy.reserved_upkeep");
        keys.add("depot.villagerarmy.details");
        for (MovementMode mode : MovementMode.values()) keys.add(mode.translationKey());
        for (OrderType order : OrderType.values()) {
            keys.add(order.translationKey());
            keys.add(order.descriptionKey());
        }
        for (String result : List.of("marked", "already", "not_marked", "cleared", "main", "not_main", "taken", "is_armory", "too_few",
                "assigned", "opened", "pick_who", "main_for_all", "armory_for_all")) {
            keys.add("order.villagerarmy.result.depot." + result);
        }
        for (String part : List.of("title", "none", "entry", "upkeep", "armory", "away")) keys.add("command.villagerarmy.supplies." + part);
        for (String key : keys) helper.assertTrue(lang.contains("\"" + key + "\""), "Missing text " + key);
        helper.succeed();
    }
}
