package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ai.RecruitMoveControl;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Trait;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.villagerarmy.gametest.ShieldGameTests.check;
import static com.villagerarmy.gametest.ShieldGameTests.guard;
import static com.villagerarmy.gametest.ShieldGameTests.look;
import static com.villagerarmy.gametest.ShieldGameTests.shieldUp;
import static com.villagerarmy.gametest.ShieldGameTests.yard;

/** Creepers: who goes after them, and who gets out of the way in time. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class CreeperGameTests {
    private static final String COURSE = "course";
    private static final String BATCH = "creepers";

    /** A creeper that stands where it is and isn't after anyone. */
    private static Creeper calm(GameTestHelper helper, BlockPos pos) {
        Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, pos);
        creeper.targetSelector.removeAllGoals(goal -> true);
        return creeper;
    }

    /** One that also hisses, without ever going off. */
    private static Creeper hissing(GameTestHelper helper, BlockPos pos) {
        Creeper creeper = calm(helper, pos);
        // Half its fuse burned, and a fuse far too long to run out during a test.
        CompoundTag tag = new CompoundTag();
        creeper.addAdditionalSaveData(tag);
        tag.putShort("Fuse", (short) 2000);
        creeper.readAdditionalSaveData(tag);
        creeper.setSwellDir(700);
        helper.runAfterDelay(1, () -> creeper.setSwellDir(1));
        return creeper;
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 500)
    public static void soldiersHuntCreepersOnTheirOwn(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 2), Items.IRON_SWORD);
        soldier.setNoAi(false);
        soldier.setStance(Stance.AGGRESSIVE);
        // Not after anyone, and it can't blow up the yard if the soldier is unlucky.
        Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, new BlockPos(5, 1, 8));
        float health = soldier.getHealth();
        helper.succeedWhen(() -> {
            check(helper, creeper.isDeadOrDying(), "A swordsman should go after a creeper by itself");
            check(helper, soldier.getHealth() == health, "And come out of it unhurt");
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void soldiersBackOffFromALitCreeper(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 7), Items.WOODEN_SWORD);
        soldier.setNoAi(false);
        look(soldier, 180.0F);
        Creeper creeper = hissing(helper, new BlockPos(5, 1, 5));
        soldier.setTarget(creeper);
        double start = soldier.distanceTo(creeper);
        boolean[] raised = {false};
        helper.onEachTick(() -> raised[0] |= shieldUp(soldier));
        helper.runAfterDelay(30, () -> {
            check(helper, soldier.distanceTo(creeper) > start + 0.8D, "It should back away, distance " + soldier.distanceTo(creeper));
            check(helper, raised[0], "With its shield up");
            creeper.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void backingOffStopsAtWallsAndLedges(GameTestHelper helper) {
        yard(helper);
        // One has a wall behind it, the other a three block drop.
        for (int x = 6; x < 10; x++) {
            for (int z = 4; z < 9; z++) {
                for (int y = 1; y < 4; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        RecruitEntity walled = guard(helper, new BlockPos(3, 1, 2), Items.IRON_SWORD);
        RecruitEntity ledge = guard(helper, new BlockPos(7, 4, 5), Items.IRON_SWORD);
        for (RecruitEntity soldier : new RecruitEntity[]{walled, ledge}) {
            soldier.setNoAi(false);
            soldier.goalSelector.removeAllGoals(goal -> true);
            // As fast as they come: it takes the longest to stop.
            soldier.setStats(RecruitStats.of(Trait.NIMBLE, 15, 15, RecruitStats.MAX_POTENTIAL, 15));
        }
        helper.onEachTick(() -> {
            for (RecruitEntity soldier : new RecruitEntity[]{walled, ledge}) {
                look(soldier, 0.0F);
                ((RecruitMoveControl) soldier.getMoveControl()).strafe(-1.0F, 0.0F, 0.75D);
            }
        });
        double wallZ = helper.absolutePos(new BlockPos(3, 1, 1)).getZ();
        helper.runAfterDelay(40, () -> {
            check(helper, walled.getZ() < wallZ + 0.6D, "With its back to the wall it stays there, got " + (walled.getZ() - wallZ));
            check(helper, ledge.getY() > helper.absolutePos(new BlockPos(7, 4, 5)).getY() - 0.1D, "It doesn't back off the ledge");
            check(helper, ledge.getZ() < helper.absolutePos(new BlockPos(7, 4, 5)).getZ() + 0.4D, "But goes as far as it can");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 200)
    public static void busySoldiersStepAwayFromALitCreeper(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(4, 1, 5), Items.IRON_SWORD);
        soldier.setNoAi(false);
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(4, 1, 7));
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0D);
        husk.setHealth(400.0F);
        soldier.setTarget(husk);
        float[] health = {0.0F};
        Creeper[] creeper = {null};
        helper.runAfterDelay(20, () -> {
            check(helper, husk.getHealth() < 400.0F, "It's busy with the husk");
            creeper[0] = hissing(helper, new BlockPos(2, 1, 5));
        });
        helper.runAfterDelay(55, () -> {
            check(helper, soldier.distanceTo(creeper[0]) > 5.0D, "It should get clear, distance " + soldier.distanceTo(creeper[0]));
            check(helper, soldier.getTarget() == husk, "Without forgetting who it was fighting");
            creeper[0].discard();
            health[0] = husk.getHealth();
        });
        helper.runAfterDelay(130, () -> {
            check(helper, husk.getHealth() < health[0], "And go back to it when the creeper is gone");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void evenPassiveArchersStepAwayFromALitCreeper(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 5), Items.BOW);
        soldier.setStance(Stance.PASSIVE);
        soldier.holdAt(soldier.blockPosition(), 0.0F);
        soldier.setNoAi(false);
        Creeper creeper = hissing(helper, new BlockPos(5, 1, 3));
        helper.runAfterDelay(35, () -> {
            check(helper, soldier.distanceTo(creeper) > 5.0D, "It should get clear, distance " + soldier.distanceTo(creeper));
            check(helper, soldier.getTarget() == null, "Without starting a fight");
            creeper.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void ridersGetAwayFromALitCreeper(GameTestHelper helper) {
        yard(helper);
        Horse horse = helper.spawn(EntityType.HORSE, new BlockPos(5, 1, 4));
        // A wild one throws its rider now and then.
        horse.setTamed(true);
        RecruitEntity rider = guard(helper, new BlockPos(5, 1, 4), Items.IRON_SWORD);
        rider.setNoAi(false);
        check(helper, rider.startRiding(horse, true), "It mounts up");
        Creeper creeper = hissing(helper, new BlockPos(3, 1, 2));
        rider.setTarget(creeper);
        double[] farthest = {0.0D};
        helper.onEachTick(() -> farthest[0] = Math.max(farthest[0], rider.distanceTo(creeper)));
        helper.runAfterDelay(35, () -> {
            check(helper, rider.getVehicle() == horse, "Still in the saddle");
            check(helper, farthest[0] > 5.5D, "It should ride off, got " + farthest[0] + " away");
            creeper.discard();
            horse.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 200)
    public static void defensiveSoldiersStopCreepersThatAreAfterTheArmy(GameTestHelper helper) {
        yard(helper);
        RecruitEntity comrade = guard(helper, new BlockPos(2, 1, 2), Items.IRON_SWORD);
        comrade.setStance(Stance.PASSIVE);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 2), Items.IRON_SWORD);
        soldier.setNoAi(false);
        soldier.setStance(Stance.DEFENSIVE);
        Creeper creeper = calm(helper, new BlockPos(5, 1, 9));
        LivingEntity[] early = {null};
        helper.onEachTick(() -> {
            if (helper.getTick() < 40 && soldier.getTarget() != null) early[0] = soldier.getTarget();
        });
        helper.runAfterDelay(40, () -> creeper.setTarget(comrade));
        helper.succeedWhen(() -> {
            check(helper, early[0] == null, "A creeper minding its own business is left alone");
            check(helper, helper.getTick() > 40 && creeper.isDeadOrDying(), "One that's after a comrade isn't");
        });
    }
}
