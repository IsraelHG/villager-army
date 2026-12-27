package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.BattleTracker;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ai.RecruitRescueGoal;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.medical.Wounds;
import com.villagerarmy.order.Selector;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Going down, bleeding out, first aid, Medics and bandages. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class WoundedGameTests {
    private static final String TEMPLATE = "empty";
    /** 14 by 6 by 14, empty. */
    private static final String COURSE = "course";
    private static final int YARD = 14;

    private static void floor(GameTestHelper helper) {
        TestGround.await(helper, 5);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(4, 0, 4))) helper.setBlock(pos, Blocks.STONE);
    }

    /** A plain soldier with 20 health and a sword, holding its post. */
    private static RecruitEntity soldier(GameTestHelper helper, Player owner, BlockPos pos) {
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), pos);
        recruit.hire(owner);
        recruit.setTraining(Training.NONE);
        recruit.getBackpack().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) recruit.setItemSlot(slot, ItemStack.EMPTY);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
        recruit.holdAt(recruit.blockPosition(), 0.0F);
        return recruit;
    }

    private static RecruitEntity medic(GameTestHelper helper, Player owner, BlockPos pos, int bandages) {
        RecruitEntity medic = soldier(helper, owner, pos);
        medic.setTraining(Training.of(Specialty.MEDIC, null, 0));
        if (bandages > 0) medic.getBackpack().addItem(new ItemStack(ModItems.BANDAGE.get(), bandages));
        return medic;
    }

    /** A blow just past what the soldier can take. */
    private static void knockDown(RecruitEntity soldier) {
        soldier.invulnerableTime = 0;
        soldier.hurt(soldier.damageSources().generic(), soldier.getHealth() + 2.0F);
    }

    // ---------------------------------------------------------------- going down

    @GameTest(template = TEMPLATE)
    public static void aKillingBlowOnlyWounds(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2));
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 2));
        zombie.setTarget(soldier);
        soldier.setTarget(zombie);
        knockDown(soldier);
        helper.assertTrue(soldier.isAlive() && soldier.isDown(), "It should be down, not dead");
        helper.assertTrue(soldier.getPose() == Pose.SLEEPING && soldier.getBbHeight() < 0.6F, "Lying on the ground");
        helper.assertTrue(soldier.getTarget() == null && zombie.getTarget() == null, "The fight is over for both");
        helper.assertFalse(zombie.canAttack(soldier), "Enemies leave it alone");
        soldier.setTarget(zombie);
        helper.assertTrue(soldier.getTarget() == null, "It can't be ordered to fight either");
        helper.assertTrue(ArmyData.get(helper.getLevel().getServer()).armySize(owner.getUUID()) == 1, "Still in the army");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void someBlowsKillOutright(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity crushed = soldier(helper, owner, new BlockPos(1, 1, 1));
        crushed.hurt(crushed.damageSources().generic(), crushed.getHealth() + crushed.getMaxHealth() + 1.0F);
        helper.assertFalse(crushed.isAlive(), "Nobody gets up from twice their health in one blow");
        RecruitEntity killed = soldier(helper, owner, new BlockPos(3, 1, 1));
        killed.kill();
        helper.assertFalse(killed.isAlive(), "/kill means it");
        RecruitEntity forHire = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(3, 1, 3));
        forHire.hurt(forHire.damageSources().generic(), forHire.getHealth() + 1.0F);
        helper.assertFalse(forHire.isAlive(), "Recruits for hire die as before");
        RecruitEntity down = soldier(helper, owner, new BlockPos(1, 1, 3));
        knockDown(down);
        down.kill();
        helper.assertFalse(down.isAlive(), "So does one that's down already");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void nobodyComesAndItBleedsOut(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2));
        knockDown(soldier);
        int left = soldier.getWounds().ticksLeft();
        helper.assertTrue(left > 2000 && left <= 2400, "Two minutes to live, not " + left);
        soldier.getWounds().setTicksLeft(10);
        helper.runAfterDelay(5, () -> helper.assertTrue(soldier.isAlive(), "Not yet"));
        helper.succeedWhen(() -> {
            helper.assertFalse(soldier.isAlive(), "It should bleed out");
            helper.assertItemEntityPresent(Items.WOODEN_SWORD, new BlockPos(2, 1, 2), 3.0D);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void hitsWhileDownCostTime(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2));
        knockDown(soldier);
        int before = soldier.getWounds().ticksLeft();
        helper.assertTrue(soldier.hurt(soldier.damageSources().generic(), 3.0F), "Something hits it");
        helper.assertTrue(soldier.isDown() && soldier.isAlive(), "Still there");
        helper.assertTrue(soldier.getWounds().ticksLeft() == before - 240, "3 damage costs 12 seconds");
        soldier.getWounds().setTicksLeft(100);
        helper.runAfterDelay(12, () -> {
            soldier.hurt(soldier.damageSources().generic(), 3.0F);
            helper.assertFalse(soldier.isAlive(), "And in the end its life");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void goingDownAgainSoonIsWorse(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2));
        knockDown(soldier);
        int first = soldier.getWounds().ticksLeft();
        soldier.heal(8.0F);
        helper.assertTrue(!soldier.isDown() && soldier.getHealth() > 1.0F, "A strong healing potion gets it up");
        knockDown(soldier);
        helper.assertTrue(soldier.getWounds().ticksLeft() == first / 2, "Half the time: " + soldier.getWounds().ticksLeft());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void woundsSurviveASave(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2));
        knockDown(soldier);
        soldier.getWounds().setTicksLeft(900);
        soldier.getWounds().treat(0.3F, false, false);
        CompoundTag tag = new CompoundTag();
        soldier.saveWithoutId(tag);
        soldier.discard();
        RecruitEntity loaded = ModEntities.RECRUIT.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertTrue(loaded.isDown() && loaded.getPose() == Pose.SLEEPING, "Still down");
        helper.assertTrue(loaded.getWounds().ticksLeft() == 900 && loaded.getWounds().care() > 0.29F, "With the same time left");
        helper.succeed();
    }

    // ---------------------------------------------------------------- first aid

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void aMedicPatchesItUp(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity wounded = soldier(helper, owner, new BlockPos(1, 1, 1));
        RecruitEntity medic = medic(helper, owner, new BlockPos(3, 1, 4), 3);
        knockDown(wounded);
        helper.succeedWhen(() -> {
            helper.assertFalse(wounded.isDown(), "The Medic should get it up");
            helper.assertTrue(wounded.getHealth() >= wounded.getMaxHealth() * 0.7F, "In good shape: " + wounded.getHealth());
            helper.assertFalse(wounded.hasEffect(MobEffects.WEAKNESS), "And steady on its feet");
            helper.assertTrue(medic.getBackpack().countItem(ModItems.BANDAGE.get()) == 2, "It took one bandage");
            BattleTracker.finishAll(helper.getLevel().getServer());
            helper.assertTrue(medic.getServiceRecord().total(Achievement.SAVED_COMRADE) == 1.0F, "It goes on the Medic's record");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void anyComradeCanHelp(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity wounded = soldier(helper, owner, new BlockPos(1, 1, 1));
        soldier(helper, owner, new BlockPos(3, 1, 3));
        knockDown(wounded);
        helper.runAfterDelay(120, () -> helper.assertTrue(wounded.isDown(), "It takes someone untrained a good while"));
        helper.succeedWhen(() -> {
            helper.assertFalse(wounded.isDown(), "But it works");
            helper.assertTrue(wounded.getHealth() <= wounded.getMaxHealth() * 0.4F, "Only just: " + wounded.getHealth());
            helper.assertTrue(wounded.hasEffect(MobEffects.WEAKNESS), "And weak for a while");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void theCommanderCanHelp(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity wounded = soldier(helper, owner, new BlockPos(2, 1, 2));
        wounded.setNoAi(true);
        knockDown(wounded);
        for (int i = 0; i < 29; i++) wounded.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(wounded.isDown(), "Not done yet");
        for (int i = 0; i < 2; i++) wounded.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertFalse(wounded.isDown(), "Six seconds of clicking does it");
        var mode = wounded.getMode();
        wounded.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(wounded.getMode() == mode, "Still holding the button isn't an order");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BANDAGE.get(), 2));
        knockDown(wounded);
        for (int i = 0; i < 20; i++) wounded.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertFalse(wounded.isDown(), "Half that with a bandage");
        helper.assertTrue(owner.getMainHandItem().getCount() == 1, "Which is used up");
        helper.assertTrue(wounded.getHealth() >= wounded.getMaxHealth() * 0.45F, "And does more good");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void bandagesHealTheHurt(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2));
        soldier.setHealth(5.0F);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BANDAGE.get(), 2));
        soldier.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(soldier.getHealth() == 13.0F && owner.getMainHandItem().getCount() == 1, "4 hearts for a bandage");
        soldier.setHealth(soldier.getMaxHealth());
        soldier.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().getCount() == 1, "None wasted on a healthy one");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void medicsTendTheHurt(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity hurt = soldier(helper, owner, new BlockPos(1, 1, 1));
        RecruitEntity medic = medic(helper, owner, new BlockPos(3, 1, 4), 2);
        hurt.setHealth(4.0F);
        helper.succeedWhen(() -> {
            helper.assertTrue(hurt.getHealth() >= 12.0F, "Bandaged: " + hurt.getHealth());
            helper.assertTrue(medic.getBackpack().countItem(ModItems.BANDAGE.get()) == 1, "With exactly one bandage");
        });
    }

    // ---------------------------------------------------------------- in a fight

    /** Asks the goal until it has had its look around. */
    private static boolean wouldHelp(RecruitEntity soldier) {
        RecruitRescueGoal goal = new RecruitRescueGoal(soldier);
        for (int i = 0; i < 6; i++) {
            if (goal.canUse()) return true;
        }
        return false;
    }

    @GameTest(template = TEMPLATE)
    public static void medicsGoMidFightAndTheRestAfter(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity wounded = soldier(helper, owner, new BlockPos(0, 1, 0));
        RecruitEntity rifleman = soldier(helper, owner, new BlockPos(0, 1, 3));
        RecruitEntity medic = medic(helper, owner, new BlockPos(1, 1, 1), 1);
        for (RecruitEntity soldier : new RecruitEntity[]{wounded, rifleman, medic}) soldier.setNoAi(true);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        knockDown(wounded);
        rifleman.setTarget(zombie);
        medic.setTarget(zombie);
        helper.assertFalse(wouldHelp(rifleman), "A soldier finishes the fight first");
        helper.assertTrue(wouldHelp(medic), "A Medic goes now");
        zombie.setPos(medic.getX() + 1.5D, medic.getY(), medic.getZ());
        helper.assertFalse(wouldHelp(medic), "Unless something is on top of it");
        medic.setTarget(null);
        rifleman.setTarget(null);
        helper.assertTrue(wouldHelp(rifleman), "Once it's quiet anyone goes");
        wounded.getWounds().claim(medic);
        helper.assertFalse(wouldHelp(rifleman), "But not when a Medic is on the way");
        wounded.getWounds().claim(rifleman);
        helper.assertTrue(wouldHelp(medic), "A Medic takes over from a soldier");
        helper.succeed();
    }

    /**
     * A floor with a wall around it. The tests run deep underground, where someone who's dragged off the
     * edge can end up in a cave. On its own too, since a zombie from the test next door counts as danger.
     */
    private static void yard(GameTestHelper helper) {
        TestGround.await(helper, YARD);
        for (int x = 0; x < YARD; x++) {
            for (int z = 0; z < YARD; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                if (x > 0 && z > 0 && x < YARD - 1 && z < YARD - 1) continue;
                for (int y = 1; y < 5; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
    }

    @GameTest(template = COURSE, batch = "rescue", timeoutTicks = 500)
    public static void medicsDragTheWoundedAway(GameTestHelper helper) {
        yard(helper);
        Player owner = helper.makeMockPlayer();
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 1, 5))));
        RecruitEntity wounded = soldier(helper, owner, new BlockPos(4, 1, 4));
        RecruitEntity medic = medic(helper, owner, new BlockPos(5, 1, 5), 1);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
        zombie.setTarget(owner);
        // Passive, so the Medic isn't drawn off by the zombie.
        medic.setStance(com.villagerarmy.entity.order.Stance.PASSIVE);
        knockDown(wounded);
        Vec3 fell = wounded.position();
        boolean[] seen = new boolean[1];
        double[] moved = new double[1];
        helper.onEachTick(() -> {
            if (wounded.getVehicle() != medic) return;
            seen[0] = true;
            moved[0] = Math.max(moved[0], wounded.position().distanceTo(fell));
            double gap = wounded.position().distanceTo(medic.position());
            helper.assertTrue(gap > 0.9D && gap < 1.7D, "Right behind the Medic, not " + gap);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(seen[0], "The Medic should take hold of it");
            helper.assertFalse(wounded.isDown(), "And patch it up");
            helper.assertTrue(moved[0] > 2.0D, "Further off: " + moved[0]);
            helper.assertFalse(wounded.isPassenger() || medic.isVehicle() || medic.isCrouching(), "Everyone back on their own feet");
        });
    }

    // ---------------------------------------------------------------- medics

    @GameTest(template = TEMPLATE)
    public static void theMedicClassIsAMedic(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(2, 1, 2));
        RecruitClass medic = RecruitClassManager.get(new ResourceLocation(VillagerArmy.MODID, "medic")).orElseThrow();
        recruit.applyClass(medic);
        helper.assertTrue(recruit.isMedic() && Selector.matches(recruit, Selector.MEDICS), "Trained before you hire it");
        helper.assertTrue(recruit.getBackpack().countItem(ModItems.BANDAGE.get()) == 8, "With bandages");
        recruit.applyClass(RecruitClassManager.get(new ResourceLocation(VillagerArmy.MODID, "bowman")).orElseThrow());
        helper.assertFalse(recruit.isMedic(), "A bowman isn't");
        recruit.setTraining(Training.of(Specialty.SCOUT, Specialty.MEDIC, 0));
        helper.assertTrue(recruit.isMedic(), "A second specialty counts");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void theClockReadsRight(GameTestHelper helper) {
        helper.assertTrue(Wounds.clock(2400).equals("2:00") && Wounds.clock(1).equals("0:01") && Wounds.clock(1290).equals("1:05"),
                "2:00, 0:01 and 1:05");
        helper.succeed();
    }
}
