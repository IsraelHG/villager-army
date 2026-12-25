package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Following and protecting someone: a player, an animal, any living thing. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class ProtectGameTests {
    /** 14 by 6 by 14, empty. */
    private static final String COURSE = "course";
    private static final int SIZE = 14;
    /** On their own, and cleaned up after: hostile mobs next door put off the Medics in other tests. */
    private static final String BATCH = "protect";
    private static final String LEFTOVER = "villagerarmy_protect_test";

    @AfterBatch(batch = BATCH)
    public static void clearUp(ServerLevel level) {
        List<Entity> leftovers = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity.getTags().contains(LEFTOVER)) leftovers.add(entity);
        }
        leftovers.forEach(Entity::discard);
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
    }

    private static RecruitEntity soldier(GameTestHelper helper, Player owner, BlockPos pos) {
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), pos);
        recruit.addTag(LEFTOVER);
        recruit.hire(owner);
        recruit.setTraining(Training.NONE);
        recruit.setStance(Stance.DEFENSIVE);
        recruit.getBackpack().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) recruit.setItemSlot(slot, ItemStack.EMPTY);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        recruit.holdAt(recruit.blockPosition(), 0.0F);
        return recruit;
    }

    /** A mob that stands where it's put and does nothing. */
    private static <T extends Mob> T still(GameTestHelper helper, EntityType<T> type, BlockPos pos) {
        T mob = helper.spawn(type, pos);
        mob.addTag(LEFTOVER);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        return mob;
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 400)
    public static void guardsActBeforeTheFirstHit(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(5, 1, 5));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 5));
        LivingEntity husk = still(helper, EntityType.HUSK, new BlockPos(11, 1, 5));
        guard.protect(cow);
        helper.succeedWhen(() -> {
            helper.assertFalse(husk.isAlive(), "The husk near the cow should be dealt with");
            helper.assertTrue(cow.getHealth() == cow.getMaxHealth(), "And the cow left alone");
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void onlyRealThreatsCount(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(5, 1, 5));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 5));
        guard.setNoAi(true);
        guard.protect(cow);
        still(helper, EntityType.PIG, new BlockPos(7, 1, 5));
        still(helper, EntityType.ENDERMAN, new BlockPos(8, 1, 8));
        Mob creeper = still(helper, EntityType.CREEPER, new BlockPos(9, 1, 5));
        helper.assertTrue(guard.getGuard().threat() == null, "Nothing here is a threat to a swordsman's cow");
        guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        helper.assertTrue(guard.getGuard().threat() == creeper, "An archer deals with the creeper");
        guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        creeper.setTarget(cow);
        helper.assertTrue(guard.getGuard().threat() == creeper, "So does anyone once it's after the cow");
        creeper.discard();
        for (int z = 0; z < SIZE; z++) {
            for (int y = 1; y < 5; y++) helper.setBlock(new BlockPos(9, y, z), Blocks.STONE);
        }
        Mob husk = still(helper, EntityType.HUSK, new BlockPos(11, 1, 5));
        helper.assertTrue(guard.getGuard().threat() == null, "Behind a wall it's no danger");
        husk.setTarget(cow);
        helper.assertTrue(guard.getGuard().threat() == husk, "Unless it's coming for the cow");
        helper.succeed();
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void whoeverHurtsTheWardComesFirst(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(5, 1, 5));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 5));
        guard.setNoAi(true);
        guard.protect(cow);
        still(helper, EntityType.HUSK, new BlockPos(6, 1, 6));
        Mob wolf = still(helper, EntityType.WOLF, new BlockPos(10, 1, 10));
        cow.hurt(cow.damageSources().mobAttack(wolf), 1.0F);
        helper.assertTrue(guard.getGuard().threat() == wolf, "The wolf bit the cow, however tame it looks");
        helper.succeed();
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void theWholeArmyLeavesTheWardAlone(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        LivingEntity husk = still(helper, EntityType.HUSK, new BlockPos(5, 1, 5));
        RecruitEntity guard = soldier(helper, owner, new BlockPos(3, 1, 5));
        RecruitEntity comrade = soldier(helper, owner, new BlockPos(3, 1, 8));
        RecruitEntity stranger = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 11));
        for (RecruitEntity recruit : new RecruitEntity[]{guard, comrade, stranger}) recruit.setNoAi(true);
        guard.setTarget(husk);
        helper.assertTrue(comrade.canAttack(husk), "A husk is fair game");
        guard.protect(husk);
        helper.assertTrue(guard.getTarget() == null, "It breaks off the fight");
        helper.assertFalse(guard.canAttack(husk) || comrade.canAttack(husk), "Nobody in the army attacks it now");
        helper.assertTrue(stranger.canAttack(husk), "Someone else's army may");
        husk.setLastHurtMob(guard);
        guard.setLastHurtByMob(husk);
        helper.assertFalse(guard.canAttack(husk), "Not even when it hits back");
        guard.setMode(MovementMode.FOLLOW);
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(comrade.canAttack(husk), "Fair game again once nobody protects it");
            helper.succeed();
        });
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 400)
    public static void guardsKeepUpAndSpreadOut(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        LivingEntity villager = still(helper, EntityType.VILLAGER, new BlockPos(9, 1, 9));
        RecruitEntity[] guards = new RecruitEntity[3];
        for (int i = 0; i < guards.length; i++) {
            guards[i] = soldier(helper, owner, new BlockPos(1, 1, 1 + i));
            guards[i].protect(villager);
        }
        helper.succeedWhen(() -> {
            for (RecruitEntity guard : guards) {
                helper.assertTrue(guard.distanceTo(villager) < 7.5F && guard.getNavigation().isDone(), "Everyone should be in place");
                for (RecruitEntity other : guards) {
                    helper.assertTrue(guard == other || guard.distanceTo(other) > 1.0F, "With room between them");
                }
            }
        });
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void guardsWaitForAWardOutOfReach(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(9, 1, 9));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 3));
        guard.setNoAi(true);
        guard.protect(cow);
        Vec3 last = cow.position();
        cow.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        for (int i = 0; i < 100; i++) guard.getGuard().tick();
        helper.assertTrue(guard.getMode() == MovementMode.PROTECT, "It may come back");
        helper.assertTrue(last.equals(guard.getLeashCenter()), "They wait where they last saw it");

        CompoundTag tag = new CompoundTag();
        guard.addAdditionalSaveData(tag);
        RecruitEntity loaded = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 6));
        loaded.setNoAi(true);
        loaded.readAdditionalSaveData(tag);
        helper.assertTrue(loaded.getMode() == MovementMode.PROTECT && last.equals(loaded.getLeashCenter()), "Also after a restart");
        helper.assertTrue(loaded.getWardName() != null, "And they know who it was");
        helper.succeed();
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void guardsComeBackWhenTheWardDies(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(9, 1, 9));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 3));
        guard.setNoAi(true);
        guard.protect(cow);
        guard.getGuard().tick();
        cow.kill();
        guard.getGuard().tick();
        helper.assertTrue(guard.getMode() == MovementMode.FOLLOW, "Nobody left to protect");
        guard.getGuard().tick();
        helper.assertTrue(guard.getWardName() == null, "And the name goes from its screen");
        helper.succeed();
    }

    @GameTest(template = COURSE, batch = BATCH)
    public static void passiveSoldiersTurnDefensive(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(9, 1, 9));
        RecruitEntity guard = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 3));
        guard.setStance(Stance.PASSIVE);
        guard.protect(cow);
        helper.assertTrue(guard.getStance() == Stance.DEFENSIVE, "A passive guard is no guard");
        guard.setStance(Stance.RAID);
        guard.protect(cow);
        helper.assertTrue(guard.getStance() == Stance.RAID, "Any other stance stays");
        helper.succeed();
    }

    @GameTest(template = COURSE, batch = BATCH, timeoutTicks = 400)
    public static void medicsBandageTheirWard(GameTestHelper helper) {
        floor(helper);
        LivingEntity cow = still(helper, EntityType.COW, new BlockPos(6, 1, 6));
        cow.setHealth(2.0F);
        RecruitEntity medic = soldier(helper, helper.makeMockPlayer(), new BlockPos(3, 1, 3));
        medic.setTraining(Training.of(Specialty.MEDIC, null, 0));
        medic.getBackpack().addItem(new ItemStack(ModItems.BANDAGE.get(), 2));
        medic.protect(cow);
        helper.succeedWhen(() -> helper.assertTrue(cow.getHealth() > 5.0F, "The cow should be patched up"));
    }
}
