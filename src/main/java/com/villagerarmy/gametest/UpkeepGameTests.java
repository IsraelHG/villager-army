package com.villagerarmy.gametest;

import com.mojang.authlib.GameProfile;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.SupplyLoad;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.network.DepotsPacket;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.order.Selector;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotService;
import com.villagerarmy.supply.DepotView;
import com.villagerarmy.supply.SupplyNetwork;
import com.villagerarmy.supply.SupplyPlanner;
import com.villagerarmy.supply.UpkeepChests;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.villagerarmy.gametest.SupplyGameTests.soldier;
import static com.villagerarmy.gametest.SupplyGameTests.stack;
import static com.villagerarmy.gametest.SupplyGameTests.upkeep;

/** Which upkeep chest a soldier uses: the one at its post, one assigned to it, or somebody else's. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class UpkeepGameTests {
    private static final String TEMPLATE = "course";
    /** Two posts, too far apart for their chests to count as one store. */
    private static final int LENGTH = 13;
    private static final BlockPos BASE = new BlockPos(0, 1, 2);
    private static final BlockPos TOWER = new BlockPos(12, 1, 2);

    private static void floor(GameTestHelper helper) {
        TestGround.await(helper, LENGTH);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(LENGTH - 1, 0, 4))) {
            helper.setBlock(pos, Blocks.STONE);
        }
    }

    private static RecruitEntity guard(GameTestHelper helper, Player owner, int x, int bread) {
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(x, 1, 2), Items.IRON_SWORD, Rank.PRIVATE_E1);
        if (bread > 0) soldier.getBackpack().addItem(stack(Items.BREAD, bread));
        return soldier;
    }

    private static Depot depot(GameTestHelper helper, BlockPos pos) {
        return DepotData.get(helper.getLevel()).at(helper.getLevel(), helper.absolutePos(pos));
    }

    private static List<BlockPos> store(GameTestHelper helper, RecruitEntity soldier) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        return UpkeepChests.ownStore(soldier, 64.0D, d -> false).stream().map(d -> d.pos().subtract(origin)).toList();
    }

    private static ServerPlayer commander(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "quartermaster"));
        player.setPos(helper.absoluteVec(BASE.getCenter()));
        return player;
    }

    private static void expect(GameTestHelper helper, Component message, String key) {
        String got = ((TranslatableContents) message.getContents()).getKey();
        helper.assertTrue(got.equals("order.villagerarmy.result.depot." + key), "Expected " + key + ", got " + got);
    }

    // ---------------------------------------------------------------- the chest at its post

    @GameTest(template = TEMPLATE)
    public static void everyPostHasItsOwnChest(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, BASE, false);
        upkeep(helper, owner, TOWER, false);
        BlockPos arrows = TOWER.north();
        upkeep(helper, owner, arrows, false);
        RecruitEntity soldier = guard(helper, owner, 2, 0);
        soldier.setNoAi(true);
        helper.assertTrue(store(helper, soldier).equals(List.of(BASE)), "It uses the chest at its post");
        soldier.holdAt(helper.absolutePos(new BlockPos(11, 1, 2)), 0.0F);
        helper.assertTrue(store(helper, soldier).equals(List.of(TOWER, arrows)),
                "With a new post it's that one's, and the chest beside it, wherever it stands right now");
        soldier.setMode(com.villagerarmy.entity.order.MovementMode.FOLLOW);
        helper.assertTrue(store(helper, soldier).equals(List.of(BASE)), "Following someone, it's the closest one");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void theyWaitInsteadOfEmptyingAnotherPost(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container base = upkeep(helper, owner, BASE, false, stack(Items.BREAD, 64));
        Container tower = upkeep(helper, owner, TOWER, false, stack(Items.BREAD, 64));
        RecruitEntity soldier = guard(helper, owner, 3, 0);
        RecruitEntity[] crowd = {guard(helper, owner, 1, 0), guard(helper, owner, 2, 0)};
        for (RecruitEntity other : crowd) {
            other.setNoAi(true);
            SupplyNetwork.setVisiting(other, depot(helper, BASE), true);
        }
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(tower.countItem(Items.BREAD) == 64 && base.countItem(Items.BREAD) == 64, "It should wait for a place at its own chest");
            for (RecruitEntity other : crowd) SupplyNetwork.setVisiting(other, depot(helper, BASE), false);
            helper.succeedWhen(() -> helper.assertTrue(base.countItem(Items.BREAD) < 64 && tower.countItem(Items.BREAD) == 64,
                    "And then take from it"));
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 600)
    public static void anotherPostsChestIsTheLastResort(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, BASE, false);
        Container tower = upkeep(helper, owner, TOWER, false, stack(Items.BREAD, 64));
        RecruitEntity soldier = guard(helper, owner, 2, 2);
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(tower.countItem(Items.BREAD) == 64, "Low on food isn't enough to take it from someone else's post");
            soldier.getBackpack().clearContent();
            helper.succeedWhen(() -> helper.assertTrue(tower.countItem(Items.BREAD) == 48 && SupplyShare.meals(soldier) == 16,
                    "With nothing left it is"));
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void theMainChestHelpsOutSooner(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        upkeep(helper, owner, BASE, false);
        Container main = upkeep(helper, owner, TOWER, true, stack(Items.BREAD, 64));
        RecruitEntity soldier = guard(helper, owner, 2, 2);
        helper.succeedWhen(() -> helper.assertTrue(main.countItem(Items.BREAD) == 50 && SupplyShare.meals(soldier) == 16,
                "With its own chest empty it should go to the main one"));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void extrasStayAtThePost(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container base = upkeep(helper, owner, BASE, true);
        Container tower = upkeep(helper, owner, TOWER, false);
        RecruitEntity soldier = guard(helper, owner, 3, 0);
        for (int i = 0; i < 2; i++) soldier.getBackpack().addItem(stack(Items.BREAD, 64));
        soldier.holdAt(helper.absolutePos(new BlockPos(10, 1, 2)), 0.0F);
        helper.succeedWhen(() -> helper.assertTrue(tower.countItem(Items.BREAD) == 64 && base.isEmpty(),
                "What it doesn't need goes in the chest at its post, got " + tower.countItem(Items.BREAD) + " there, " + base.countItem(Items.BREAD)
                + " in the main one and " + SupplyShare.meals(soldier) + " on it"));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 1200)
    public static void aWalledInChestSendsThemToTheNext(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        Container walled = upkeep(helper, owner, BASE, false, stack(Items.BREAD, 64));
        for (BlockPos pos : List.of(BASE.north(), BASE.south(), BASE.east(), BASE.west(), BASE.above())) helper.setBlock(pos, Blocks.STONE);
        Container open = upkeep(helper, owner, TOWER, false, stack(Items.BREAD, 64));
        // Not out of food yet, so it only goes there once that counts as its own.
        RecruitEntity soldier = guard(helper, owner, 4, 2);
        helper.succeedWhen(() -> helper.assertTrue(SupplyShare.meals(soldier) == 16 && open.countItem(Items.BREAD) == 50
                && walled.countItem(Items.BREAD) == 64, "It should give up on the one it can't get to"));
    }

    // ---------------------------------------------------------------- assigned chests

    @GameTest(template = TEMPLATE)
    public static void assigningAChest(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = commander(helper);
        upkeep(helper, owner, BASE, true);
        helper.setBlock(TOWER, Blocks.CHEST);
        RecruitEntity archer = guard(helper, owner, 2, 0);
        RecruitEntity other = guard(helper, owner, 10, 0);
        archer.setNoAi(true);
        other.setNoAi(true);
        DepotData data = DepotData.get(helper.getLevel());
        BlockPos tower = helper.absolutePos(TOWER);

        expect(helper, DepotService.assign(owner, helper.absolutePos(BASE), List.of(archer)), "main_for_all");
        expect(helper, DepotService.assign(commander(helper), helper.absolutePos(BASE), List.of(archer)), "taken");
        expect(helper, OrderService.execute(owner, OrderType.ASSIGN_CHEST, Selector.ALL), "pick_who");
        // It wasn't an upkeep chest yet, so that's taken care of too.
        expect(helper, DepotService.assign(owner, tower, List.of(archer)), "assigned");
        helper.assertTrue(store(helper, archer).equals(List.of(TOWER)), "It goes to its own chest, even with another one closer");
        helper.assertTrue(store(helper, other).equals(List.of(BASE)), "The rest keep out of it, however close they are");

        DepotData loaded = DepotData.load(data.save(new CompoundTag()));
        helper.assertTrue(loaded.of(owner.getUUID()).equals(data.of(owner.getUUID())) && depot(helper, TOWER).isReserved(), "It's saved with the world");

        expect(helper, DepotService.assign(owner, tower, List.of(other)), "assigned");
        helper.assertTrue(store(helper, archer).equals(List.of(BASE)) && store(helper, other).equals(List.of(TOWER)), "Assigning it again replaces who had it");
        expect(helper, DepotService.execute(owner, OrderType.UPKEEP, tower), "opened");
        helper.assertTrue(!depot(helper, TOWER).isReserved() && store(helper, other).equals(List.of(TOWER)), "Upkeep opens it to everyone");
        expect(helper, DepotService.assign(owner, tower, List.of(other)), "assigned");
        expect(helper, DepotService.execute(owner, OrderType.MAIN_SUPPLY, tower), "main");
        helper.assertTrue(!depot(helper, TOWER).isReserved(), "And so does making it the main one");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void anAssignedChestIsNeverLockedForNobody(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = commander(helper);
        upkeep(helper, owner, BASE, false);
        upkeep(helper, owner, TOWER, false);
        RecruitEntity a = guard(helper, owner, 2, 0);
        RecruitEntity b = guard(helper, owner, 10, 0);
        DepotService.assign(owner, helper.absolutePos(TOWER), List.of(a, b));
        DepotService.assign(owner, helper.absolutePos(BASE), List.of(a));
        helper.assertTrue(depot(helper, TOWER).reservedFor().equals(java.util.Set.of(b.getUUID())), "A soldier moved to another chest gives up the old one");
        DepotData.forget(helper.getLevel().getServer(), owner.getUUID(), b.getUUID());
        helper.assertTrue(!depot(helper, TOWER).isReserved() && depot(helper, BASE).isReserved(),
                "With the last of its soldiers gone it's open to everyone");
        a.discard();
        b.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void nobodyElseTakesFromAnAssignedChest(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = commander(helper);
        Container base = upkeep(helper, owner, BASE, false, stack(Items.BREAD, 64));
        RecruitEntity hungry = guard(helper, owner, 2, 0);
        RecruitEntity archer = guard(helper, owner, 11, 0);
        archer.setNoAi(true);
        DepotService.assign(owner, helper.absolutePos(BASE), List.of(archer));
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(base.countItem(Items.BREAD) == 64 && SupplyShare.meals(hungry) == 0, "Not even with nothing left");
            archer.setNoAi(false);
            helper.succeedWhen(() -> helper.assertTrue(base.countItem(Items.BREAD) == 48, "The one it's for walks right up to it"));
        });
    }

    @GameTest(template = TEMPLATE)
    public static void supplyDutyFillsAssignedChestsButTakesNothing(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = commander(helper);
        Container base = upkeep(helper, owner, BASE, false);
        Container tower = upkeep(helper, owner, TOWER, false, stack(Items.BREAD, 64));
        RecruitEntity carrier = guard(helper, owner, 5, 16);
        RecruitEntity archer = guard(helper, owner, 11, 16);
        carrier.setNoAi(true);
        archer.setNoAi(true);
        DepotService.assign(owner, helper.absolutePos(TOWER), List.of(archer));
        helper.assertTrue(SupplyPlanner.plan(carrier, carrier.position(), SupplyLoad.SLOTS, d -> false) == null, "What's in it stays in it");
        tower.clearContent();
        base.setItem(0, stack(Items.BREAD, 64));
        SupplyPlanner.Run run = SupplyPlanner.plan(carrier, carrier.position(), SupplyLoad.SLOTS, d -> false);
        helper.assertTrue(run != null && run.to().pos().equals(helper.absolutePos(TOWER)), "But it does get its share");
        helper.succeed();
    }

    // ---------------------------------------------------------------- labels

    @GameTest(template = TEMPLATE)
    public static void labelsShowWhoUsesAChest(GameTestHelper helper) {
        floor(helper);
        ServerPlayer owner = commander(helper);
        upkeep(helper, owner, BASE, false, stack(Items.BREAD, 40), stack(Items.ARROW, 60), stack(Items.DIRT, 9));
        upkeep(helper, owner, TOWER, false);
        for (int x : new int[]{1, 2, 10}) guard(helper, owner, x, 16).setNoAi(true);
        RecruitEntity archer = guard(helper, owner, 11, 16);
        archer.setNoAi(true);
        List<DepotView> views = DepotView.of(helper.getLevel(), owner.getUUID());
        DepotView base = views.get(0);
        helper.assertTrue(base.soldiers() == 2 && base.food() == 40 && base.arrows() == 60 && base.hasDetails(), "Got " + base);
        helper.assertTrue(views.get(1).soldiers() == 2 && !views.get(1).reserved(), "Got " + views.get(1));
        DepotService.assign(owner, helper.absolutePos(TOWER), List.of(archer));
        views = DepotView.of(helper.getLevel(), owner.getUUID());
        helper.assertTrue(views.get(0).soldiers() == 3 && views.get(1).soldiers() == 1 && views.get(1).reserved(), "Got " + views);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        DepotsPacket.encode(new DepotsPacket(views), buf);
        helper.assertTrue(DepotsPacket.decode(buf).depots().equals(views) && !buf.isReadable(), "The labels get all of it");
        helper.succeed();
    }
}
