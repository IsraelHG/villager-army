package com.villagerarmy.gametest;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** What soldiers do with their shields: arrows, melee hits, and when to put it down again. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class ShieldGameTests {
    private static final String COURSE = "course";
    private static final String BATCH = "shields";
    private static final int YARD = 11;

    /** A walled yard, so nothing from the tests next door gets in. */
    static void yard(GameTestHelper helper) {
        TestGround.await(helper, YARD);
        for (int x = 0; x < YARD; x++) {
            for (int z = 0; z < YARD; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                if (x > 0 && z > 0 && x < YARD - 1 && z < YARD - 1) continue;
                for (int y = 1; y < 5; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
    }

    /** A soldier looking along +z that stays where it is. */
    static RecruitEntity guard(GameTestHelper helper, BlockPos pos, Item weapon) {
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = helper.spawn(ModEntities.RECRUIT.get(), pos);
        soldier.hire(owner);
        soldier.setTraining(Training.NONE);
        soldier.setRank(Rank.PRIVATE_E1);
        soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        soldier.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        soldier.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
        soldier.setNoAi(true);
        look(soldier, 0.0F);
        return soldier;
    }

    static void look(RecruitEntity soldier, float yaw) {
        soldier.setYRot(yaw);
        soldier.setYBodyRot(yaw);
        soldier.setYHeadRot(yaw);
    }

    static boolean shieldUp(RecruitEntity soldier) {
        return soldier.isUsingItem() && soldier.getUsedItemHand() == InteractionHand.OFF_HAND;
    }

    /** An arrow flying flat at a point next to or on the soldier, from {@code away}. */
    private static Arrow shoot(GameTestHelper helper, RecruitEntity soldier, Vec3 away, double beside, double speed) {
        Vec3 aim = soldier.position().add(beside, 1.2D, 0.0D);
        Arrow arrow = new Arrow(helper.getLevel(), aim.x + away.x, aim.y, aim.z + away.z);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(away.normalize().scale(-speed));
        helper.getLevel().addFreshEntity(arrow);
        return arrow;
    }

    static void check(GameTestHelper helper, boolean ok, String what) {
        helper.assertTrue(ok, what);
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 60)
    public static void shieldsStopArrowsAndComeDownAgain(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 2), Items.IRON_SWORD);
        float health = soldier.getHealth();
        boolean[] raised = {false};
        helper.runAfterDelay(5, () -> {
            check(helper, !shieldUp(soldier), "No danger, no shield");
            shoot(helper, soldier, new Vec3(0.0D, 0.0D, 6.0D), 0.0D, 1.0D);
        });
        helper.onEachTick(() -> raised[0] |= shieldUp(soldier));
        helper.runAfterDelay(30, () -> {
            check(helper, raised[0], "It should raise its shield for the arrow");
            check(helper, soldier.getHealth() == health, "The shield should stop the arrow, health " + soldier.getHealth());
            check(helper, !shieldUp(soldier), "And come down again");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 60)
    public static void soldiersTurnTheirShieldToTheSide(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(2, 1, 5), Items.IRON_SWORD);
        look(soldier, 0.0F);
        float health = soldier.getHealth();
        helper.runAfterDelay(5, () -> shoot(helper, soldier, new Vec3(6.0D, 0.0D, 0.0D), 0.0D, 1.0D));
        helper.runAfterDelay(25, () -> {
            check(helper, soldier.getHealth() == health, "Turned and blocked, health " + soldier.getHealth());
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 60)
    public static void shieldsMissWhatComesFromBehind(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 8), Items.IRON_SWORD);
        float health = soldier.getHealth();
        boolean[] raised = {false};
        helper.runAfterDelay(5, () -> shoot(helper, soldier, new Vec3(0.0D, 0.0D, -6.0D), 0.0D, 1.0D));
        helper.onEachTick(() -> raised[0] |= shieldUp(soldier));
        helper.runAfterDelay(25, () -> {
            check(helper, soldier.getHealth() < health && !raised[0], "It can't see behind itself");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 60)
    public static void shieldsStayDownForArrowsThatMiss(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 2), Items.IRON_SWORD);
        boolean[] raised = {false};
        helper.runAfterDelay(5, () -> {
            shoot(helper, soldier, new Vec3(0.0D, 0.0D, 6.0D), 3.0D, 1.0D);
            // Its own arrow can't hurt it either.
            Arrow own = shoot(helper, soldier, new Vec3(0.0D, 0.0D, 6.0D), 0.0D, 1.0D);
            own.setOwner(soldier);
        });
        helper.onEachTick(() -> raised[0] |= shieldUp(soldier));
        helper.runAfterDelay(25, () -> {
            check(helper, !raised[0], "Nothing was going to hurt it");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void shieldsCatchSomeMeleeHits(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 5), Items.IRON_SWORD);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 1, 6));
        int tries = 1000;
        int front = blocks(soldier, zombie, tries);
        int wanted = tries * Config.SHIELD_BLOCK_CHANCE.get() / 100;
        check(helper, Math.abs(front - wanted) < tries / 12, "About " + wanted + " of " + tries + " from the front, got " + front);
        look(soldier, 180.0F);
        int back = blocks(soldier, zombie, 200);
        check(helper, back == 0 && !shieldUp(soldier), "None from behind, got " + back);
        look(soldier, 0.0F);
        soldier.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        check(helper, blocks(soldier, zombie, 50) == 0, "None without a shield");
        // Archers have their hands full.
        soldier.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        soldier.setTarget(zombie);
        check(helper, blocks(soldier, zombie, 50) == 0, "None while it fights with a bow");
        helper.succeed();
    }

    /** Hits the soldier over and over, each time as if the last one never happened. */
    private static int blocks(RecruitEntity soldier, Zombie zombie, int tries) {
        int blocked = 0;
        boolean shield = !soldier.getOffhandItem().isEmpty();
        for (int i = 0; i < tries; i++) {
            soldier.stopUsingItem();
            soldier.invulnerableTime = 0;
            soldier.setHealth(soldier.getMaxHealth());
            if (shield) soldier.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            if (!soldier.hurt(soldier.damageSources().mobAttack(zombie), 3.0F)) blocked++;
        }
        return blocked;
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 260)
    public static void archersCantPinASoldierBehindItsShield(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 3), Items.IRON_SWORD);
        soldier.setNoAi(false);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 1, 5));
        zombie.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0D);
        zombie.setHealth(400.0F);
        soldier.setTarget(zombie);
        boolean[] raised = {false};
        int[] swings = {0};
        float[] last = {400.0F};
        helper.onEachTick(() -> {
            soldier.setHealth(soldier.getMaxHealth());
            raised[0] |= shieldUp(soldier);
            if (zombie.getHealth() < last[0]) swings[0]++;
            last[0] = zombie.getHealth();
            // From over the zombie's head, so it doesn't get in the way.
            if (helper.getTick() % 8 != 0) return;
            Vec3 aim = soldier.position().add(0.0D, 1.2D, 0.0D);
            Vec3 from = aim.add(0.0D, 3.0D, 4.0D);
            Arrow arrow = new Arrow(helper.getLevel(), from.x, from.y, from.z);
            arrow.setNoGravity(true);
            arrow.setDeltaMovement(aim.subtract(from).normalize().scale(1.2D));
            helper.getLevel().addFreshEntity(arrow);
        });
        helper.runAfterDelay(240, () -> {
            check(helper, raised[0], "It should use its shield");
            check(helper, swings[0] >= 5, "And keep fighting under fire, hit it " + swings[0] + " times");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 500)
    public static void shieldmanWalksDownASkeleton(GameTestHelper helper) {
        yard(helper);
        RecruitEntity soldier = guard(helper, new BlockPos(5, 1, 1), Items.IRON_SWORD);
        soldier.setNoAi(false);
        Skeleton skeleton = helper.spawn(EntityType.SKELETON, new BlockPos(5, 1, 9));
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        skeleton.setTarget(soldier);
        soldier.setTarget(skeleton);
        helper.succeedWhen(() -> check(helper, !skeleton.isAlive() && soldier.isAlive() && !soldier.isDown(), "The shieldman should win"));
    }
}
