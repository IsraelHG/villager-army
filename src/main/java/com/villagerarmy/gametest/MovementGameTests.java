package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ai.MovementHelper;
import com.villagerarmy.entity.ai.RecruitDoorGoal;
import com.villagerarmy.entity.ai.RecruitNavigation;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Trait;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** How soldiers get around: their pace, doors and gates, stairs, steps and narrow ways. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class MovementGameTests {
    static {
        // Chunks that generate during a test can come with loose gravel high up, which rains down on the
        // courses and gets in the soldiers' way. Only ever on the server that runs the tests.
        MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getEntity() instanceof FallingBlockEntity && event.getLevel().getServer() instanceof GameTestServer) {
                event.setCanceled(true);
            }
        });
    }

    /** 14 by 6 by 14, empty. */
    private static final String COURSE = "course";
    private static final int SIZE = 14;

    // ---------------------------------------------------------------- setting up

    private static void floor(GameTestHelper helper) {
        TestGround.await(helper, SIZE);
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
    }

    /** A hired soldier with average agility and something to eat, told to go to {@code post}. */
    private static RecruitEntity soldier(GameTestHelper helper, BlockPos at, BlockPos post) {
        RecruitEntity soldier = helper.spawn(ModEntities.RECRUIT.get(), at);
        soldier.setNoAi(false);
        soldier.hire(helper.makeMockPlayer());
        soldier.setStats(RecruitStats.of(Trait.HAWKEYED, 0, 0, 0, 0));
        soldier.getBackpack().clearContent();
        soldier.getBackpack().setItem(0, new ItemStack(Items.BREAD, 16));
        soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        if (post != null) soldier.holdAt(helper.absolutePos(post), 0.0F);
        return soldier;
    }

    /** Fills a box, both corners included. */
    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) helper.setBlock(pos, block);
    }

    /**
     * A wall across the course along z at {@code x}, three high, with one gap at {@code gapZ}, and a wall
     * round the edge of the course, so the only way to the other side is through the gap and not round
     * the end of the wall, through the courses next door.
     */
    private static void wallWithGap(GameTestHelper helper, int x, int gapZ) {
        for (int i = 0; i < SIZE; i++) {
            for (BlockPos edge : new BlockPos[]{new BlockPos(i, 1, 0), new BlockPos(i, 1, SIZE - 1), new BlockPos(0, 1, i), new BlockPos(SIZE - 1, 1, i)}) {
                fill(helper, edge, edge.above(2), Blocks.STONE_BRICKS);
            }
        }
        for (int z = 0; z < SIZE; z++) {
            if (z == gapZ) continue;
            fill(helper, new BlockPos(x, 1, z), new BlockPos(x, 3, z), Blocks.STONE_BRICKS);
        }
        helper.setBlock(new BlockPos(x, 3, gapZ), Blocks.STONE_BRICKS);
    }

    private static void door(GameTestHelper helper, BlockPos pos, boolean open) {
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, open);
        helper.setBlock(pos, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(pos.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static boolean isOpen(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        return state.hasProperty(DoorBlock.OPEN) && state.getValue(DoorBlock.OPEN);
    }

    private static BlockState stairs(Direction facing) {
        return Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static boolean arrived(GameTestHelper helper, RecruitEntity soldier, BlockPos post, double within) {
        return soldier.onGround() && soldier.position().distanceTo(Vec3.atBottomCenterOf(helper.absolutePos(post))) < within;
    }

    // ---------------------------------------------------------------- pace

    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 100)
    public static void paceIsAPlayersWalkAndSprintingDoesntAddToIt(GameTestHelper helper) {
        floor(helper);
        RecruitEntity walker = soldier(helper, new BlockPos(0, 1, 3), new BlockPos(13, 1, 3));
        RecruitEntity sprinter = soldier(helper, new BlockPos(0, 1, 9), new BlockPos(13, 1, 9));
        helper.onEachTick(() -> sprinter.setSprinting(true));
        double[] start = new double[2];
        helper.runAtTickTime(12, () -> {
            start[0] = walker.getX();
            start[1] = sprinter.getX();
        });
        helper.runAtTickTime(32, () -> {
            double walked = walker.getX() - start[0];
            double sprinted = sprinter.getX() - start[1];
            double pace = MovementHelper.blocksPerSecond(MovementHelper.WALK);
            helper.assertTrue(Math.abs(walked - pace) < 0.8D, "A march over a short way is a walk, " + pace
                    + " blocks a second, went " + walked);
            helper.assertTrue(Math.abs(sprinted - walked) < 0.5D, "Sprinting is for looks: " + sprinted + " against " + walked);
            helper.succeed();
        });
    }

    /** The old soldiers ran at a sprint-jumping player's pace and more to any post more than ten blocks off. */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 160)
    public static void moveOrderIsAMarchAndStopsOnTheMark(GameTestHelper helper) {
        floor(helper);
        BlockPos post = new BlockPos(12, 1, 6);
        RecruitEntity soldier = soldier(helper, new BlockPos(1, 1, 6), post);
        double postX = helper.absoluteVec(Vec3.atBottomCenterOf(post)).x;
        double[] fastest = {0.0D};
        double[] furthest = {Double.NEGATIVE_INFINITY};
        Vec3[] last = {soldier.position()};
        helper.onEachTick(() -> {
            double perTick = Math.sqrt(soldier.position().subtract(last[0]).horizontalDistanceSqr());
            last[0] = soldier.position();
            fastest[0] = Math.max(fastest[0], perTick * 20.0D);
            furthest[0] = Math.max(furthest[0], soldier.getX());
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, soldier, post, 0.6D) && soldier.getDeltaMovement().horizontalDistanceSqr() < 1.0E-4D,
                    "It should reach its post and stand there, at " + soldier.position());
            helper.assertTrue(fastest[0] < 5.6D, "Never faster than a brisk walk, went " + fastest[0] + " blocks a second");
            helper.assertTrue(furthest[0] < postX + 0.6D, "No overshooting the post, got to " + (furthest[0] - postX) + " past it");
        });
    }

    @GameTest(template = COURSE)
    public static void pacesAreSensible(GameTestHelper helper) {
        double walk = MovementHelper.blocksPerSecond(MovementHelper.WALK);
        double run = MovementHelper.blocksPerSecond(MovementHelper.RUN);
        double carry = MovementHelper.blocksPerSecond(MovementHelper.CARRY);
        double charge = MovementHelper.blocksPerSecond(MovementHelper.CHARGE);
        helper.assertTrue(walk > 4.3D && walk < 5.5D && run > 5.6D && run < 7.0D, "A little brisker than a player's walk and sprint");
        helper.assertTrue(carry < walk, "A load slows a soldier down");
        helper.assertTrue(charge > 8.5D && charge < 12.0D, "Catching up beats a sprint-jumping player, without racing off, got " + charge);
        helper.succeed();
    }

    // ---------------------------------------------------------------- doors and gates

    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 300)
    public static void opensADoorAndShutsItBehind(GameTestHelper helper) {
        floor(helper);
        BlockPos doorway = new BlockPos(7, 1, 6);
        wallWithGap(helper, 7, 6);
        door(helper, doorway, false);
        BlockPos post = new BlockPos(11, 1, 6);
        RecruitEntity soldier = soldier(helper, new BlockPos(2, 1, 9), post);
        boolean[] opened = {false};
        helper.onEachTick(() -> opened[0] |= isOpen(helper, doorway));
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, soldier, post, 0.8D), "It should go through the door, at " + soldier.position());
            helper.assertTrue(opened[0] && !isOpen(helper, doorway), "And shut it behind itself");
        });
    }

    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 300)
    public static void leavesAnOpenDoorOpen(GameTestHelper helper) {
        floor(helper);
        BlockPos doorway = new BlockPos(7, 1, 6);
        wallWithGap(helper, 7, 6);
        door(helper, doorway, true);
        BlockPos post = new BlockPos(11, 1, 6);
        RecruitEntity soldier = soldier(helper, new BlockPos(2, 1, 6), post);
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, soldier, post, 0.8D), "It should go through, at " + soldier.position());
            helper.assertTrue(isOpen(helper, doorway), "A door that stood open is left open");
        });
    }

    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 300)
    public static void opensAFenceGateAndShutsIt(GameTestHelper helper) {
        floor(helper);
        BlockPos gate = new BlockPos(7, 1, 6);
        wallWithGap(helper, 7, 6);
        helper.setBlock(gate.above(), Blocks.AIR);
        helper.setBlock(gate.above(2), Blocks.STONE_BRICKS);
        helper.setBlock(gate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
        BlockPos post = new BlockPos(11, 1, 6);
        RecruitEntity soldier = soldier(helper, new BlockPos(2, 1, 3), post);
        boolean[] opened = {false};
        helper.onEachTick(() -> opened[0] |= helper.getBlockState(gate).getValue(FenceGateBlock.OPEN));
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, soldier, post, 0.8D), "It should go through the gate, at " + soldier.position());
            helper.assertTrue(opened[0] && !helper.getBlockState(gate).getValue(FenceGateBlock.OPEN), "And shut it again");
        });
    }

    /** The second soldier through doesn't get the door shut in its face. */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 400)
    public static void holdsTheDoorForTheNextOne(GameTestHelper helper) {
        floor(helper);
        BlockPos doorway = new BlockPos(7, 1, 6);
        wallWithGap(helper, 7, 6);
        door(helper, doorway, false);
        RecruitEntity first = soldier(helper, new BlockPos(3, 1, 6), new BlockPos(11, 1, 5));
        RecruitEntity second = soldier(helper, new BlockPos(1, 1, 6), new BlockPos(11, 1, 7));
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, first, new BlockPos(11, 1, 5), 0.8D)
                    && arrived(helper, second, new BlockPos(11, 1, 7), 0.8D), "Both should get through");
            helper.assertTrue(!isOpen(helper, doorway), "And the door is shut after the last one");
        });
    }

    @GameTest(template = COURSE)
    public static void ironDoorsStayShut(GameTestHelper helper) {
        floor(helper);
        BlockPos pos = new BlockPos(5, 1, 5);
        helper.setBlock(pos, Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(pos.above(), Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        Player player = helper.makeMockPlayer();
        helper.assertTrue(!RecruitDoorGoal.setOpen(helper.getLevel(), helper.absolutePos(pos), true, player)
                && !isOpen(helper, pos), "Nobody opens an iron door by hand");
        helper.succeed();
    }

    // ---------------------------------------------------------------- climbing

    /** Three flights of stairs with a turn at a landing. */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 400)
    public static void climbsStairsWithATurn(GameTestHelper helper) {
        floor(helper);
        // Up eastwards: three steps.
        helper.setBlock(new BlockPos(4, 1, 4), stairs(Direction.EAST));
        fill(helper, new BlockPos(5, 1, 4), new BlockPos(5, 1, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(5, 2, 4), stairs(Direction.EAST));
        fill(helper, new BlockPos(6, 1, 4), new BlockPos(6, 2, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 3, 4), stairs(Direction.EAST));
        // A landing, then up southwards.
        fill(helper, new BlockPos(7, 1, 4), new BlockPos(7, 3, 4), Blocks.STONE);
        fill(helper, new BlockPos(7, 1, 5), new BlockPos(7, 3, 5), Blocks.STONE);
        helper.setBlock(new BlockPos(7, 4, 5), stairs(Direction.SOUTH));
        fill(helper, new BlockPos(7, 1, 6), new BlockPos(7, 4, 6), Blocks.STONE);
        BlockPos post = new BlockPos(7, 5, 6);
        RecruitEntity soldier = soldier(helper, new BlockPos(1, 1, 4), post);
        helper.succeedWhen(() -> helper.assertTrue(arrived(helper, soldier, post, 0.8D),
                "It should climb the stairs to its post, at " + soldier.position()));
    }

    /** Full blocks, one higher each time: a jump for each. */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 400)
    public static void jumpsUpBlockSteps(GameTestHelper helper) {
        floor(helper);
        for (int step = 0; step < 4; step++) {
            fill(helper, new BlockPos(4 + step, 1, 6), new BlockPos(4 + step, 1 + step, 8), Blocks.STONE);
        }
        BlockPos post = new BlockPos(7, 5, 7);
        RecruitEntity soldier = soldier(helper, new BlockPos(1, 1, 7), post);
        helper.succeedWhen(() -> helper.assertTrue(arrived(helper, soldier, post, 0.8D),
                "It should jump up the steps, at " + soldier.position()));
    }

    /**
     * A one-wide passage between walls, with a stair-and-block bump to get over inside it and a
     * slab-roofed stretch to duck along.
     */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 400)
    public static void squeezesAlongANarrowWayOverStairs(GameTestHelper helper) {
        floor(helper);
        for (int x = 2; x <= 11; x++) {
            for (int z = 0; z < SIZE; z++) {
                if (z != 7) fill(helper, new BlockPos(x, 1, z), new BlockPos(x, 4, z), Blocks.STONE_BRICKS);
            }
        }
        helper.setBlock(new BlockPos(5, 1, 7), stairs(Direction.EAST));
        helper.setBlock(new BlockPos(6, 1, 7), Blocks.STONE);
        helper.setBlock(new BlockPos(7, 1, 7), stairs(Direction.WEST));
        helper.setBlock(new BlockPos(7, 4, 7), Blocks.STONE_BRICKS);
        helper.setBlock(new BlockPos(9, 3, 7), Blocks.STONE_BRICK_SLAB);
        BlockPos post = new BlockPos(13, 1, 7);
        RecruitEntity soldier = soldier(helper, new BlockPos(0, 1, 7), post);
        helper.succeedWhen(() -> helper.assertTrue(arrived(helper, soldier, post, 0.8D),
                "It should make it along the passage, at " + soldier.position()));
    }

    // ---------------------------------------------------------------- supply runs

    /**
     * The main upkeep chest out in the open, the other up some stairs in a room behind a door and a
     * gate. The supply soldier finds its way there and back, carrying the load.
     */
    @GameTest(template = COURSE, batch = "movement", timeoutTicks = 1200)
    public static void supplyRunThroughDoorsGatesAndStairs(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        // A fence line with a gate across the course.
        wallWithGap(helper, 5, 3);
        helper.setBlock(new BlockPos(5, 2, 3), Blocks.AIR);
        helper.setBlock(new BlockPos(5, 1, 3), Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
        // A raised room in the far corner: floor at y 2, walls round it, a door on its west side, steps up to it.
        fill(helper, new BlockPos(8, 1, 8), new BlockPos(13, 1, 13), Blocks.STONE);
        for (int x = 8; x <= 13; x++) {
            for (int z = 8; z <= 13; z++) {
                if (x == 8 || z == 8 || x == 13 || z == 13) fill(helper, new BlockPos(x, 2, z), new BlockPos(x, 4, z), Blocks.STONE_BRICKS);
            }
        }
        door(helper, new BlockPos(8, 2, 11), false);
        helper.setBlock(new BlockPos(7, 1, 11), stairs(Direction.EAST));
        DepotData data = DepotData.get(helper.getLevel());
        BlockPos main = new BlockPos(1, 1, 1);
        BlockPos far = new BlockPos(11, 2, 11);
        helper.setBlock(main, Blocks.CHEST);
        helper.setBlock(far, Blocks.CHEST);
        for (BlockPos chest : new BlockPos[]{main, far}) {
            if (data.at(helper.getLevel(), helper.absolutePos(chest)) != null) data.unmark(helper.getLevel(), data.at(helper.getLevel(), helper.absolutePos(chest)));
            data.mark(helper.getLevel(), helper.absolutePos(chest), owner.getUUID(), DepotType.UPKEEP);
        }
        data.setMain(helper.getLevel(), data.at(helper.getLevel(), helper.absolutePos(main)), true);
        Container stock = (Container) helper.getLevel().getBlockEntity(helper.absolutePos(main));
        stock.setItem(0, new ItemStack(Items.BREAD, 64));
        stock.setItem(1, new ItemStack(Items.BREAD, 64));
        Container target = (Container) helper.getLevel().getBlockEntity(helper.absolutePos(far));

        RecruitEntity runner = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(2, 1, 1));
        runner.setNoAi(false);
        runner.hire(owner);
        runner.getBackpack().clearContent();
        runner.getBackpack().setItem(0, new ItemStack(Items.BREAD, 16));
        runner.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        runner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        runner.setMode(MovementMode.SUPPLY);
        helper.succeedWhen(() -> {
            int bread = 0;
            for (int i = 0; i < target.getContainerSize(); i++) {
                if (target.getItem(i).is(Items.BREAD)) bread += target.getItem(i).getCount();
            }
            helper.assertTrue(bread == 64, "The far chest should be filled, has " + bread);
            helper.assertTrue(!isOpen(helper, new BlockPos(8, 2, 11))
                    && !helper.getBlockState(new BlockPos(5, 1, 3)).getValue(FenceGateBlock.OPEN), "Door and gate shut behind it");
        });
    }

    // ---------------------------------------------------------------- the route finder

    @GameTest(template = COURSE)
    public static void straightLinesOnlyWhereTheyFit(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, new BlockPos(1, 1, 1), null);
        soldier.setNoAi(true);
        RecruitNavigation navigation = (RecruitNavigation) soldier.getNavigation();
        Vec3 from = helper.absoluteVec(new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(navigation.canWalkStraight(from, helper.absoluteVec(new Vec3(5.5D, 1.0D, 4.5D))), "Open ground is fine");
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        helper.assertTrue(!navigation.canWalkStraight(from, helper.absoluteVec(new Vec3(5.5D, 1.0D, 5.5D))), "Not through a block");
        helper.setBlock(new BlockPos(3, 0, 1), Blocks.AIR);
        helper.assertTrue(!navigation.canWalkStraight(from, helper.absoluteVec(new Vec3(5.5D, 1.0D, 1.5D))), "Not over a hole");
        helper.setBlock(new BlockPos(1, 0, 3), Blocks.MAGMA_BLOCK);
        helper.assertTrue(!navigation.canWalkStraight(from, helper.absoluteVec(new Vec3(1.5D, 1.0D, 5.5D))), "Not over magma");
        helper.succeed();
    }
}
