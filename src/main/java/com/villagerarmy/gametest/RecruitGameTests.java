package com.villagerarmy.gametest;

import com.mojang.authlib.GameProfile;
import com.villagerarmy.Config;
import com.villagerarmy.compat.ActivationRange;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ArmyGathering;
import com.villagerarmy.army.AwayReport;
import com.villagerarmy.army.BattleTracker;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.PromotionBoard;
import com.villagerarmy.army.PromotionRequirements;
import com.villagerarmy.army.RankAbilities;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.ArmorShare;
import com.villagerarmy.entity.Quivers;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.entity.WeaponCare;
import com.villagerarmy.entity.WeaponShare;
import com.villagerarmy.entity.ai.FileDiscipline;
import com.villagerarmy.entity.ai.RecruitLootChestGoal;
import com.villagerarmy.entity.ai.RecruitMeleeAttackGoal;
import com.villagerarmy.entity.order.Formation;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.network.PatrolOrdersPacket;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.patrol.RoutePoint;
import com.villagerarmy.patrol.RouteRecorder;
import com.villagerarmy.registry.ModItems;
import com.villagerarmy.registry.ModTags;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Trait;
import com.villagerarmy.hiring.HiringService.HireResult;
import com.villagerarmy.hiring.HiringService;
import com.villagerarmy.menu.RecruitEquipmentContainer;
import com.villagerarmy.menu.RecruitMenu;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.order.Selector;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.spawning.VillageRecruitSpawner;
import com.villagerarmy.world.PlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Runs inside a real server with {@code gradlew runGameTestServer}. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class RecruitGameTests {
    private static final String TEMPLATE = "empty";

    private static void floor(GameTestHelper helper) {
        TestGround.await(helper, 5);
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    private static RecruitClass recruitClass(String path) {
        return RecruitClassManager.get(new ResourceLocation(VillagerArmy.MODID, path))
                .orElseThrow(() -> new IllegalStateException("Missing recruit class " + path));
    }

    private static RecruitEntity spawnForHire(GameTestHelper helper, BlockPos pos) {
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), pos);
        recruit.setNoAi(false);
        return recruit;
    }

    /** A mock player standing next to the recruit (hiring checks the distance). */
    private static Player mockPlayerNear(GameTestHelper helper, RecruitEntity recruit) {
        Player player = helper.makeMockPlayer();
        player.setPos(recruit.getX() + 1.0D, recruit.getY(), recruit.getZ());
        return player;
    }

    /** A recruit already in a (mock) player's army. */
    private static RecruitEntity spawnHired(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 2));
        recruit.hire(helper.makeMockPlayer());
        return recruit;
    }

    @GameTest(template = TEMPLATE)
    public static void hiresRecruitForClassPrice(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 2));
        recruit.applyClass(recruitClass("soldier"));
        Player player = mockPlayerNear(helper, recruit);
        player.getInventory().add(new ItemStack(Items.EMERALD, 10));
        int price = HiringService.priceFor(recruit, 0);

        HireResult result = HiringService.tryHire(player, recruit);

        helper.assertTrue(result == HireResult.HIRED, "Expected HIRED, got " + result);
        helper.assertTrue(recruit.isOwnedBy(player), "The recruit should belong to the player who paid");
        int left = player.getInventory().countItem(Items.EMERALD);
        helper.assertTrue(left == 10 - price, "Expected " + (10 - price) + " emeralds left, found " + left);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void refusesWhenTooFewEmeralds(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 2));
        recruit.applyClass(recruitClass("crossbowman"));
        Player player = mockPlayerNear(helper, recruit);
        player.getInventory().add(new ItemStack(Items.EMERALD, 2));

        HireResult result = HiringService.tryHire(player, recruit);

        helper.assertTrue(result == HireResult.NOT_ENOUGH_EMERALDS, "Expected NOT_ENOUGH_EMERALDS, got " + result);
        helper.assertTrue(!recruit.isHired(), "The recruit should still be for hire");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 2, "No emeralds should be taken");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void classGivesLoadout(GameTestHelper helper) {
        floor(helper);
        RecruitEntity bowman = spawnForHire(helper, new BlockPos(1, 1, 2));
        bowman.applyClass(recruitClass("bowman"));
        RecruitEntity shieldman = spawnForHire(helper, new BlockPos(3, 1, 2));
        shieldman.applyClass(recruitClass("shieldman"));

        helper.assertTrue(bowman.getMainHandItem().is(Items.BOW), "Bowman should carry a bow");
        helper.assertTrue(bowman.hasAmmo(), "Bowman should carry arrows");
        helper.assertTrue(shieldman.getOffhandItem().is(Items.SHIELD), "Shieldman should carry a shield");
        // Born vitality varies per recruit, so compare without it.
        float shieldBase = shieldman.getMaxHealth() - shieldman.getStats().healthBonus();
        float bowBase = bowman.getMaxHealth() - bowman.getStats().healthBonus();
        helper.assertTrue(shieldBase > bowBase, "Shieldman should have bonus health");
        helper.assertTrue(shieldman.getHealth() == shieldman.getMaxHealth(), "Recruits should start at full health");
        helper.succeed();
    }

    /** Own batch: recruits for hire from other tests nearby would count toward this village's limit. */
    @GameTest(template = TEMPLATE, batch = "spawning")
    public static void villageSpawnsRecruitsForHire(GameTestHelper helper) {
        floor(helper);
        for (int i = 0; i < 6; i++) {
            Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(i % 5, 1, i / 5 * 2));
            villager.setNoAi(true);
        }
        BlockPos center = helper.absolutePos(new BlockPos(2, 1, 2));
        AABB village = new AABB(center).inflate(64.0D);
        // Recruits for hire left over from earlier batches would count toward this village's limit.
        helper.getLevel().getEntitiesOfClass(RecruitEntity.class, village, r -> !r.isHired()).forEach(RecruitEntity::discard);
        int villagers = helper.getLevel().getEntitiesOfClass(Villager.class, village).size();
        helper.assertTrue(villagers >= 6, "Expected 6 villagers in range, found " + villagers);

        List<BlockPos> handled = new ArrayList<>();
        Optional<RecruitEntity> spawned = VillageRecruitSpawner.trySpawn(helper.getLevel(), center, handled, true);

        helper.assertTrue(spawned.isPresent(), "Six villagers should count as a village with a recruit to hire (handled "
                + handled + ", floor at " + helper.absolutePos(BlockPos.ZERO) + ")");
        helper.assertTrue(!spawned.get().isHired(), "Village recruits should be for hire");
        helper.assertTrue(spawned.get().getRecruitClassId() != null, "Village recruits should get a class");
        Optional<RecruitEntity> again = VillageRecruitSpawner.trySpawn(helper.getLevel(), center, handled, true);
        helper.assertTrue(again.isEmpty(), "A village should be handled only once per round");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void formationsGiveOneSpotEach(GameTestHelper helper) {
        for (Formation formation : Formation.values()) {
            for (int count : new int[]{1, 4, 7, 12}) {
                List<Vec3> offsets = formation.offsets(count, 37.0F);
                helper.assertTrue(offsets.size() == count,
                        formation + " gave " + offsets.size() + " spots for " + count + " recruits");
                if (formation == Formation.NONE) continue;
                Set<String> spots = new HashSet<>();
                for (Vec3 v : offsets) spots.add(Math.round(v.x * 10) + ":" + Math.round(v.z * 10));
                helper.assertTrue(spots.size() == count, formation + " put two recruits on the same spot");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void crossbowmanShootsTarget(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(0, 1, 2));
        recruit.applyClass(recruitClass("crossbowman"));
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        recruit.hire(helper.makeMockPlayer());
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 2));
        zombie.setNoAi(true);
        float startHealth = zombie.getHealth();
        recruit.setTarget(zombie);
        helper.succeedWhen(() -> {
            AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).inflate(8.0D);
            boolean shot = zombie.getHealth() < startHealth
                    || !helper.getLevel().getEntitiesOfClass(AbstractArrow.class, area).isEmpty();
            helper.assertTrue(shot, "The crossbowman should have fired");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void killsGiveLevels(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        helper.assertTrue(recruit.getExperienceLevel() == 1, "Soldiers start at level 1");

        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
        EnderMan enderman = helper.spawn(EntityType.ENDERMAN, new BlockPos(3, 1, 3));
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 3));
        for (net.minecraft.world.entity.Mob mob : List.of(zombie, enderman, pig)) mob.setNoAi(true);
        int zombieXp = RecruitEntity.killXp(zombie);
        helper.assertTrue(RecruitEntity.killXp(pig) == 1, "Animals are worth next to nothing");
        helper.assertTrue(RecruitEntity.killXp(enderman) > zombieXp && zombieXp > 1, "Tougher enemies are worth more");

        float health = recruit.getMaxHealth();
        recruit.giveExperiencePoints((int) com.villagerarmy.entity.Growth.xpNeeded(1));
        helper.assertTrue(recruit.getExperienceLevel() == 2, "Enough XP makes level 2");
        helper.assertTrue(recruit.getMaxHealth() > health, "A level makes the soldier a little tougher");


        for (Rank rank : Rank.values()) {
            Rank next = rank.next();
            if (next == null) continue;
            helper.assertTrue(next.levelRequired() > rank.levelRequired(), "Higher ranks need a higher level");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void promotionWaitsForTheLevel(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        ArmyData army = ArmyData.get(helper.getLevel().getServer());
        long now = ServiceRecord.clock(helper.getLevel());
        helper.assertTrue(PromotionBoard.check(recruit, army, now, 0.0F) == PromotionBoard.Hold.LEVEL,
                "A level 1 Private isn't ready for promotion");
        recruit.setExperienceLevel(Rank.PRIVATE_E2.levelRequired());
        helper.assertTrue(PromotionBoard.check(recruit, army, now, 0.0F) != PromotionBoard.Hold.LEVEL,
                "Reaching the level clears that requirement");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void mendingRepairsArmorFromOrbs(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        chest.enchant(Enchantments.MENDING, 1);
        chest.setDamageValue(100);
        recruit.setItemSlot(EquipmentSlot.CHEST, chest);
        helper.getLevel().addFreshEntity(new ExperienceOrb(helper.getLevel(), recruit.getX(), recruit.getY() + 0.3D, recruit.getZ(), 20));
        helper.succeedWhen(() -> {
            int damage = recruit.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
            helper.assertTrue(damage < 100, "Chestplate should be repaired, damage is " + damage);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void armorWearsWhenHit(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        recruit.hurt(helper.getLevel().damageSources().mobAttack(pig), 8.0F);
        int damage = recruit.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
        helper.assertTrue(damage > 0, "Chestplate should lose durability when the recruit is hit");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void meleeWearsWeaponAndKillDropsXp(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 2));
        zombie.setNoAi(true);
        helper.runAfterDelay(2, () -> {
            zombie.setHealth(1.0F);
            boolean hit = recruit.doHurtTarget(zombie);
            helper.assertTrue(hit, "The recruit's attack should land");
            helper.assertTrue(recruit.getMainHandItem().getDamageValue() > 0, "The sword should lose durability");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(zombie.isDeadOrDying(), "The zombie should be dead");
            BattleTracker.finishAll(helper.getLevel().getServer());
            helper.assertTrue(recruit.getServiceRecord().total(Achievement.KILL) == 1.0F, "The kill should go on the service record");
            helper.assertTrue(recruit.getServiceRecord().merit() > 0, "The battle should earn merit");
        });
        helper.succeedWhen(() -> {
            AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).inflate(6.0D);
            boolean orbOrXp = recruit.getTotalExperience() > 0
                    || !helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, area).isEmpty();
            helper.assertTrue(orbOrXp, "The zombie should drop XP that the recruit can collect");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void hungryRecruitEatsFromBackpack(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.getFoodData().setFoodLevel(8);
        recruit.getFoodData().setSaturation(0.0F);
        recruit.getBackpack().setItem(0, new ItemStack(Items.BREAD, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(recruit.getFoodData().getFoodLevel() > 8, "The recruit should have eaten");
            helper.assertTrue(recruit.getBackpack().getItem(0).getCount() < 4, "Bread should be used up");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void hiresStartUnarmoredWithWoodenWeapons(GameTestHelper helper) {
        floor(helper);
        RecruitEntity soldier = spawnForHire(helper, new BlockPos(2, 1, 2));
        soldier.applyClass(recruitClass("soldier"));
        helper.assertTrue(soldier.getMainHandItem().is(Items.WOODEN_SWORD), "Soldier should start with a wooden sword");
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            helper.assertTrue(soldier.getItemBySlot(slot).isEmpty(), "Soldier should start without armor, found " + soldier.getItemBySlot(slot));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void statsApplyAndSurviveSaving(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        RecruitStats stats = RecruitStats.of(Trait.STURDY, 31, 0, 15, 7);
        recruit.setStats(stats);
        // Sturdy raises vitality: score 1.25 of the +6 health bonus.
        float expected = 20.0F + 7.5F;
        helper.assertTrue(Math.abs(recruit.getMaxHealth() - expected) < 0.01F,
                "Expected max health " + expected + ", got " + recruit.getMaxHealth());

        CompoundTag saved = new CompoundTag();
        recruit.saveWithoutId(saved);
        RecruitEntity copy = ModEntities.RECRUIT.get().create(helper.getLevel());
        helper.assertTrue(copy != null, "Could not create a recruit");
        copy.load(saved);
        helper.assertTrue(copy.getStats().pack() == stats.pack(), "Trait and potential should survive saving");
        helper.assertTrue(Math.abs(copy.getMaxHealth() - expected) < 0.01F, "Loaded recruit should keep its vitality bonus");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rightClickOrderCyclesFollowHoldPatrol(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 2));
        Player owner = mockPlayerNear(helper, recruit);
        recruit.hire(owner);
        helper.assertTrue(recruit.getMode() == MovementMode.FOLLOW, "A new hire should follow");
        recruit.cycleOrder(owner);
        helper.assertTrue(recruit.getMode() == MovementMode.HOLD, "First click should hold, got " + recruit.getMode());
        recruit.cycleOrder(owner);
        helper.assertTrue(recruit.getMode() == MovementMode.PATROL, "Second click should patrol, got " + recruit.getMode());
        helper.assertTrue(recruit.getOrders().patrolCenter() != null, "Patrol needs a center");
        recruit.cycleOrder(owner);
        helper.assertTrue(recruit.getMode() == MovementMode.FOLLOW, "Third click should follow again, got " + recruit.getMode());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void hurtRecruitEatsAndDrawsWeaponAgain(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
        recruit.getFoodData().setFoodLevel(19);
        recruit.getFoodData().setSaturation(0.0F);
        recruit.setHealth(6.0F);
        recruit.getBackpack().setItem(0, new ItemStack(Items.BREAD, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(recruit.getFoodData().getSaturation() > 0.0F, "A hurt recruit should eat even when barely hungry");
            helper.assertTrue(recruit.getMainHandItem().is(Items.WOODEN_SWORD), "The sword should be back in hand");
            helper.assertTrue(recruit.getBackpack().getItem(0).is(Items.BREAD)
                    && recruit.getBackpack().getItem(0).getCount() == 3, "The rest of the bread should be back in the backpack");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void weaponSetsAttackSpeed(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        // Held-item bonuses are applied on the next tick.
        helper.runAfterDelay(2, () -> {
            int sword = recruit.getAttackInterval();
            helper.assertTrue(sword >= 12 && sword <= 13, "A sword should charge in about 13 ticks, got " + sword);
            helper.assertTrue(!recruit.isAttackCharged(), "Drawing a weapon should reset its charge");
            recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        });
        helper.runAfterDelay(5, () -> {
            int axe = recruit.getAttackInterval();
            helper.assertTrue(axe >= 20, "An axe should charge slower than a sword, got " + axe);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void fullRecruitDoesNotEatAndNobodyEatsMidFight(GameTestHelper helper) {
        RecruitEntity full = spawnHired(helper);
        full.getFoodData().setFoodLevel(20);
        full.setHealth(6.0F);
        full.getBackpack().setItem(0, new ItemStack(Items.BREAD, 4));

        RecruitEntity fighting = spawnForHire(helper, new BlockPos(1, 1, 1));
        fighting.hire(helper.makeMockPlayer());
        fighting.getFoodData().setFoodLevel(10);
        fighting.getBackpack().setItem(0, new ItemStack(Items.BREAD, 4));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
        zombie.setNoAi(true);
        zombie.setInvulnerable(true); // so the fight lasts the whole test
        fighting.setTarget(zombie);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(full.getBackpack().getItem(0).getCount() == 4, "A recruit with a full hunger bar shouldn't eat");
            helper.assertTrue(fighting.getBackpack().getItem(0).getCount() == 4, "A recruit shouldn't eat in the middle of a fight");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void unitTypeFollowsGear(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(recruit.getUnitType() == UnitType.INFANTRY, "A swordsman should be infantry");
            recruit.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        });
        helper.runAfterDelay(24, () -> {
            helper.assertTrue(recruit.getUnitType() == UnitType.SHIELDMEN, "A shield should make a shieldman");
            recruit.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        });
        helper.runAfterDelay(36, () -> {
            helper.assertTrue(recruit.getUnitType() == UnitType.BOWMEN, "A bow should make a bowman");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void defensiveWaitsAggressiveAttacks(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setStance(Stance.DEFENSIVE);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.setNoAi(true);
        // Target checks happen at random moments, so wait for one rather than a fixed time. Any zombie
        // counts: one from a test next door may be the nearest.
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(recruit.getTarget() == null, "A defensive recruit shouldn't start a fight");
                    recruit.setStance(Stance.AGGRESSIVE);
                })
                .thenWaitUntil(() -> helper.assertTrue(recruit.getTarget() instanceof Zombie,
                        "An aggressive recruit should go after a hostile mob"))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void bowmanKeepsBowAndBacksAway(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.getOrders().setAnchor(recruit.blockPosition());
        recruit.setMode(MovementMode.WANDER);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        recruit.getBackpack().setItem(0, new ItemStack(Items.ARROW, 16));
        recruit.getBackpack().setItem(1, new ItemStack(Items.IRON_SWORD));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 1, 3));
        zombie.setNoAi(true);
        recruit.setTarget(zombie);
        double start = recruit.distanceTo(zombie);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(recruit.getMainHandItem().is(Items.BOW), "A bowman should never swap to a sword");
            helper.assertTrue(recruit.distanceTo(zombie) > start + 0.5D,
                    "A bowman should back away from a close enemy, distance " + recruit.distanceTo(zombie));
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void swordsmanWithAShieldLandsAHit(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        recruit.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.setNoAi(true);
        recruit.setTarget(zombie);
        helper.succeedWhen(() -> {
            helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "The swordsman should land a hit");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void rankLadderGetsHarderAndScarcer(GameTestHelper helper) {
        for (Rank rank : Rank.values()) {
            Rank next = rank.next();
            if (next == null) continue;
            helper.assertTrue(next.meritRequired() > rank.meritRequired(), "Each rank should need more merit, " + next);
            helper.assertTrue(next.daysInServiceRequired() > rank.daysInServiceRequired(), "Each rank should need more service, " + next);
            helper.assertTrue(next.battlesRequired() >= rank.battlesRequired() && next.awardsRequired() >= rank.awardsRequired()
                    && next.dangerousKillsRequired() >= rank.dangerousKillsRequired() && next.leadDaysRequired() >= rank.leadDaysRequired(),
                    "The combat record needed only grows, " + next);
            if (rank.isLimited()) {
                helper.assertTrue(next.slots(100) <= rank.slots(100), "Higher ranks should have fewer places, " + next);
            }
        }
        helper.assertTrue(Rank.SERGEANT.slots(12) == 2, "An army of 12 has room for 2 sergeants");
        helper.assertTrue(Rank.COMMAND_SERGEANT_MAJOR.slots(49) == 0, "No CSM below an army of 50");
        helper.assertTrue(Rank.COMMAND_SERGEANT_MAJOR.slots(1000) == 1, "Only ever one CSM");
        helper.assertTrue(Rank.GENERAL.slots(10_000) == 1 && Rank.BRIGADIER_GENERAL.slots(149) == 0, "Generals are rare");
        helper.assertTrue(Rank.WARRANT_OFFICER_1.meritRequired() < Rank.SECOND_LIEUTENANT.meritRequired()
                && Rank.WARRANT_OFFICER_1.daysInServiceRequired() < Rank.SECOND_LIEUTENANT.daysInServiceRequired(),
                "A warrant comes before a commission, or no one would ever take one");
        // Seniority puts every enlisted rank below every warrant officer, and those below every officer.
        helper.assertTrue(Rank.WARRANT_OFFICER_1.outranks(Rank.COMMAND_SERGEANT_MAJOR), "WO1 outranks CSM");
        helper.assertTrue(Rank.SECOND_LIEUTENANT.outranks(Rank.CHIEF_WARRANT_OFFICER_5), "2LT outranks CW5");
        helper.assertTrue(Rank.GENERAL.outranks(Rank.LIEUTENANT_GENERAL) && Rank.BRIGADIER_GENERAL.outranks(Rank.COLONEL), "Generals on top");
        helper.succeed();
    }

    /** Backdates a soldier's hiring (and its current rank) by some days. */
    private static void serveDays(RecruitEntity recruit, int days) {
        long now = ServiceRecord.clock(recruit.level());
        recruit.getServiceRecord().onHired(now - days * ServiceRecord.DAY_TICKS);
        recruit.getServiceRecord().catchUpDays(now);
    }

    /**
     * Gives a soldier everything a rank asks for apart from training and a free place: time first (so
     * its form doesn't fade), then merit, level, battles, awards, dangerous kills and time leading.
     */
    private static void qualify(RecruitEntity soldier, Rank target) {
        serveDays(soldier, target.daysInServiceRequired() + 1);
        ServiceRecord record = soldier.getServiceRecord();
        record.addMerit(target.meritRequired() + PromotionRequirements.formRequired(target));
        soldier.setExperienceLevel(target.levelRequired());
        record.addTotal(Achievement.FOUGHT, target.battlesRequired());
        record.addTotal(Achievement.MOST_KILLS, target.awardsRequired());
        record.addTotal(Achievement.DANGEROUS_FOE, target.dangerousKillsRequired());
        record.addLeadTicks(target.leadDaysRequired() * ServiceRecord.DAY_TICKS);
    }

    /** Fills every skill slot of the soldier's rank with Infantry skills. */
    private static void train(RecruitEntity soldier) {
        Rank rank = soldier.getRank();
        Training training = Training.NONE.withPrimary(Specialty.INFANTRY, rank);
        for (Skill skill : Specialty.INFANTRY.skills()) {
            if (training.skillCount() < Training.slots(rank)) training = training.learn(skill, rank);
        }
        soldier.setTraining(training);
    }

    @GameTest(template = TEMPLATE)
    public static void boardNeedsMeritAndTimeToPromote(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        UUID owner = recruit.getOwnerUUID();
        recruit.getServiceRecord().addMerit(Rank.PRIVATE_E2.meritRequired());
        PromotionBoard.review(helper.getLevel().getServer(), owner);
        helper.assertTrue(recruit.getRank() == Rank.PRIVATE_E1, "A soldier hired today shouldn't be promoted yet");
        serveDays(recruit, 2);
        PromotionBoard.review(helper.getLevel().getServer(), owner);
        helper.assertTrue(recruit.getRank() == Rank.PRIVATE_E1, "Not without the level for it");
        float health = recruit.getMaxHealth();
        recruit.setExperienceLevel(Rank.PRIVATE_E2.levelRequired());
        PromotionBoard.review(helper.getLevel().getServer(), owner);
        helper.assertTrue(recruit.getRank() == Rank.PRIVATE_E1, "Not before its first battle");
        recruit.getServiceRecord().addTotal(Achievement.FOUGHT, 1.0F);
        PromotionBoard.review(helper.getLevel().getServer(), owner);
        helper.assertTrue(recruit.getRank() == Rank.PRIVATE_E2, "Merit, time served and a battle should make PV2, got " + recruit.getRank());
        helper.assertTrue(recruit.getMaxHealth() > health, "A promotion makes it tougher");
        PromotionBoard.review(helper.getLevel().getServer(), owner);
        helper.assertTrue(recruit.getRank() == Rank.PRIVATE_E2, "No second promotion without the merit and time in grade");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aBetterCareerTakesAFullRank(GameTestHelper helper) {
        floor(helper);
        Player commander = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            RecruitEntity soldier = spawnForHire(helper, new BlockPos(1 + i, 1, 2));
            soldier.hire(commander);
            army.add(soldier);
        }
        // An army of three has room for one specialist.
        RecruitEntity holder = army.get(0);
        RecruitEntity challenger = army.get(1);
        holder.setRank(Rank.SPECIALIST);
        serveDays(holder, 30);
        holder.getServiceRecord().addMerit(5);
        challenger.setRank(Rank.PRIVATE_FIRST_CLASS);
        qualify(challenger, Rank.SPECIALIST);
        train(challenger);

        PromotionBoard.review(helper.getLevel().getServer(), commander.getUUID());
        helper.assertTrue(challenger.getRank() == Rank.SPECIALIST, "The PFC who did more should take the SPC rank");
        helper.assertTrue(holder.getRank() == Rank.PRIVATE_FIRST_CLASS, "The outperformed SPC should step down");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void oneGoodBattleDoesNotBeatACareer(GameTestHelper helper) {
        floor(helper);
        Player commander = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            RecruitEntity soldier = spawnForHire(helper, new BlockPos(1 + i, 1, 2));
            soldier.hire(commander);
            army.add(soldier);
        }
        // Weeks of work, but nothing lately.
        RecruitEntity veteran = army.get(0);
        veteran.setRank(Rank.SPECIALIST);
        veteran.getServiceRecord().addMerit(3000);
        serveDays(veteran, 60);
        RecruitEntity newcomer = army.get(1);
        newcomer.setRank(Rank.PRIVATE_FIRST_CLASS);
        qualify(newcomer, Rank.SPECIALIST);
        train(newcomer);
        ServiceRecord record = newcomer.getServiceRecord();
        helper.assertTrue(record.form() > veteran.getServiceRecord().form() * 2.0F, "The newcomer did far more lately");

        PromotionBoard.review(helper.getLevel().getServer(), commander.getUUID());
        helper.assertTrue(veteran.getRank() == Rank.SPECIALIST && newcomer.getRank() == Rank.PRIVATE_FIRST_CLASS,
                "That's not enough to take a veteran's rank");
        // A bit more merit isn't either, but clearly more is.
        record.addMerit(veteran.getServiceRecord().merit() + 30 - record.merit());
        PromotionBoard.review(helper.getLevel().getServer(), commander.getUUID());
        helper.assertTrue(veteran.getRank() == Rank.SPECIALIST, "It has to be clearly more");
        record.addMerit(veteran.getServiceRecord().merit() / 9);
        PromotionBoard.review(helper.getLevel().getServer(), commander.getUUID());
        helper.assertTrue(newcomer.getRank() == Rank.SPECIALIST && veteran.getRank() == Rank.PRIVATE_FIRST_CLASS,
                "Once it has done more over its career, the rank is its own");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void achievementsAreWeighedAndCapped(GameTestHelper helper) {
        Map<Achievement, Float> battle = new EnumMap<>(Achievement.class);
        battle.put(Achievement.KILL, 3.0F);
        battle.put(Achievement.STRONG_FOE, 3.0F);
        int kills = Achievement.meritFor(battle);
        helper.assertTrue(kills == Math.round(3.0F * Achievement.KILL.weight() + 3.0F * Achievement.STRONG_FOE.weight()),
                "Merit should be points times weight, got " + kills);
        battle.put(Achievement.DAMAGE, 100000.0F);
        helper.assertTrue(Achievement.meritFor(battle) == kills + Achievement.DAMAGE.cap(), "Damage merit should stop at its cap");
        helper.assertTrue(Achievement.SHIELDED_COMMANDER.weight() > Achievement.KILL.weight(),
                "Shielding the commander should be worth more than a kill");
        helper.succeed();
    }

    /** Guards against a new achievement being added without its text or config entry. */
    @GameTest(template = TEMPLATE)
    public static void everyAchievementHasTextAndAConfigEntry(GameTestHelper helper) {
        String lang = langFile(helper);
        Set<String> ids = new HashSet<>();
        for (Achievement achievement : Achievement.values()) {
            helper.assertTrue(ids.add(achievement.id()), "Achievement ids must be unique: " + achievement.id());
            helper.assertTrue(lang.contains("\"" + achievement.translationKey() + "\""), "No name for " + achievement.id());
            if (achievement.kind() == Achievement.Kind.AWARD) {
                helper.assertTrue(achievement.rankedBy() != null, "Award " + achievement.id() + " must rank by something");
                helper.assertTrue(lang.contains("\"report.villagerarmy.award." + achievement.id() + "\""),
                        "No battle report line for " + achievement.id());
            }
        }
        for (String entry : Achievement.defaultWeights()) {
            helper.assertTrue(Achievement.isValidEntry(entry), "Default config entry should be valid: " + entry);
        }
        helper.assertTrue(!Achievement.isValidEntry("no_such_thing=2") && !Achievement.isValidEntry("kill=lots"),
                "Bad config entries should be refused");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void battleAwardsMeritToTheBest(GameTestHelper helper) {
        floor(helper);
        Player commander = helper.makeMockPlayer();
        RecruitEntity star = spawnForHire(helper, new BlockPos(1, 1, 1));
        RecruitEntity other = spawnForHire(helper, new BlockPos(1, 1, 3));
        star.hire(commander);
        other.hire(commander);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 2));
        zombie.setNoAi(true);
        zombie.hurt(helper.getLevel().damageSources().mobAttack(other), 2.0F);
        zombie.invulnerableTime = 0;
        zombie.hurt(helper.getLevel().damageSources().mobAttack(star), 15.0F);
        zombie.invulnerableTime = 0;
        zombie.hurt(helper.getLevel().damageSources().mobAttack(star), 50.0F);
        BattleTracker.finishAll(helper.getLevel().getServer());
        ServiceRecord best = star.getServiceRecord();
        helper.assertTrue(best.battles() == 1 && other.getServiceRecord().battles() == 1, "Both fought one battle");
        helper.assertTrue(best.total(Achievement.KILL) == 1.0F, "The star should have the kill");
        helper.assertTrue(best.total(Achievement.MOST_DAMAGE) == 1.0F, "The star should get the most damage award");
        helper.assertTrue(other.getServiceRecord().total(Achievement.MOST_DAMAGE) == 0.0F, "Only one soldier gets each award");
        helper.assertTrue(best.merit() > other.getServiceRecord().merit(), "The star should earn more merit");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "spawning")
    public static void villageSquadLeadersOutrankTheirSoldiers(GameTestHelper helper) {
        RandomSource random = RandomSource.create(42L);
        for (int i = 0; i < 500; i++) {
            helper.assertTrue(VillageRecruitSpawner.rollLeaderRank(random).isNco(), "Squad leaders should be NCOs");
            helper.assertTrue(VillageRecruitSpawner.rollSoldierRank(random).payGrade() <= 4, "Soldiers should be E-4 at most");
        }
        floor(helper);
        BlockPos spot = helper.absolutePos(new BlockPos(2, 1, 2));
        RecruitEntity first = VillageRecruitSpawner.spawnSquad(helper.getLevel(), spot, spot, 1);
        // Only recruits belonging to this village: the other spawning test runs right next door.
        List<RecruitEntity> spawned = helper.getLevel().getEntitiesOfClass(RecruitEntity.class, new AABB(spot).inflate(4.0D),
                r -> spot.equals(r.getOrders().anchor()));
        helper.assertTrue(spawned.size() == 1 && spawned.contains(first), "A village with room for one gets one, got " + spawned.size());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void villageSoldierDefendsVillagers(GameTestHelper helper) {
        floor(helper);
        RecruitEntity guard = spawnForHire(helper, new BlockPos(1, 1, 1));
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 3));
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(4, 1, 4));
        pig.setNoAi(true);
        villager.hurt(helper.getLevel().damageSources().mobAttack(pig), 1.0F);
        helper.succeedWhen(() -> helper.assertTrue(guard.getTarget() == pig,
                "A recruit for hire should go after whoever attacks a villager"));
    }
    // ---------------------------------------------------------------- movement, holes and orders

    @GameTest(template = TEMPLATE)
    public static void gradesRunFromSPlusToFMinus(GameTestHelper helper) {
        helper.assertTrue("S+".equals(RecruitStats.grade(RecruitStats.MAX_POTENTIAL)), "Full potential should be S+");
        helper.assertTrue("F-".equals(RecruitStats.grade(0)), "No potential should be F-");
        Set<String> seen = new HashSet<>();
        int last = -1;
        for (int p = RecruitStats.MAX_POTENTIAL; p >= 0; p--) {
            int index = RecruitStats.gradeIndex(p);
            helper.assertTrue(index >= last, "Grades should only go down as potential drops, at " + p);
            last = index;
            seen.add(RecruitStats.grade(p));
        }
        helper.assertTrue(seen.size() == 18, "All 18 grades from S+ to F- should be used, got " + seen);
        helper.succeed();
    }

    /** Guards against a chatter topic claiming more lines than the lang file has (or fewer). */
    @GameTest(template = TEMPLATE)
    public static void everyChatterTopicHasAllItsLines(GameTestHelper helper) {
        String lang = langFile(helper);
        for (RecruitChatter.Topic topic : RecruitChatter.Topic.values()) {
            // Lines said to a comrade are checked in everyRankHasItsOwnLines.
            if (topic.relations().length > 0) continue;
            for (int i = 1; i <= topic.variants(); i++) {
                helper.assertTrue(lang.contains("\"" + topic.key(i) + "\""), "Missing line " + topic.key(i));
            }
            helper.assertTrue(!lang.contains("\"" + topic.key(topic.variants() + 1) + "\""),
                    "More lines than the topic uses: " + topic.key(topic.variants() + 1));
        }
        helper.succeed();
    }

    static String langFile(GameTestHelper helper) {
        try (InputStream in = RecruitGameTests.class.getResourceAsStream("/assets/villagerarmy/lang/en_us.json")) {
            helper.assertTrue(in != null, "The lang file should be on the classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void inventoryStaysOpenFarAway(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        Player player = helper.makeMockPlayer();
        RecruitMenu menu = new RecruitMenu(0, player.getInventory(), recruit);
        player.setPos(recruit.getX() + 40.0D, recruit.getY(), recruit.getZ());
        helper.assertTrue(menu.stillValid(player), "The recruit screen should stay open with the recruit 40 blocks away");
        recruit.discard();
        helper.assertTrue(!menu.stillValid(player), "The screen should close once the recruit is gone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "movement")
    public static void areaAttackGoesForMobsInTheArea(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.holdAt(recruit.blockPosition(), 0.0F);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.setNoAi(true);
        recruit.getOrders().setAttackArea(helper.absolutePos(new BlockPos(4, 1, 4)), helper.getLevel().getGameTime() + 1200L);
        helper.succeedWhen(() -> helper.assertTrue(recruit.getTarget() == zombie, "The recruit should attack the mob in the area"));
    }

    @GameTest(template = TEMPLATE)
    public static void throwsJunkToMakeRoom(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        SimpleContainer pack = recruit.getBackpack();
        for (int i = 0; i < pack.getContainerSize(); i++) pack.setItem(i, new ItemStack(Items.ARROW, 64));
        pack.setItem(2, new ItemStack(Items.ROTTEN_FLESH, 5));
        helper.assertTrue(!pack.canAddItem(new ItemStack(Items.DIRT)), "The pack should start full");
        helper.assertTrue(recruit.tossJunk(), "There was junk to throw");
        helper.assertTrue(pack.canAddItem(new ItemStack(Items.DIRT)), "Throwing the rotten flesh should make room");
        helper.assertTrue(pack.countItem(Items.ARROW) == 64 * (pack.getContainerSize() - 1), "Only junk gets thrown away");
        helper.succeed();
    }

    /** Two stone platforms three high with a two-block gap; the post is on the far one. */
    @GameTest(template = TEMPLATE, batch = "movement", timeoutTicks = 200)
    public static void jumpsAcrossAGap(GameTestHelper helper) {
        floor(helper);
        for (int z = 0; z < 5; z++) {
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(new BlockPos(0, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(3, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(4, y, z), Blocks.STONE);
            }
        }
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(0, 4, 2));
        recruit.hire(helper.makeMockPlayer());
        BlockPos post = helper.absolutePos(new BlockPos(4, 4, 2));
        recruit.holdAt(post, 0.0F);
        double floorY = helper.absolutePos(new BlockPos(0, 4, 0)).getY();
        helper.onEachTick(() -> {
            if (recruit.getY() < floorY - 0.5D) helper.fail("The recruit fell into the gap instead of jumping it");
        });
        helper.succeedWhen(() -> helper.assertTrue(recruit.onGround() && recruit.position().distanceToSqr(Vec3.atBottomCenterOf(post)) < 1.5D,
                "The recruit should jump the gap and reach its post, at " + recruit.position()));
    }
    /** A zombie two blocks up on a pillar: in a player's reach, so a recruit holding position still hits it. */
    @GameTest(template = TEMPLATE)
    public static void hitsAMobOnALedgeAbove(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        recruit.holdAt(helper.absolutePos(new BlockPos(2, 1, 2)), 0.0F);
        helper.setBlock(new BlockPos(3, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 3, 2));
        zombie.setNoAi(true);
        recruit.setTarget(zombie);
        helper.assertTrue(RecruitMeleeAttackGoal.inSwingReach(recruit, zombie), "Two blocks up is in reach");
        helper.succeedWhen(() -> helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(),
                "The recruit should hit the zombie above it"));
    }

    @GameTest(template = TEMPLATE)
    public static void reachIsAPlayersReach(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 1, 4));
        zombie.setNoAi(true);
        zombie.setPos(recruit.getX(), recruit.getY() + 5.0D, recruit.getZ());
        helper.assertFalse(RecruitMeleeAttackGoal.inSwingReach(recruit, zombie), "Five blocks up is out of reach");
        zombie.setPos(recruit.getX() + 2.5D, recruit.getY(), recruit.getZ());
        helper.assertTrue(RecruitMeleeAttackGoal.inSwingReach(recruit, zombie), "Two and a half blocks away is in reach");
        zombie.setPos(recruit.getX() + 4.5D, recruit.getY(), recruit.getZ());
        helper.assertFalse(RecruitMeleeAttackGoal.inSwingReach(recruit, zombie), "Four and a half blocks away is out of reach");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void brokenWeaponIsReplacedOrReported(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        ItemStack worn = new ItemStack(Items.STONE_SWORD);
        worn.setDamageValue(worn.getMaxDamage() - 1);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, worn);
        recruit.getBackpack().setItem(3, new ItemStack(Items.IRON_SWORD));
        recruit.getMainHandItem().hurtAndBreak(5, recruit, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        helper.assertTrue(recruit.getMainHandItem().is(Items.IRON_SWORD), "The spare sword should be drawn");
        helper.assertTrue(recruit.getBackpack().getItem(3).isEmpty(), "The spare should leave the pack");
        helper.assertFalse(recruit.getWeaponCare().needsWeapon(), "Armed again, nothing to report");

        ItemStack last = recruit.getMainHandItem();
        last.setDamageValue(last.getMaxDamage() - 1);
        last.hurtAndBreak(5, recruit, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        helper.assertTrue(recruit.getMainHandItem().isEmpty(), "No spare left");
        helper.assertTrue(recruit.getWeaponCare().needsWeapon(), "It should ask for a weapon");
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
        helper.assertFalse(recruit.getWeaponCare().needsWeapon(), "Given one, it stops asking");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void weaponsAreRatedSensibly(GameTestHelper helper) {
        WeaponCare.Kind melee = WeaponCare.Kind.MELEE;
        double wood = WeaponCare.score(new ItemStack(Items.WOODEN_SWORD), melee);
        double iron = WeaponCare.score(new ItemStack(Items.IRON_SWORD), melee);
        double diamond = WeaponCare.score(new ItemStack(Items.DIAMOND_SWORD), melee);
        ItemStack sharp = new ItemStack(Items.IRON_SWORD);
        sharp.enchant(Enchantments.SHARPNESS, 3);
        helper.assertTrue(wood < iron && iron < diamond, "Better materials rate higher");
        helper.assertTrue(WeaponCare.score(sharp, melee) > iron, "Sharpness rates higher");
        ItemStack broken = new ItemStack(Items.DIAMOND_SWORD);
        broken.setDamageValue(broken.getMaxDamage() - 1);
        helper.assertTrue(WeaponCare.score(broken, melee) < diamond, "A worn-out weapon rates lower");
        helper.assertTrue(WeaponCare.score(new ItemStack(Items.DIAMOND_SWORD), WeaponCare.Kind.BOW) == 0.0D, "A bowman has no use for a sword");
        ItemStack power = new ItemStack(Items.BOW);
        power.enchant(Enchantments.POWER_ARROWS, 2);
        helper.assertTrue(WeaponCare.score(power, WeaponCare.Kind.BOW) > WeaponCare.score(new ItemStack(Items.BOW), WeaponCare.Kind.BOW), "Power rates higher");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void issuedWeaponsAreKept(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
        helper.assertFalse(recruit.getWeaponCare().isIssued(), "A weapon it came with is its own");
        new RecruitEquipmentContainer(recruit).setItem(4, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(recruit.getWeaponCare().isIssued(), "A weapon put in its hand by the commander is issued");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlyLootsChestsOutInTheWorld(GameTestHelper helper) {
        floor(helper);
        BlockPos rel = new BlockPos(3, 1, 3);
        helper.setBlock(rel, Blocks.CHEST);
        BlockPos pos = helper.absolutePos(rel);
        RandomizableContainerBlockEntity chest = (RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertFalse(RecruitLootChestGoal.mayLoot(helper.getLevel(), pos, chest), "An opened chest outside a structure is someone's storage");
        chest.setLootTable(new ResourceLocation(VillagerArmy.MODID, "test/none"), 0L);
        helper.assertTrue(RecruitLootChestGoal.mayLoot(helper.getLevel(), pos, chest), "An unopened loot chest is fair game");
        PlacedBlocks.get(helper.getLevel()).add(pos);
        helper.assertFalse(RecruitLootChestGoal.mayLoot(helper.getLevel(), pos, chest), "Never a chest the player placed");
        PlacedBlocks.get(helper.getLevel()).remove(pos);
        helper.succeed();
    }

    /** A three-block ladder up a stone pillar; the post is on top of the pillar. */
    @GameTest(template = TEMPLATE, batch = "movement", timeoutTicks = 300)
    public static void climbsALadder(GameTestHelper helper) {
        floor(helper);
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new BlockPos(2, y, 3), Blocks.STONE);
            helper.setBlock(new BlockPos(2, y, 2), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        }
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 0));
        recruit.hire(helper.makeMockPlayer());
        BlockPos post = helper.absolutePos(new BlockPos(2, 4, 3));
        recruit.holdAt(post, 0.0F);
        helper.succeedWhen(() -> helper.assertTrue(recruit.onGround() && recruit.position().distanceToSqr(Vec3.atBottomCenterOf(post)) < 1.0D,
                "The recruit should climb the ladder to its post, at " + recruit.position()));
    }

    @GameTest(template = TEMPLATE)
    public static void serviceCountsInGameDays(GameTestHelper helper) {
        ServiceRecord record = new ServiceRecord();
        long day = ServiceRecord.DAY_TICKS;
        record.onHired(3 * day + 13000L); // hired on day 3, at dusk
        helper.assertTrue(record.daysInService(3 * day + 23000L) == 0, "Same day: no days yet");
        helper.assertTrue(record.daysInService(4 * day + 1000L) == 1, "The next morning is one day");
        helper.assertTrue(record.daysInService(10 * day) == 7, "Day 10 is seven days");
        helper.assertTrue(record.daysInService(day) == 0, "Time set back never goes negative");

        ServiceRecord loaded = new ServiceRecord();
        loaded.load(record.save());
        helper.assertTrue(loaded.daysInService(10 * day) == 7, "Service time survives a save and load");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlyImportantLinesReachChat(GameTestHelper helper) {
        List<Component> heard = new ArrayList<>();
        Player commander = listeningPlayer(helper, heard);
        RecruitEntity soldier = new RecruitEntity(ModEntities.RECRUIT.get(), helper.getLevel()) {
            @Override
            public Player getOwner() {
                return commander;
            }
        };
        soldier.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5D, 1.0D, 1.5D)));
        soldier.hire(commander);
        for (Rank rank : List.of(Rank.PRIVATE_E1, Rank.SERGEANT, Rank.GENERAL)) {
            soldier.setRank(rank);
            heard.clear();
            soldier.say(Component.literal("Nice weather."));
            soldier.getChatter().shout(RecruitChatter.Topic.PATCHING, null);
            soldier.getChatter().sayNow(RecruitChatter.Topic.PROMOTED);
            helper.assertTrue(heard.isEmpty(), "Small talk stays in bubbles for a " + rank + ", got " + heard.size());
            soldier.getChatter().sayNow(RecruitChatter.Topic.STUCK);
            helper.assertTrue(heard.size() == 1, "Being stuck reaches the chat from a " + rank + ", got " + heard.size());
        }
        for (RecruitChatter.Topic topic : RecruitChatter.Topic.values()) {
            helper.assertTrue(!topic.goesToChat() || topic.important(), topic + " can't be in chat without being important");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void followMeCarriesFurther(GameTestHelper helper) {
        helper.assertTrue(OrderService.rangeOf(OrderType.FOLLOW) >= 192.0D, "Follow me reaches far");
        helper.assertTrue(OrderService.rangeOf(OrderType.FOLLOW) > OrderService.rangeOf(OrderType.HOLD), "Further than other orders");
        helper.succeed();
    }
    /** A player that remembers what it's told in chat. */
    private static Player listeningPlayer(GameTestHelper helper, List<Component> heard) {
        return listeningPlayer(helper, heard, new ArrayList<>());
    }

    /** One that also remembers what it's shown above the hotbar. */
    private static Player listeningPlayer(GameTestHelper helper, List<Component> heard, List<Component> shown) {
        return new Player(helper.getLevel(), helper.absolutePos(new BlockPos(0, 1, 0)), 0.0F,
                new GameProfile(UUID.randomUUID(), "listener")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public void sendSystemMessage(Component message) {
                heard.add(message);
            }

            @Override
            public void displayClientMessage(Component message, boolean aboveHotbar) {
                if (aboveHotbar) shown.add(message);
                else heard.add(message);
            }
        };
    }

    @GameTest(template = TEMPLATE)
    public static void rightClickAnswersAboveTheHotbar(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        List<Component> heard = new ArrayList<>();
        List<Component> shown = new ArrayList<>();
        recruit.cycleOrder(listeningPlayer(helper, heard, shown));
        helper.assertTrue(shown.size() == 1 && heard.isEmpty(), "The answer to an order shows above the hotbar, not in chat");
        helper.assertTrue(RecruitChatter.Topic.LOW_HEALTH.goesToChat() && RecruitChatter.Topic.NO_FOOD.goesToChat()
                && RecruitChatter.Topic.STUCK.goesToChat(), "Low health, no food and being stuck always reach chat");
        helper.assertFalse(RecruitChatter.Topic.IDLE.goesToChat(), "Idle chatter doesn't");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void commanderCantHurtOwnSoldiers(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnForHire(helper, new BlockPos(2, 1, 2));
        recruit.setNoAi(true);
        Player player = mockPlayerNear(helper, recruit);
        helper.assertTrue(recruit.hurt(helper.getLevel().damageSources().playerAttack(player), 2.0F), "A recruit for hire can be hit");
        recruit.setHealth(recruit.getMaxHealth());
        recruit.hire(player);
        helper.assertFalse(recruit.hurt(helper.getLevel().damageSources().playerAttack(player), 2.0F), "Your own soldier can't be");
        helper.assertTrue(recruit.getHealth() == recruit.getMaxHealth(), "No damage taken");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void soldiersNeverHurtEachOther(GameTestHelper helper) {
        floor(helper);
        RecruitEntity mine = spawnForHire(helper, new BlockPos(1, 1, 1));
        RecruitEntity theirs = spawnForHire(helper, new BlockPos(3, 1, 3));
        RecruitEntity forHire = spawnForHire(helper, new BlockPos(1, 1, 3));
        mine.hire(helper.makeMockPlayer());
        theirs.hire(helper.makeMockPlayer());
        for (RecruitEntity r : List.of(mine, theirs, forHire)) r.setNoAi(true);
        helper.assertFalse(theirs.hurt(helper.getLevel().damageSources().mobAttack(mine), 4.0F), "Different armies: still no hit");
        helper.assertFalse(forHire.hurt(helper.getLevel().damageSources().mobAttack(mine), 4.0F), "Hired on one for hire: no hit");
        helper.assertFalse(mine.canAttack(theirs) || mine.canAttack(forHire) || forHire.canAttack(mine), "Nobody targets another soldier");
        mine.setStance(Stance.RAID);
        helper.assertFalse(mine.canAttack(theirs), "Not even when raiding");
        helper.succeed();
    }

    /** A recruit holding a post goes for a zombie within range, then walks back once it's dead. */
    @GameTest(template = TEMPLATE, batch = "movement", timeoutTicks = 400)
    public static void holdingSoldierFightsThenReturns(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        BlockPos post = helper.absolutePos(new BlockPos(0, 1, 0));
        recruit.teleportTo(post.getX() + 0.5D, post.getY(), post.getZ() + 0.5D);
        recruit.holdAt(post, 0.0F);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.setNoAi(true);
        // Point it at this zombie: tests run side by side, and a neighbour's zombie may be nearer.
        recruit.setStance(Stance.DEFENSIVE);
        recruit.setTarget(zombie);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(),
                        "The recruit should leave its post to fight the zombie"))
                .thenExecute(zombie::discard)
                .thenWaitUntil(() -> helper.assertTrue(recruit.position().distanceToSqr(Vec3.atBottomCenterOf(post)) < 1.5D,
                        "It should walk back to its post, at " + recruit.position()))
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void picksUpOnlyGoodFoodAndArrows(GameTestHelper helper) {
        RecruitEntity recruit = spawnHired(helper);
        recruit.setNoAi(true);
        helper.assertTrue(recruit.wantsToPickUp(new ItemStack(Items.BREAD)), "Bread, yes");
        helper.assertTrue(recruit.wantsToPickUp(new ItemStack(Items.ARROW)), "Arrows, yes");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.ROTTEN_FLESH)), "Rotten flesh, no");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.SPIDER_EYE)), "Spider eyes, no");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.DIRT)), "Blocks, no");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.IRON_INGOT)), "Other loot, no");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void soldiersShareFood(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity rich = spawnForHire(helper, new BlockPos(1, 1, 2));
        RecruitEntity hungry = spawnForHire(helper, new BlockPos(3, 1, 2));
        for (RecruitEntity r : List.of(rich, hungry)) {
            r.hire(owner);
            r.setNoAi(true);
            for (int i = 0; i < RecruitEntity.BACKPACK_SIZE; i++) r.getBackpack().setItem(i, ItemStack.EMPTY);
        }
        rich.getBackpack().setItem(0, new ItemStack(Items.BREAD, 16));
        rich.getSupplies().checkNow();
        int given = hungry.getBackpack().countItem(Items.BREAD);
        helper.assertTrue(given > 0, "The hungry soldier should get some bread");
        helper.assertTrue(rich.getBackpack().countItem(Items.BREAD) + given == 16, "Nothing lost in the hand-over");
        helper.assertTrue(rich.getBackpack().countItem(Items.BREAD) >= 4, "The giver keeps enough for itself");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void soldiersPassArrowsToArchers(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity footman = spawnForHire(helper, new BlockPos(1, 1, 2));
        RecruitEntity archer = spawnForHire(helper, new BlockPos(3, 1, 2));
        for (RecruitEntity r : List.of(footman, archer)) {
            r.hire(owner);
            r.setNoAi(true);
            for (int i = 0; i < RecruitEntity.BACKPACK_SIZE; i++) r.getBackpack().setItem(i, ItemStack.EMPTY);
        }
        footman.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        archer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        footman.getBackpack().setItem(0, new ItemStack(Items.ARROW, 20));
        footman.getSupplies().checkNow();
        helper.assertTrue(archer.getBackpack().countItem(Items.ARROW) == 20, "The archer gets the arrows");
        helper.assertTrue(footman.getBackpack().countItem(Items.ARROW) == 0, "The footman hands them all over");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void quiversHandOutArrows(GameTestHelper helper) {
        ItemStackHandler quiver = new ItemStackHandler(3);
        quiver.setStackInSlot(0, new ItemStack(Items.ARROW, 5));
        quiver.setStackInSlot(1, new ItemStack(Items.SPECTRAL_ARROW, 2));
        helper.assertTrue(Quivers.arrows(quiver) == 7, "Counts every arrow");
        ItemStack shot = Quivers.takeArrow(quiver, false);
        helper.assertTrue(shot != null && shot.getCount() == 1 && Quivers.arrows(quiver) == 6, "A shot takes one arrow");
        Quivers.takeArrow(quiver, true);
        helper.assertTrue(Quivers.arrows(quiver) == 6, "An Infinity bow doesn't use plain arrows up");
        ItemStack rest = Quivers.store(quiver, new ItemStack(Items.ARROW, 70));
        helper.assertTrue(quiver.getStackInSlot(0).getCount() == 64, "Tops up the arrow stack first");
        helper.assertTrue(rest.isEmpty() && quiver.getStackInSlot(2).getCount() == 10, "The rest goes in an empty slot");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void everyConversationHasThreeLines(GameTestHelper helper) {
        String lang = langFile(helper);
        for (int n = 1; n <= RecruitChatter.CONVERSATIONS; n++) {
            for (int line = 1; line <= 3; line++) {
                String key = RecruitChatter.conversationKey(n, line);
                helper.assertTrue(lang.contains("\"" + key + "\""), "Missing line " + key);
            }
        }
        helper.assertFalse(lang.contains("\"" + RecruitChatter.conversationKey(RecruitChatter.CONVERSATIONS + 1, 1) + "\""),
                "More conversations than the chatter uses");
        helper.succeed();
    }

    /** Hired, standing still, with an empty pack and the given weapon and rank. */
    private static RecruitEntity soldier(GameTestHelper helper, Player owner, BlockPos pos, ItemStack weapon, Rank rank) {
        RecruitEntity recruit = spawnForHire(helper, pos);
        recruit.hire(owner);
        recruit.setNoAi(true);
        for (int i = 0; i < RecruitEntity.BACKPACK_SIZE; i++) recruit.getBackpack().setItem(i, ItemStack.EMPTY);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        recruit.setRank(rank);
        return recruit;
    }

    @GameTest(template = TEMPLATE)
    public static void formationPutsFightersInFrontByRank(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity archerPv1 = soldier(helper, owner, new BlockPos(1, 1, 1), new ItemStack(Items.CROSSBOW), Rank.PRIVATE_E1);
        RecruitEntity archerSgt = soldier(helper, owner, new BlockPos(3, 1, 1), new ItemStack(Items.BOW), Rank.SERGEANT);
        RecruitEntity footPv1 = soldier(helper, owner, new BlockPos(1, 1, 3), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity hurtPv1 = soldier(helper, owner, new BlockPos(2, 1, 3), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity footSgt = soldier(helper, owner, new BlockPos(3, 1, 3), new ItemStack(Items.STONE_SWORD), Rank.SERGEANT);
        hurtPv1.setHealth(4.0F);

        List<RecruitEntity> order = OrderService.frontLineOrder(List.of(archerPv1, hurtPv1, archerSgt, footPv1, footSgt));
        helper.assertTrue(order.equals(List.of(footSgt, footPv1, hurtPv1, archerSgt, archerPv1)),
                "Fighters by rank then health, then archers by rank");

        List<Vec3> local = Formation.SQUARE.localOffsets(9);
        List<Integer> slots = Formation.SQUARE.frontToBack(9);
        double front = local.stream().mapToDouble(v -> v.z).min().orElse(0.0D);
        helper.assertTrue(local.get(slots.get(0)).z == front, "The first soldier stands in the front rank");
        for (int i = 1; i < slots.size(); i++) {
            helper.assertTrue(local.get(slots.get(i)).z >= local.get(slots.get(i - 1)).z, "Slots run front to back");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void bestWeaponsGoUpTheChainOfCommand(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity private1 = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.DIAMOND_SWORD), Rank.PRIVATE_E1);
        RecruitEntity corporal = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.CORPORAL);
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.STONE_SWORD), Rank.SERGEANT);
        List<RecruitEntity> all = List.of(private1, corporal, sergeant);

        helper.assertTrue(WeaponShare.share(private1, List.of(corporal, sergeant)), "The Private hands the diamond sword up");
        helper.assertTrue(sergeant.getMainHandItem().is(Items.DIAMOND_SWORD), "The highest rank gets the best weapon");
        helper.assertTrue(private1.getMainHandItem().is(Items.STONE_SWORD), "The Private gets the Sergeant's in trade");
        for (int round = 0; round < 3; round++) {
            for (RecruitEntity r : all) WeaponShare.share(r, all.stream().filter(o -> o != r).toList());
        }
        helper.assertTrue(sergeant.getMainHandItem().is(Items.DIAMOND_SWORD), "Sergeant keeps the best");
        helper.assertTrue(corporal.getMainHandItem().is(Items.IRON_SWORD), "Corporal keeps the next best");
        helper.assertTrue(private1.getMainHandItem().is(Items.STONE_SWORD), "Private ends with the worst");

        // A weapon the commander handed out stays put.
        RecruitEntity issued = soldier(helper, owner, new BlockPos(2, 1, 3), new ItemStack(Items.WOODEN_SWORD), Rank.STAFF_SERGEANT);
        issued.getWeaponCare().onIssued(issued.getMainHandItem());
        WeaponShare.share(sergeant, List.of(issued));
        helper.assertTrue(issued.getMainHandItem().is(Items.WOODEN_SWORD), "An issued weapon is never traded");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void weaponsGoToTheRightKindOfSoldier(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity archer = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.BOW), Rank.PRIVATE_E1);
        RecruitEntity footman = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.WOODEN_SWORD), Rank.PRIVATE_E1);
        archer.getBackpack().setItem(0, new ItemStack(Items.IRON_SWORD));
        WeaponShare.share(archer, List.of(footman));
        helper.assertTrue(footman.getMainHandItem().is(Items.IRON_SWORD), "The archer's sword goes to the swordsman");
        helper.assertTrue(footman.getBackpack().countItem(Items.WOODEN_SWORD) == 1, "The old sword goes in the pack");
        helper.assertTrue(archer.getBackpack().countItem(Items.IRON_SWORD) == 0, "The archer no longer carries it");
        helper.assertTrue(archer.getMainHandItem().is(Items.BOW), "The archer keeps its bow");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void fullPackMakesRoomForABetterWeapon(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = soldier(helper, helper.makeMockPlayer(), new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        recruit.getBackpack().setItem(0, new ItemStack(Items.STONE_SWORD));
        for (int i = 1; i < RecruitEntity.BACKPACK_SIZE; i++) recruit.getBackpack().setItem(i, new ItemStack(Items.CLOCK));
        helper.assertTrue(recruit.wantsToPickUp(new ItemStack(Items.DIAMOND_SWORD)), "A better weapon is worth picking up");
        helper.assertTrue(recruit.stowWeapon(new ItemStack(Items.DIAMOND_SWORD)), "It goes in the pack");
        helper.assertTrue(recruit.getBackpack().getItem(0).is(Items.DIAMOND_SWORD), "It takes the weakest weapon's place");
        AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).inflate(4.0D);
        boolean dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                .anyMatch(item -> item.getItem().is(Items.STONE_SWORD));
        helper.assertTrue(dropped, "The weakest weapon is thrown out");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.WOODEN_SWORD)), "A worse weapon isn't worth the room");
        helper.assertFalse(recruit.wantsToPickUp(new ItemStack(Items.COBBLESTONE)), "Blocks still aren't picked up");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void quiverTopsUpFromThePack(GameTestHelper helper) {
        ItemStackHandler quiver = new ItemStackHandler(2);
        quiver.setStackInSlot(0, new ItemStack(Items.ARROW, 60));
        SimpleContainer pack = new SimpleContainer(4);
        pack.setItem(1, new ItemStack(Items.ARROW, 10));
        pack.setItem(2, new ItemStack(Items.BREAD, 3));
        helper.assertTrue(Quivers.refill(quiver, pack) == 10, "Every arrow fits");
        helper.assertTrue(pack.countItem(Items.ARROW) == 0 && Quivers.arrows(quiver) == 70, "The arrows moved to the quiver");
        helper.assertTrue(pack.countItem(Items.BREAD) == 3, "Nothing else moves");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void everyRankHasItsOwnLines(GameTestHelper helper) {
        String lang = langFile(helper);
        List<String> keys = new ArrayList<>();
        for (Rank.Tier from : Rank.Tier.values()) {
            for (Rank.Tier to : Rank.Tier.values()) {
                for (int n = 1; n <= RecruitChatter.RANK_TALKS; n++) {
                    for (int line = 1; line <= 3; line++) keys.add(RecruitChatter.rankTalkKey(from, to, n, line));
                }
            }
            for (int n = 1; n <= RecruitChatter.COMMANDER_LINES; n++) keys.add(RecruitChatter.commanderKey(from, n));
        }
        for (RecruitChatter.Topic topic : RecruitChatter.Topic.values()) {
            for (int n = 1; n <= topic.variants(); n++) {
                if (topic.relations().length == 0) keys.add(topic.key(n));
                for (RecruitChatter.Relation relation : topic.relations()) keys.add(topic.key(relation, n));
            }
        }
        for (Rank rank : Rank.values()) keys.add(rank.address().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "");
        for (String key : keys) helper.assertTrue(lang.contains("\"" + key + "\""), "Missing line " + key);
        helper.succeed();
    }
    /** Three soldiers, each with an empty pack and the given bread. */
    private static List<RecruitEntity> breadCarriers(GameTestHelper helper, Player owner, int... bread) {
        List<RecruitEntity> soldiers = new ArrayList<>();
        for (int i = 0; i < bread.length; i++) {
            RecruitEntity soldier = soldier(helper, owner, new BlockPos(1 + i, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
            if (bread[i] > 0) soldier.getBackpack().setItem(0, new ItemStack(Items.BREAD, bread[i]));
            soldiers.add(soldier);
        }
        return soldiers;
    }

    @GameTest(template = TEMPLATE)
    public static void foodEvensOutAcrossTheGroup(GameTestHelper helper) {
        floor(helper);
        List<RecruitEntity> group = breadCarriers(helper, helper.makeMockPlayer(), 30, 14, 4);
        for (int round = 0; round < 6; round++) {
            for (RecruitEntity soldier : group) soldier.getSupplies().checkNow();
        }
        int total = 0;
        int most = 0;
        int least = Integer.MAX_VALUE;
        for (RecruitEntity soldier : group) {
            int bread = soldier.getBackpack().countItem(Items.BREAD);
            total += bread;
            most = Math.max(most, bread);
            least = Math.min(least, bread);
        }
        helper.assertTrue(total == 48, "No bread lost or made, got " + total);
        helper.assertTrue(most - least < Config.FOOD_SHARE_MARGIN.get(), "Everyone ends within the margin, got "
                + least + " to " + most);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void foodIsNotSharedAfterEveryMeal(GameTestHelper helper) {
        floor(helper);
        int margin = Config.FOOD_SHARE_MARGIN.get();
        List<RecruitEntity> pair = breadCarriers(helper, helper.makeMockPlayer(), 20, 20 - margin + 1);
        RecruitEntity giver = pair.get(0);
        RecruitEntity taker = pair.get(1);
        giver.getSupplies().checkNow();
        helper.assertTrue(SupplyShare.meals(giver) == 20, "A small difference isn't worth a trade");

        setBread(taker, 20 - margin);
        giver.getSupplies().checkNow();
        helper.assertTrue(SupplyShare.meals(giver) == 20 - margin / 2 && SupplyShare.meals(taker) == 20 - margin + margin / 2,
                "A big one is, got " + SupplyShare.meals(giver) + " and " + SupplyShare.meals(taker));

        // They've just shared, so even a big difference waits now.
        setBread(giver, 40);
        setBread(taker, 5);
        giver.getSupplies().checkNow();
        helper.assertTrue(SupplyShare.meals(giver) == 40, "Not again so soon");
        // Unless someone has nothing at all.
        setBread(taker, 0);
        giver.getSupplies().checkNow();
        helper.assertTrue(SupplyShare.meals(taker) == 20, "No one goes hungry, got " + SupplyShare.meals(taker));
        helper.succeed();
    }

    private static void setBread(RecruitEntity soldier, int count) {
        soldier.getBackpack().clearContent();
        if (count > 0) soldier.getBackpack().setItem(0, new ItemStack(Items.BREAD, count));
    }

    @GameTest(template = TEMPLATE)
    public static void archersEvenOutPlainArrowsFirst(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity rich = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.CROSSBOW), Rank.PRIVATE_E1);
        RecruitEntity poor = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.BOW), Rank.PRIVATE_E1);
        rich.getBackpack().setItem(0, new ItemStack(Items.SPECTRAL_ARROW, 6));
        rich.getBackpack().setItem(1, new ItemStack(Items.ARROW, 30));
        for (int round = 0; round < 4; round++) {
            rich.getSupplies().checkNow();
            poor.getSupplies().checkNow();
        }
        int richCount = SupplyShare.arrows(rich);
        int poorCount = SupplyShare.arrows(poor);
        helper.assertTrue(richCount + poorCount == 36, "No arrows lost");
        helper.assertTrue(Math.abs(richCount - poorCount) <= SupplyShare.ARROW_MARGIN, "Archers end up about even, got "
                + richCount + " and " + poorCount);
        helper.assertTrue(poor.getBackpack().countItem(Items.SPECTRAL_ARROW) == 0, "Plain arrows are handed over first");

        ItemStackHandler quiver = new ItemStackHandler(3);
        quiver.setStackInSlot(0, new ItemStack(Items.SPECTRAL_ARROW, 4));
        quiver.setStackInSlot(2, new ItemStack(Items.ARROW, 10));
        Quivers.sort(quiver);
        helper.assertTrue(quiver.getStackInSlot(0).is(Items.ARROW), "Plain arrows sort to the front of the quiver");
        ItemStack shot = Quivers.takeArrow(quiver, false);
        helper.assertTrue(shot.is(Items.ARROW), "Plain arrows are shot first");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void wornCrossbowGoesToTheCrossbowmanWithFewest(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity footman = soldier(helper, owner, new BlockPos(2, 1, 1), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity stocked = soldier(helper, owner, new BlockPos(1, 1, 3), new ItemStack(Items.CROSSBOW), Rank.PRIVATE_E1);
        RecruitEntity bare = soldier(helper, owner, new BlockPos(3, 1, 3), new ItemStack(Items.CROSSBOW), Rank.PRIVATE_E1);
        stocked.getBackpack().setItem(0, new ItemStack(Items.CROSSBOW));
        ItemStack worn = new ItemStack(Items.CROSSBOW);
        worn.setDamageValue(worn.getMaxDamage() * 3 / 4);
        footman.getBackpack().setItem(0, worn);
        helper.assertTrue(WeaponShare.share(footman, List.of(stocked, bare)), "The footman hands the crossbow over");
        helper.assertTrue(footman.getBackpack().countItem(Items.CROSSBOW) == 0, "Even a worn crossbow goes");
        helper.assertTrue(WeaponShare.carried(bare, WeaponCare.Kind.CROSSBOW) == 2, "To the crossbowman carrying fewest");
        helper.assertTrue(WeaponShare.carried(stocked, WeaponCare.Kind.CROSSBOW) == 2, "Not to the one with a spare");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void enchantmentsCountBeforeWear(GameTestHelper helper) {
        ItemStack plain = new ItemStack(Items.IRON_SWORD);
        ItemStack sharpWorn = new ItemStack(Items.IRON_SWORD);
        sharpWorn.enchant(Enchantments.SHARPNESS, 3);
        sharpWorn.setDamageValue(sharpWorn.getMaxDamage() / 2);
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(worn.getMaxDamage() / 2);
        helper.assertTrue(WeaponShare.better(sharpWorn, plain, WeaponCare.Kind.MELEE), "Better enchantments win first");
        helper.assertTrue(WeaponShare.better(plain, worn, WeaponCare.Kind.MELEE), "Then more durability");
        helper.assertFalse(WeaponShare.better(worn, plain, WeaponCare.Kind.MELEE), "A worn copy isn't better");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlyArchersHaveAQuiverSlot(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity footman = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity archer = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.BOW), Rank.PRIVATE_E1);
        helper.assertFalse(footman.usesQuiver(), "A swordsman has no quiver slot");
        helper.assertTrue(archer.usesQuiver(), "A bowman does");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sergeantsCanBeCommissioned(GameTestHelper helper) {
        helper.assertTrue(Rank.COMMAND_SERGEANT_MAJOR.next() == null, "The enlisted ladder ends at CSM");
        helper.assertTrue(Rank.SECOND_LIEUTENANT.previous() == null, "The officer ladder starts at 2LT");
        helper.assertTrue(Rank.SECOND_LIEUTENANT.next() == Rank.FIRST_LIEUTENANT, "Officers climb their own ladder");
        helper.assertTrue(Rank.COLONEL.next() == Rank.BRIGADIER_GENERAL && Rank.GENERAL.next() == null, "General is the top");
        helper.assertTrue(Rank.WARRANT_OFFICER_1.previous() == null && Rank.WARRANT_OFFICER_1.demotion() == Rank.SERGEANT_FIRST_CLASS,
                "The bottom of the warrant ladder demotes to Sergeant First Class");
        helper.assertTrue(Rank.CHIEF_WARRANT_OFFICER_5.next() == null && Rank.CHIEF_WARRANT_OFFICER_2.payGradeLabel().equals("W-2"),
                "Warrant officers climb to W-5");
        helper.assertTrue(Rank.BRIGADIER_GENERAL.isGeneral() && !Rank.COLONEL.isGeneral(), "Brigadier General and up are generals");
        helper.assertTrue(Rank.SERGEANT.canBeCommissioned() && !Rank.CORPORAL.canBeCommissioned(),
                "Sergeants and up can be commissioned");
        helper.assertTrue(Rank.CAPTAIN.isOfficer() && Rank.CAPTAIN.isLeader() && Rank.CAPTAIN.payGradeLabel().equals("O-3"),
                "Captain is an O-3");
        helper.assertTrue(Rank.COMMAND_SERGEANT_MAJOR.displayNext() == Rank.SECOND_LIEUTENANT, "CSM can still go officer");

        floor(helper);
        Player owner = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            army.add(soldier(helper, owner, new BlockPos(i % 5, 1, i / 5), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1));
        }
        RecruitEntity sergeant = army.get(0);
        sergeant.setRank(Rank.SERGEANT);
        ArmyData data = ArmyData.get(helper.getLevel().getServer());
        long now = ServiceRecord.clock(helper.getLevel());
        helper.assertTrue(PromotionBoard.targetOf(sergeant, data, now, 1.0F) == Rank.STAFF_SERGEANT,
                "Without the record for it, the next step is Staff Sergeant");
        qualify(sergeant, Rank.SECOND_LIEUTENANT);
        train(sergeant);
        helper.assertTrue(PromotionBoard.targetOf(sergeant, data, now, 1.0F) == Rank.SECOND_LIEUTENANT,
                "A Sergeant with the record for it is up for a commission");
        float health = sergeant.getMaxHealth();
        PromotionBoard.review(helper.getLevel().getServer(), owner.getUUID());
        helper.assertTrue(sergeant.getRank() == Rank.SERGEANT, "A commission waits for the commander's approval");
        PromotionBoard.review(helper.getLevel().getServer(), owner.getUUID(), false);
        helper.assertTrue(sergeant.getRank() == Rank.SECOND_LIEUTENANT, "The board commissions them, got " + sergeant.getRank());
        helper.assertTrue(sergeant.getMaxHealth() > health, "Officers are tougher");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void groupsPickOutTheirSoldiers(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity footman = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity archer = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.BOW), Rank.PRIVATE_E1);
        helper.assertTrue(Selector.matches(footman, Selector.MELEE) && !Selector.matches(archer, Selector.MELEE), "Melee");
        helper.assertTrue(Selector.matches(archer, Selector.RANGED) && !Selector.matches(footman, Selector.RANGED), "Ranged");
        helper.assertTrue(Selector.matches(footman, Selector.ALL) && Selector.matches(archer, Selector.ALL), "Everyone");

        ArmyData data = ArmyData.get(helper.getLevel().getServer());
        UUID id = owner.getUUID();
        int scouts = data.createGroup(id, Selector.cleanName("  Scouts!! "));
        helper.assertTrue(scouts > 0 && "Scouts".equals(data.groups(id).get(scouts)), "Names are cleaned up");
        helper.assertTrue(data.createGroup(id, "scouts") < 0, "No two groups with the same name");
        archer.setCustomGroup(scouts);
        helper.assertTrue(Selector.matches(archer, Selector.custom(scouts)), "The archer is a scout");
        helper.assertFalse(Selector.matches(footman, Selector.custom(scouts)), "The footman isn't");
        Integer byName = Selector.byName("scouts", data, id);
        helper.assertTrue(byName != null && byName == Selector.custom(scouts), "Groups can be named in commands");
        helper.assertTrue(Selector.byName("melee", data, id) == Selector.MELEE, "So can melee");
        helper.assertTrue(data.renameGroup(id, scouts, "Rangers") && data.groupByName(id, "rangers") == scouts, "Renamed");
        helper.assertTrue(data.deleteGroup(id, scouts) && data.groups(id).isEmpty(), "Deleted");
        helper.assertFalse(Selector.isValid(Selector.custom(scouts)) && data.groups(id).containsKey(scouts), "Gone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void narrowSpotsGoSingleFile(GameTestHelper helper) {
        floor(helper);
        // A corridor one block wide running along x, walled on both sides.
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y <= 2; y++) {
                helper.setBlock(new BlockPos(x, y, 1), Blocks.STONE);
                helper.setBlock(new BlockPos(x, y, 3), Blocks.STONE);
            }
        }
        BlockPos inside = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.assertTrue(FileDiscipline.isNarrow(helper.getLevel(), inside, Direction.Axis.X), "The corridor is narrow");
        helper.assertFalse(FileDiscipline.isNarrow(helper.getLevel(), inside, Direction.Axis.Z), "Across it isn't");
        helper.setBlock(new BlockPos(2, 1, 3), Blocks.AIR);
        helper.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
        helper.assertFalse(FileDiscipline.isNarrow(helper.getLevel(), inside, Direction.Axis.X), "A gap beside it makes room");

        Player owner = helper.makeMockPlayer();
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(0, 1, 0), new ItemStack(Items.BOW), Rank.SERGEANT);
        RecruitEntity footman = soldier(helper, owner, new BlockPos(1, 1, 0), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity archerSpc = soldier(helper, owner, new BlockPos(2, 1, 0), new ItemStack(Items.BOW), Rank.SPECIALIST);
        RecruitEntity archerPv1 = soldier(helper, owner, new BlockPos(3, 1, 0), new ItemStack(Items.BOW), Rank.PRIVATE_E1);
        helper.assertTrue(FileDiscipline.comesFirst(sergeant, footman, sergeant), "Whoever is in charge goes first");
        helper.assertTrue(FileDiscipline.comesFirst(footman, archerSpc, sergeant), "Melee before ranged");
        helper.assertTrue(FileDiscipline.comesFirst(archerSpc, archerPv1, sergeant), "Then ranged by rank");
        archerPv1.setRank(Rank.SPECIALIST);
        archerPv1.setExperienceLevel(5);
        helper.assertTrue(FileDiscipline.comesFirst(archerPv1, archerSpc, sergeant), "And by level within a rank");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void fightsWithoutTheCommanderAreReported(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.SERGEANT);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 2));
        zombie.hurt(helper.getLevel().damageSources().mobAttack(soldier), 100.0F);
        helper.assertTrue(zombie.isDeadOrDying(), "The zombie goes down");
        BattleTracker.finishAll(helper.getLevel().getServer());
        helper.assertTrue(AwayReport.hasReport(helper.getLevel().getServer(), owner.getUUID()), "The fight is saved for the commander's return");

        // It's still there after the world is closed and opened again.
        CompoundTag saved = ArmyData.get(helper.getLevel().getServer()).save(new CompoundTag());
        CompoundTag report = report(saved, owner);
        helper.assertTrue(report != null && report.equals(report(ArmyData.load(saved).save(new CompoundTag()), owner)),
                "Saved with the world, and read back the same");
        helper.assertTrue( report.getInt("Kills") == 1 && report.getCompound("Kinds").getInt("minecraft:zombie") == 1
                && report.getList("Scores", Tag.TAG_COMPOUND).getCompound(0).getUUID("Recruit").equals(soldier.getUUID()),
                "With who did what: " + report);
        AwayReport.clear(helper.getLevel().getServer(), owner.getUUID());
        helper.assertFalse(AwayReport.hasReport(helper.getLevel().getServer(), owner.getUUID()), "Told once");
        helper.succeed();
    }

    /** One commander's waiting report in the saved army data, or null. */
    private static CompoundTag report(CompoundTag saved, Player owner) {
        for (Tag entry : saved.getList("AwayReports", Tag.TAG_COMPOUND)) {
            if (((CompoundTag) entry).getUUID("Player").equals(owner.getUUID())) return (CompoundTag) entry;
        }
        return null;
    }

    @GameTest(template = TEMPLATE)
    public static void everyRankLeadsArrivesAndReports(GameTestHelper helper) {
        String lang = langFile(helper);
        List<String> keys = new ArrayList<>();
        for (Rank rank : Rank.values()) {
            keys.add("rank.villagerarmy." + rank.name().toLowerCase(java.util.Locale.ROOT));
            for (int n = 1; n <= RecruitChatter.ARRIVALS; n++) keys.add(RecruitChatter.arrivalKey(rank, n));
            // A Private E-1 never outranks anyone, so it never leads.
            if (rank == Rank.PRIVATE_E1) continue;
            for (int n = 1; n <= RecruitChatter.LEADERSHIP; n++) {
                keys.add(RecruitChatter.leadKey(rank, n));
                keys.add(RecruitChatter.leadKey(rank, n) + ".reply");
            }
        }
        for (RecruitChatter.Relation relation : RecruitChatter.Relation.values()) {
            for (int n = 1; n <= RecruitChatter.ARRIVAL_REPLIES; n++) keys.add(RecruitChatter.arrivalReplyKey(relation, n));
        }
        String r = "chatter.villagerarmy.report.";
        for (Rank.Tier tier : Rank.Tier.values()) {
            String t = tier.name().toLowerCase(java.util.Locale.ROOT);
            for (int n = 1; n <= RecruitChatter.GROUP_CALLS; n++) keys.add(RecruitChatter.groupCallKey(tier, n));
            for (int n = 1; n <= AwayReport.INTROS; n++) keys.add(r + "intro." + t + "." + n);
            for (int n = 1; n <= AwayReport.SELF_BRAGS; n++) keys.add(r + "self_brag." + t + "." + n);
            for (int n = 1; n <= AwayReport.BRAGS; n++) {
                keys.add(r + "brag.kills." + t + "." + n);
                keys.add(r + "brag.damage." + t + "." + n);
            }
        }
        for (int n = 1; n <= RecruitChatter.GROUP_CALL_REPLIES; n++) keys.add("chatter.villagerarmy.group_called_reply." + n);
        Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        counts.put("kinds", AwayReport.KINDS);
        counts.put("most_kills", AwayReport.MOST_KILLS);
        counts.put("most_damage", AwayReport.MOST_DAMAGE);
        counts.put("both", AwayReport.BOTH);
        counts.put("most_crits", AwayReport.MOST_CRITS);
        counts.put("most_blocks", AwayReport.MOST_BLOCKS);
        counts.put("fallen", AwayReport.FALLEN);
        counts.put("no_losses", AwayReport.NO_LOSSES);
        counts.put("self_brag_reply.up", AwayReport.SELF_BRAG_REPLIES);
        counts.put("self_brag_reply.peer", AwayReport.SELF_BRAG_REPLIES);
        counts.put("brag_reply.peer", AwayReport.BRAG_REPLIES);
        counts.put("brag_reply.down", AwayReport.BRAG_REPLIES);
        counts.put("tease", AwayReport.TEASES);
        counts.forEach((key, count) -> {
            for (int n = 1; n <= count; n++) keys.add(r + key + "." + n);
        });
        for (String key : keys) helper.assertTrue(lang.contains("\"" + key + "\""), "Missing line " + key);
        helper.succeed();
    }
    private static ItemStack worn(net.minecraft.world.item.Item item, int percentLeft) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() * (100 - percentLeft) / 100);
        return stack;
    }

    @GameTest(template = TEMPLATE)
    public static void armorTricklesDownTheRanks(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity private1 = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity corporal = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.CORPORAL);
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.SERGEANT);
        List<RecruitEntity> all = List.of(private1, corporal, sergeant);
        private1.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        corporal.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        sergeant.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        private1.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        private1.getBackpack().setItem(0, new ItemStack(Items.GOLDEN_BOOTS));
        sergeant.getBackpack().setItem(0, new ItemStack(Items.DIAMOND_BOOTS));
        for (int round = 0; round < 8; round++) {
            for (RecruitEntity r : all) ArmorShare.share(r, all.stream().filter(o -> o != r).toList());
        }
        helper.assertTrue(sergeant.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "Sergeant wears the best chestplate");
        helper.assertTrue(corporal.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "Corporal the next best");
        helper.assertTrue(private1.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE), "Private the worst");
        helper.assertTrue(sergeant.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "The only helmet goes to the top");
        helper.assertTrue(sergeant.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS), "A spare is put on");
        helper.assertTrue(corporal.getItemBySlot(EquipmentSlot.FEET).is(Items.GOLDEN_BOOTS), "And the other goes to the next rank");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armorIsRatedByProtectionThenWear(GameTestHelper helper) {
        ItemStack protectedIron = new ItemStack(Items.IRON_CHESTPLATE);
        protectedIron.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        helper.assertTrue(ArmorShare.better(protectedIron, new ItemStack(Items.DIAMOND_CHESTPLATE), EquipmentSlot.CHEST),
                "Protection IV iron beats plain diamond");
        helper.assertTrue(ArmorShare.better(new ItemStack(Items.IRON_HELMET), worn(Items.IRON_HELMET, 30), EquipmentSlot.HEAD),
                "Then durability decides");
        helper.assertTrue(ArmorShare.better(new ItemStack(Items.LEATHER_BOOTS), ItemStack.EMPTY, EquipmentSlot.FEET), "Anything beats nothing");
        helper.assertFalse(ArmorShare.better(new ItemStack(Items.IRON_HELMET), ItemStack.EMPTY, EquipmentSlot.FEET), "Only in its own slot");
        ItemStack cursed = new ItemStack(Items.DIAMOND_HELMET);
        cursed.enchant(Enchantments.BINDING_CURSE, 1);
        helper.assertFalse(ArmorShare.better(cursed, ItemStack.EMPTY, EquipmentSlot.HEAD), "Cursed armor is never passed around");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armorTheCommanderPutOnStays(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity private1 = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(3, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.SERGEANT);
        new RecruitEquipmentContainer(private1).setItem(1, new ItemStack(Items.DIAMOND_CHESTPLATE));
        helper.assertTrue(private1.isArmorIssued(EquipmentSlot.CHEST), "The commander's armor is marked");
        ArmorShare.share(private1, List.of(sergeant));
        ArmorShare.share(sergeant, List.of(private1));
        helper.assertTrue(private1.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "It stays on the Private");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void gearWithNoRoomGoesToTheCommanderThenTheGround(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        owner.setPos(soldier.getX() + 1.0D, soldier.getY(), soldier.getZ());
        helper.assertTrue(soldier.handOffTo(new ItemStack(Items.IRON_LEGGINGS), owner), "The commander takes it");
        helper.assertTrue(owner.getInventory().countItem(Items.IRON_LEGGINGS) == 1, "It's in the commander's inventory");
        for (int i = 0; i < owner.getInventory().items.size(); i++) owner.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        helper.assertFalse(soldier.handOffTo(new ItemStack(Items.GOLDEN_HELMET), owner), "A full inventory can't take it");
        AABB area = new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).inflate(4.0D);
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                item -> item.getItem().is(Items.GOLDEN_HELMET));
        helper.assertTrue(dropped.size() == 1, "So it's thrown on the ground");
        helper.assertTrue(dropped.get(0).getPersistentData().getBoolean(RecruitEntity.DISCARDED), "Marked so no soldier picks it up");

        // A full pack hands over armor it takes off.
        for (int i = 0; i < RecruitEntity.BACKPACK_SIZE; i++) soldier.getBackpack().setItem(i, new ItemStack(Items.CLOCK));
        soldier.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        ArmorShare.wear(soldier, new ItemStack(Items.IRON_BOOTS));
        helper.assertTrue(soldier.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS), "Wears the new boots");
        boolean oldBootsOut = !helper.getLevel().getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.LEATHER_BOOTS)).isEmpty();
        helper.assertTrue(oldBootsOut, "The old boots go (to the commander if near, else the ground)");
        helper.succeed();
    }

    // ---------------------------------------------------------------- specialties and skills

    @GameTest(template = TEMPLATE)
    public static void trainingFollowsTheRules(GameTestHelper helper) {
        Training none = Training.NONE;
        helper.assertTrue(Training.slots(Rank.PRIVATE_E1) == 0 && Training.slots(Rank.PRIVATE_FIRST_CLASS) == 1
                && Training.slots(Rank.SERGEANT) == 2 && Training.slots(Rank.CHIEF_WARRANT_OFFICER_3) == 3
                && Training.slots(Rank.CAPTAIN) == 2, "Slots come with rank");
        helper.assertTrue(none.whyNotLearn(Skill.CLEAVE, Rank.SERGEANT) == Training.Refusal.NO_SPECIALTY, "A specialty comes first");

        Training infantry = none.withPrimary(Specialty.INFANTRY, Rank.PRIVATE_FIRST_CLASS);
        helper.assertTrue(infantry.primary() == Specialty.INFANTRY, "Picks a specialty");
        Training one = infantry.learn(Skill.CLEAVE, Rank.PRIVATE_FIRST_CLASS);
        helper.assertTrue(one.has(Skill.CLEAVE) && one.skillCount() == 1, "Learns a skill");
        helper.assertTrue(one.whyNotLearn(Skill.CHARGE, Rank.PRIVATE_FIRST_CLASS) == Training.Refusal.NO_SLOT, "A PFC holds one");
        helper.assertTrue(one.whyNotLearn(Skill.HEADSHOT, Rank.SPECIALIST) == Training.Refusal.WRONG_SPECIALTY,
                "Skills come from its own specialties");
        helper.assertTrue(one.whyNotSecond(Specialty.MEDIC, Rank.PRIVATE_FIRST_CLASS) == Training.Refusal.RANK_TOO_LOW,
                "A second specialty waits for Specialist");

        Training two = one.withSecond(Specialty.MEDIC, Rank.SPECIALIST).learn(Skill.TRIAGE, Rank.SPECIALIST);
        helper.assertTrue(two.has(Skill.TRIAGE) && two.second() == Specialty.MEDIC, "One skill from the second specialty");
        Training nco = two.forget(Skill.CLEAVE);
        helper.assertTrue(nco.whyNotLearn(Skill.FIELD_DRESSING, Rank.SERGEANT) == Training.Refusal.SECOND_FULL,
                "Only one from the second specialty");
        helper.assertTrue(new Training(two.packed()).equals(two), "Packs into one number and back");

        Training trimmed = two.fitTo(Rank.PRIVATE_FIRST_CLASS);
        helper.assertTrue(trimmed.has(Skill.CLEAVE) && !trimmed.has(Skill.TRIAGE) && trimmed.second() == null,
                "A demotion drops the second specialty first");
        Training swapped = two.withPrimary(Specialty.MEDIC, Rank.SPECIALIST);
        helper.assertTrue(swapped.primary() == Specialty.MEDIC && swapped.second() == null && swapped.has(Skill.TRIAGE)
                && !swapped.has(Skill.CLEAVE), "Changing specialty forgets the old one's skills");
        helper.assertTrue(two.whyNotPrimary(Specialty.SCOUT, Rank.WARRANT_OFFICER_1) == Training.Refusal.WARRANT_LOCKED,
                "A warrant officer keeps its specialty");
        helper.assertTrue(Training.power(Rank.CHIEF_WARRANT_OFFICER_5) > Training.power(Rank.WARRANT_OFFICER_1)
                && Training.power(Rank.GENERAL) == 1.0F, "Warrant officers have stronger skills");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void trainingIsSavedAndTrimmedOnDemotion(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.SPECIALIST);
        soldier.setTraining(Training.NONE.withPrimary(Specialty.SCOUT, Rank.SPECIALIST)
                .learn(Skill.KEEN_EYES, Rank.SPECIALIST).learn(Skill.PATHFINDER, Rank.SPECIALIST));
        CompoundTag tag = new CompoundTag();
        soldier.addAdditionalSaveData(tag);
        RecruitEntity copy = spawnForHire(helper, new BlockPos(1, 1, 1));
        copy.readAdditionalSaveData(tag);
        helper.assertTrue(copy.getTraining().equals(soldier.getTraining()), "Training survives a save and load");
        soldier.setRank(Rank.PRIVATE_FIRST_CLASS);
        helper.assertTrue(soldier.getTraining().skillCount() == 1, "A PFC keeps one skill");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void skillsChangeTheNumbers(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity a = soldier(helper, owner, new BlockPos(1, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.SERGEANT);
        RecruitEntity b = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        a.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        b.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        a.setTraining(Training.NONE.withPrimary(Specialty.INFANTRY, Rank.SERGEANT)
                .learn(Skill.SHIELD_WALL, Rank.SERGEANT).learn(Skill.CHARGE, Rank.SERGEANT));
        float wall = a.getSkills().incomingMultiplier(helper.getLevel().damageSources().generic());
        helper.assertTrue(Math.abs(wall - 0.8F) < 0.001F, "Shield Wall with a shield beside it takes 20% less, got " + wall);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        helper.assertTrue(a.getSkills().meleeMultiplier(zombie) > 1.4F, "Charge: the first hit on an enemy is stronger");
        helper.assertTrue(a.getSkills().meleeMultiplier(zombie) == 1.0F, "...but only the first");

        b.setTraining(Training.NONE.withPrimary(Specialty.MARKSMAN, Rank.SERGEANT).learn(Skill.LONG_SHOT, Rank.SERGEANT));
        helper.assertTrue(b.getSkills().arrowVelocity() > 1.2F && b.getSkills().spreadFactor() < 0.7F, "Long Shot");

        // A medic patches up the most hurt comrade.
        b.setTraining(Training.NONE.withPrimary(Specialty.MEDIC, Rank.SERGEANT).learn(Skill.FIELD_DRESSING, Rank.SERGEANT));
        a.setHealth(5.0F);
        for (int i = 0; i < 3; i++) b.getSkills().tickSecond();
        helper.assertTrue(a.getHealth() > 5.0F, "Field Dressing heals a comrade");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void trainedSergeantCanBeAppointedWarrantOfficer(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            army.add(soldier(helper, owner, new BlockPos(i % 5, 1, i / 5), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1));
        }
        RecruitEntity sergeant = army.get(0);
        sergeant.setRank(Rank.SERGEANT);
        qualify(sergeant, Rank.WARRANT_OFFICER_1);
        ArmyData data = ArmyData.get(helper.getLevel().getServer());
        long now = ServiceRecord.clock(helper.getLevel());
        helper.assertTrue(PromotionBoard.targetOf(sergeant, data, now, 1.0F) == Rank.STAFF_SERGEANT,
                "Without the skills, no warrant");
        sergeant.setTraining(Training.NONE.withPrimary(Specialty.ENGINEER, Rank.SERGEANT)
                .learn(Skill.SAPPER, Rank.SERGEANT).learn(Skill.ARMORER, Rank.SERGEANT));
        helper.assertTrue(PromotionBoard.targetOf(sergeant, data, now, 1.0F) == Rank.WARRANT_OFFICER_1,
                "Two skills in its specialty open the warrant");
        PromotionBoard.review(helper.getLevel().getServer(), owner.getUUID(), false);
        helper.assertTrue(sergeant.getRank() == Rank.WARRANT_OFFICER_1, "Appointed, got " + sergeant.getRank());
        helper.assertTrue(sergeant.getTraining().has(Skill.ARMORER), "Keeps its skills");
        helper.succeed();
    }

    // ---------------------------------------------------------------- chain of command

    @GameTest(template = TEMPLATE)
    public static void unitsFormByRank(GameTestHelper helper) {
        ArmyGathering.reset();
        floor(helper);
        Player owner = helper.makeMockPlayer();
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        RecruitEntity lieutenant = soldier(helper, owner, new BlockPos(2, 1, 2), sword.copy(), Rank.SECOND_LIEUTENANT);
        RecruitEntity platoonSergeant = soldier(helper, owner, new BlockPos(2, 1, 3), sword.copy(), Rank.SERGEANT_FIRST_CLASS);
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(1, 1, 2), sword.copy(), Rank.SERGEANT);
        RecruitEntity corporal = soldier(helper, owner, new BlockPos(1, 1, 1), sword.copy(), Rank.CORPORAL);
        RecruitEntity warrant = soldier(helper, owner, new BlockPos(3, 1, 3), sword.copy(), Rank.WARRANT_OFFICER_1);
        List<RecruitEntity> privates = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            privates.add(soldier(helper, owner, new BlockPos(i, 1, 0), sword.copy(), Rank.PRIVATE_E2));
        }
        List<RecruitEntity> all = new ArrayList<>(List.of(lieutenant, platoonSergeant, sergeant, corporal, warrant));
        all.addAll(privates);
        ChainOfCommand.recompute(owner.getUUID(), all);

        helper.assertTrue(ChainOfCommand.leaderOf(corporal) == sergeant, "The fire team is in the squad");
        helper.assertTrue(ChainOfCommand.leaderOf(sergeant) == lieutenant, "The squad is in the platoon");
        helper.assertTrue(ChainOfCommand.leaderOf(platoonSergeant) == lieutenant
                && ChainOfCommand.nodeOf(platoonSergeant).role() == ChainOfCommand.Role.STAFF, "The SFC is platoon sergeant");
        helper.assertTrue(ChainOfCommand.leaderOf(warrant) == lieutenant, "The warrant officer is on the senior leader's staff");
        long withCorporal = privates.stream().filter(p -> ChainOfCommand.leaderOf(p) == corporal).count();
        long withSergeant = privates.stream().filter(p -> ChainOfCommand.leaderOf(p) == sergeant).count();
        helper.assertTrue(withCorporal == 3 && withSergeant == 2, "Three in the fire team, the rest in the squad: "
                + withCorporal + "/" + withSergeant);
        helper.assertTrue(ChainOfCommand.nodeOf(lieutenant).size() == all.size(), "The platoon is everyone");
        helper.assertTrue(ChainOfCommand.subtree(sergeant).size() == 7, "The squad: SGT, CPL and five");
        helper.assertTrue(lieutenant.getUnitInfo().startsWith("L|"), "The leader's screen knows it leads");
        helper.assertTrue(privates.get(0).getUnitInfo().startsWith("M|"), "A member's screen knows its unit");

        // Orders pass down the chain.
        List<RecruitEntity> reached = ChainOfCommand.relay(owner, List.of(lieutenant));
        helper.assertTrue(reached.size() == all.size(), "The lieutenant's word reaches the whole platoon, got " + reached.size());
        List<RecruitEntity> squad = ChainOfCommand.relay(owner, List.of(corporal));
        helper.assertTrue(squad.size() == 4, "A corporal only passes it to its team, got " + squad.size());
        helper.assertTrue(Selector.isValid(Selector.LEADER_UNIT) && !Selector.matches(corporal, Selector.LEADER_UNIT),
                "A leader's unit is chosen by the leader, not matched");

        // A leader falls: the next in line takes over and says so.
        lieutenant.kill();
        helper.assertTrue(platoonSergeant.getChatter().isBusy(), "The platoon sergeant takes command");
        helper.assertTrue(ChainOfCommand.nodeOf(lieutenant) == null, "The units are worked out again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ranksStrengthenTheirSoldiers(GameTestHelper helper) {
        ArmyGathering.reset();
        floor(helper);
        Player owner = helper.makeMockPlayer();
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        RecruitEntity general = soldier(helper, owner, new BlockPos(4, 1, 4), sword.copy(), Rank.GENERAL);
        RecruitEntity corporal = soldier(helper, owner, new BlockPos(2, 1, 2), sword.copy(), Rank.CORPORAL);
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 3), sword.copy(), Rank.PRIVATE_E1);
        ChainOfCommand.recompute(owner.getUUID(), List.of(general, corporal, soldier));
        helper.assertTrue(ChainOfCommand.generalGrade(owner.getUUID()) == 4, "A four-star General");
        float dealt = RankAbilities.damageDealt(soldier);
        helper.assertTrue(Math.abs(dealt - 1.17F) < 0.001F, "12% from the General and 5% from the Corporal, got " + dealt);
        helper.assertTrue(RankAbilities.damageTaken(soldier) < 0.9F, "The General's army takes less damage");
        helper.assertTrue(RankAbilities.attackAreaRadius(List.of(general), 6.0D) == 12.0D, "A Major or above widens an area attack");
        helper.assertTrue(RankAbilities.defendsVillagers(general), "Senior officers defend villagers");
        helper.assertTrue(RankAbilities.meritShare(owner.getUUID(), Rank.SERGEANT) == 1.0F, "No CSM, no discount");

        // A Staff Sergeant rallies its soldiers when one is badly hurt in a fight, and they join its fight.
        RecruitEntity sergeant = soldier(helper, owner, new BlockPos(3, 1, 2), sword.copy(), Rank.STAFF_SERGEANT);
        ChainOfCommand.recompute(owner.getUUID(), List.of(general, sergeant, corporal, soldier));
        corporal.holdAt(corporal.blockPosition(), 0.0F);
        soldier.holdAt(soldier.blockPosition(), 0.0F);
        soldier.setHealth(2.0F);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(0, 1, 0));
        sergeant.setTarget(zombie);
        RankAbilities.tickSecond(sergeant);
        helper.assertTrue(soldier.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "Rallied");
        helper.assertTrue(corporal.getTarget() == zombie || soldier.getTarget() == zombie,
                "The Staff Sergeant's unit joins its fight");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void everySkillAndUnitHasText(GameTestHelper helper) {
        String lang = langFile(helper);
        List<String> keys = new ArrayList<>();
        for (Specialty specialty : Specialty.values()) {
            keys.add(specialty.translationKey());
            keys.add(specialty.translationKey() + ".desc");
            helper.assertTrue(specialty.skills().size() == 3, "Three skills to a specialty: " + specialty);
        }
        for (Skill skill : Skill.values()) {
            keys.add(skill.translationKey());
            keys.add(skill.translationKey() + ".desc");
        }
        for (ChainOfCommand.Echelon echelon : ChainOfCommand.Echelon.values()) keys.add(echelon.translationKey());
        for (Training.Refusal refusal : Training.Refusal.values()) {
            String name = refusal.name().toLowerCase(java.util.Locale.ROOT);
            keys.add("message.villagerarmy.training.refused." + name);
            keys.add("screen.villagerarmy.training.why." + name);
        }
        for (int n = 1; n <= RecruitChatter.TAKE_COMMAND; n++) keys.add("chatter.villagerarmy.take_command." + n);
        for (String key : keys) helper.assertTrue(lang.contains("\"" + key + "\""), "Missing text " + key);
        helper.assertTrue(Skill.values().length <= 24, "Skills fit in the packed training");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the full promotion record

    @GameTest(template = TEMPLATE)
    public static void promotionNeedsTheWholeRecord(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            army.add(soldier(helper, owner, new BlockPos(i % 5, 1, i / 5), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1));
        }
        ArmyData data = ArmyData.get(helper.getLevel().getServer());
        long now = ServiceRecord.clock(helper.getLevel());
        RecruitEntity corporal = army.get(0);
        corporal.setRank(Rank.CORPORAL);
        serveDays(corporal, Rank.SERGEANT.daysInServiceRequired() + 1);
        ServiceRecord record = corporal.getServiceRecord();
        record.addMerit(Rank.SERGEANT.meritRequired() + PromotionRequirements.formRequired(Rank.SERGEANT));
        corporal.setExperienceLevel(Rank.SERGEANT.levelRequired());
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.BATTLES, "Battles come next");
        record.addTotal(Achievement.FOUGHT, Rank.SERGEANT.battlesRequired());
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.TRAINING, "Then its skill slots");
        train(corporal);
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.LEADERSHIP, "Then time leading");
        record.addLeadTicks(Rank.SERGEANT.leadDaysRequired() * ServiceRecord.DAY_TICKS);
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.NONE, "Ready, got "
                + PromotionBoard.check(corporal, data, now, 1.0F));
        record.onDemoted(now);
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.RECORD, "A fresh demotion holds it up");
        record.onDemoted(now - (PromotionRequirements.DEMOTION_WAIT_DAYS + 1) * ServiceRecord.DAY_TICKS);
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.NONE, "Ten days later it doesn't");
        for (int i = 0; i < PromotionRequirements.LOSS_LIMIT; i++) record.onLoss(now);
        helper.assertTrue(PromotionBoard.check(corporal, data, now, 1.0F) == PromotionBoard.Hold.RECORD,
                "A leader who lost three soldiers this week waits");

        // Merit earned long ago, with nothing lately, isn't enough.
        RecruitEntity idle = army.get(1);
        idle.setRank(Rank.PRIVATE_FIRST_CLASS);
        serveDays(idle, Rank.SPECIALIST.daysInServiceRequired() + 1);
        idle.getServiceRecord().setMerit(Rank.SPECIALIST.meritRequired());
        idle.setExperienceLevel(Rank.SPECIALIST.levelRequired());
        idle.getServiceRecord().addTotal(Achievement.FOUGHT, Rank.SPECIALIST.battlesRequired());
        train(idle);
        helper.assertTrue(PromotionBoard.check(idle, data, now, 1.0F) == PromotionBoard.Hold.FORM, "No recent form, no promotion");
        idle.getServiceRecord().addMerit(PromotionRequirements.formRequired(Rank.SPECIALIST));
        helper.assertTrue(PromotionBoard.check(idle, data, now, 1.0F) == PromotionBoard.Hold.NONE, "Back in form");

        helper.assertTrue(Rank.MASTER_SERGEANT.dangerousKillsRequired() > 0 && Rank.STAFF_SERGEANT.awardsRequired() > 0,
                "Senior ranks need awards and dangerous kills");
        helper.assertTrue(ModTags.isDangerous(helper.spawn(EntityType.RAVAGER, new BlockPos(2, 1, 2)))
                && !ModTags.isDangerous(helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 1, 2))), "A ravager is dangerous, a zombie isn't");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void seniorRanksWaitForApproval(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        List<RecruitEntity> army = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            army.add(soldier(helper, owner, new BlockPos(i % 5, 1, i / 5), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1));
        }
        RecruitEntity staffSergeant = army.get(0);
        staffSergeant.setRank(Rank.STAFF_SERGEANT);
        qualify(staffSergeant, Rank.SERGEANT_FIRST_CLASS);
        train(staffSergeant);
        helper.assertTrue(PromotionRequirements.needsApproval(Rank.SERGEANT_FIRST_CLASS)
                && !PromotionRequirements.needsApproval(Rank.STAFF_SERGEANT), "Sergeant First Class and up wait for you");
        PromotionBoard.review(helper.getLevel().getServer(), owner.getUUID());
        helper.assertTrue(staffSergeant.getRank() == Rank.STAFF_SERGEANT, "The board only says it's ready");
        PromotionBoard.review(helper.getLevel().getServer(), owner.getUUID(), false);
        helper.assertTrue(staffSergeant.getRank() == Rank.SERGEANT_FIRST_CLASS, "With approval off it promotes, got "
                + staffSergeant.getRank());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void soldierScreenGetsTheWholeChecklist(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(2, 1, 2), new ItemStack(Items.IRON_SWORD), Rank.CORPORAL);
        soldier.getServiceRecord().setMerit(50_000);
        RecruitMenu menu = new RecruitMenu(0, owner.getInventory(), soldier);
        helper.assertTrue(menu.merit() == 50_000, "Merit past what one data slot holds comes through whole, got " + menu.merit());
        helper.assertTrue(menu.target() == Rank.SERGEANT, "Up for Sergeant, got " + menu.target());
        List<PromotionRequirements.Check> checks = menu.checks();
        helper.assertTrue(checks.stream().anyMatch(c -> c.kind() == PromotionRequirements.Kind.LEADERSHIP
                && c.need() == Rank.SERGEANT.leadDaysRequired() && !c.met()), "It shows the time leading still needed");
        helper.assertTrue(checks.stream().anyMatch(c -> c.kind() == PromotionRequirements.Kind.MERIT && c.met()), "Merit is met");
        helper.succeed();
    }

    // ---------------------------------------------------------------- patrol routes

    @GameTest(template = TEMPLATE)
    public static void routeKeepsItsShape(GameTestHelper helper) {
        Level level = helper.getLevel();
        PatrolRoute route = new PatrolRoute();
        for (int i = 0; i <= 8; i++) route.add(level, RoutePoint.at(new Vec3(i, 1, 0), 0));
        route.add(level, RoutePoint.at(new Vec3(8, 1, 3), RoutePoint.RUN | RoutePoint.JUMP));
        route.add(level, RoutePoint.at(new Vec3(8, 1, 6), RoutePoint.SNEAK).withPause(60, 90.0F));
        route.simplify(1);
        helper.assertTrue(route.size() == 4, "The straight walk thins out to its ends, got " + route.size());
        helper.assertTrue(Math.abs(route.length() - 14.0D) < 0.01D && route.stops() == 1, "14 blocks and one stop");
        helper.assertTrue(route.get(2).has(RoutePoint.JUMP) && route.get(2).has(RoutePoint.RUN), "The running jump stays");
        helper.assertTrue(route.nearestIndex(new Vec3(8, 1, 5)) == 3, "Finds the nearest point");
        route.setName("North wall");
        route.setMode(PatrolRoute.Mode.THERE_AND_BACK);
        route.setShift(PatrolRoute.Shift.NIGHT);
        PatrolRoute copy = PatrolRoute.from(route.save());
        helper.assertTrue(copy != null && copy.save().equals(route.save()) && copy.get(3).pause() == 60
                && copy.get(3).yaw() == 90.0F && copy.get(3).has(RoutePoint.SNEAK) && copy.isIn(level), "Saves and loads whole");

        PatrolRoute loop = new PatrolRoute();
        for (int i = 0; i < 10; i++) loop.add(level, RoutePoint.at(new Vec3(i, 1, 0), 0));
        for (int i = 0; i < 10; i++) loop.add(level, RoutePoint.at(new Vec3(10, 1, i), 0));
        for (int i = 0; i < 10; i++) loop.add(level, RoutePoint.at(new Vec3(10 - i, 1, 10), 0));
        for (int i = 0; i < 10; i++) loop.add(level, RoutePoint.at(new Vec3(0, 1, 10 - i), 0));
        int[] starts = OrderService.spreadAlong(loop, 2);
        helper.assertTrue(starts[0] == 0 && Math.abs(starts[1] - 20) <= 1, "Two soldiers start on opposite sides, got " + starts[1]);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void recordingNotesHowYouMoved(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        RouteRecorder.Recording recording = new RouteRecorder.Recording(UUID.randomUUID(), 0);
        Vec3 base = helper.absoluteVec(new Vec3(0.5D, 1.0D, 0.5D));
        player.setOnGround(true);
        for (int i = 0; i <= 16; i++) {
            player.setPos(base.add(i * 0.25D, 0.0D, 0.0D));
            RouteRecorder.sample(recording, player);
        }
        player.setSprinting(true);
        for (int i = 1; i <= 16; i++) {
            player.setPos(base.add(4.0D + i * 0.25D, 0.0D, 0.0D));
            RouteRecorder.sample(recording, player);
        }
        player.setSprinting(false);
        player.setOnGround(false);
        player.setPos(base.add(8.1D, 0.4D, 0.0D));
        RouteRecorder.sample(recording, player);
        player.setPos(base.add(8.2D, 0.2D, 0.0D));
        RouteRecorder.sample(recording, player);
        player.setOnGround(true);
        player.setPos(base.add(8.3D, 0.0D, 0.0D));
        RouteRecorder.sample(recording, player);
        player.setShiftKeyDown(true);
        for (int i = 1; i <= 8; i++) {
            player.setPos(base.add(8.3D + i * 0.25D, 0.0D, 0.0D));
            RouteRecorder.sample(recording, player);
        }
        player.setYRot(90.0F);
        for (int i = 0; i < 40; i++) RouteRecorder.sample(recording, player);

        PatrolRoute route = recording.route();
        List<RoutePoint> points = route.points();
        helper.assertTrue(points.get(1).x() - points.get(0).x() >= 0.99D, "A point about every block");
        helper.assertTrue(points.stream().anyMatch(p -> p.has(RoutePoint.RUN)), "Running is noted");
        helper.assertTrue(points.stream().anyMatch(p -> p.has(RoutePoint.JUMP)), "The jump is noted");
        helper.assertTrue(points.stream().anyMatch(p -> p.has(RoutePoint.SNEAK)), "Sneaking is noted");
        RoutePoint last = points.get(points.size() - 1);
        helper.assertTrue(last.pause() >= RouteRecorder.STOP_TICKS && last.yaw() == 90.0F,
                "Standing still makes a stop facing the same way, got " + last.pause());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void soldierWalksTheRouteLikeTheCommander(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = soldier(helper, owner, new BlockPos(0, 1, 0), new ItemStack(Items.IRON_SWORD), Rank.PRIVATE_E1);
        soldier.setNoAi(false);
        PatrolRoute route = new PatrolRoute();
        route.add(helper.getLevel(), RoutePoint.at(helper.absoluteVec(new Vec3(0.5D, 1.0D, 0.5D)), 0));
        route.add(helper.getLevel(), RoutePoint.at(helper.absoluteVec(new Vec3(4.5D, 1.0D, 0.5D)), RoutePoint.SNEAK));
        route.add(helper.getLevel(), RoutePoint.at(helper.absoluteVec(new Vec3(4.5D, 1.0D, 4.5D)), 0).withPause(30, 0.0F));
        route.setMode(PatrolRoute.Mode.ONCE);
        soldier.walkRoute(route, 0, 0);
        helper.assertTrue(soldier.getMode() == MovementMode.ROUTE, "Walking the route");

        CompoundTag tag = new CompoundTag();
        soldier.addAdditionalSaveData(tag);
        RecruitEntity copy = spawnForHire(helper, new BlockPos(1, 1, 1));
        copy.readAdditionalSaveData(tag);
        helper.assertTrue(copy.getOrders().route() != null && copy.getOrders().route().size() == 3, "The route is saved with it");
        copy.discard();

        boolean[] crouched = {false};
        helper.onEachTick(() -> {
            if (soldier.isCrouching()) crouched[0] = true;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(crouched[0], "It sneaks where the commander sneaked");
            helper.assertTrue(soldier.getMode() == MovementMode.HOLD, "At the end of a one-way route it holds");
            helper.assertTrue(soldier.position().distanceTo(helper.absoluteVec(new Vec3(4.5D, 1.0D, 4.5D))) < 1.5D,
                    "It holds the last point");
            helper.assertTrue(!soldier.isCrouching(), "And stands up again");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void patrolOrdersCarryTheRoute(GameTestHelper helper) {
        ItemStack orders = new ItemStack(ModItems.PATROL_ORDERS.get());
        helper.assertTrue(PatrolOrdersItem.getRoute(orders).isEmpty(), "New orders are blank");
        PatrolRoute route = new PatrolRoute();
        route.add(helper.getLevel(), RoutePoint.at(new Vec3(0, 1, 0), 0));
        route.add(helper.getLevel(), RoutePoint.at(new Vec3(3, 1, 0), 0));
        PatrolOrdersItem.setRoute(orders, route);
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.RENAME, 0, "  Gatehouse  ", false);
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.NEXT_MODE, 0, "", false);
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.NEXT_SHIFT, 0, "", false);
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.STOP_SECONDS, 500, "", false);
        PatrolRoute written = PatrolOrdersItem.getRoute(orders);
        helper.assertTrue(written.name().equals("Gatehouse") && written.mode() == PatrolRoute.Mode.THERE_AND_BACK
                && written.shift() == PatrolRoute.Shift.DAY && written.stopSeconds() == PatrolRoute.MAX_STOP_SECONDS,
                "Settings are written on the orders");
        helper.assertTrue(orders.getHoverName().getString().contains("Gatehouse"), "The orders are named after the route");
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.UNDO, 0, "", true);
        helper.assertTrue(PatrolOrdersItem.getRoute(orders).size() == 2, "No undoing points while recording");
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.UNDO, 0, "", false);
        helper.assertTrue(PatrolOrdersItem.getRoute(orders).size() == 1, "Undo takes off the last point");
        PatrolOrdersPacket.apply(orders, PatrolOrdersPacket.Action.CLEAR, 0, "", false);
        helper.assertTrue(PatrolOrdersItem.getRoute(orders).isEmpty(), "Clear empties it");

        String lang = langFile(helper);
        List<String> keys = new ArrayList<>(List.of("item.villagerarmy.patrol_orders", "order.villagerarmy.route",
                "order.villagerarmy.route.desc", "mode.villagerarmy.route", "achievement.villagerarmy.dangerous_foe",
                "message.villagerarmy.promote.unmet", "screen.villagerarmy.record.approval"));
        for (PatrolRoute.Mode mode : PatrolRoute.Mode.values()) keys.addAll(List.of(mode.translationKey(), mode.translationKey() + ".desc"));
        for (PatrolRoute.Shift shift : PatrolRoute.Shift.values()) keys.addAll(List.of(shift.translationKey(), shift.translationKey() + ".desc"));
        for (PromotionRequirements.Kind kind : PromotionRequirements.Kind.values()) keys.add(kind.translationKey());
        for (int i = 1; i <= 5; i++) keys.add("item.villagerarmy.patrol_orders.hint." + i);
        for (String key : keys) helper.assertTrue(lang.contains("\"" + key + "\""), "Missing text " + key);
        helper.succeed();
    }

    // ---------------------------------------------------------------- other mods

    @GameTest(template = TEMPLATE)
    public static void hiredSoldiersAreNeverSlowedDown(GameTestHelper helper) {
        floor(helper);
        Player owner = helper.makeMockPlayer();
        RecruitEntity soldier = spawnForHire(helper, new BlockPos(1, 1, 1));
        soldier.setNoAi(true);
        helper.assertTrue(!soldier.getTags().contains(ActivationRange.EXCLUDE_TAG), "Nobody's soldier is left to performance mods");
        soldier.hire(owner);
        helper.assertTrue(soldier.getTags().contains(ActivationRange.EXCLUDE_TAG), "A hired soldier always runs at full speed");

        Horse horse = helper.spawn(EntityType.HORSE, new BlockPos(3, 1, 3));
        horse.setNoAi(true);
        helper.assertTrue(soldier.startRiding(horse, true), "It mounts up");
        helper.assertTrue(horse.getTags().contains(ActivationRange.EXCLUDE_TAG), "So does its horse");
        soldier.stopRiding();
        helper.assertTrue(!horse.getTags().contains(ActivationRange.EXCLUDE_TAG), "Until it gets off");

        // Soldiers hired before this existed were saved without the tag.
        CompoundTag tag = new CompoundTag();
        soldier.addAdditionalSaveData(tag);
        RecruitEntity loaded = spawnForHire(helper, new BlockPos(2, 1, 1));
        loaded.readAdditionalSaveData(tag);
        helper.assertTrue(loaded.getTags().contains(ActivationRange.EXCLUDE_TAG), "Soldiers from older saves get it when they load");
        loaded.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void swingsAreSeen(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnHired(helper);
        float[] furthest = {0.0F};
        helper.onEachTick(() -> furthest[0] = Math.max(furthest[0], recruit.getAttackAnim(1.0F)));
        helper.runAfterDelay(5, () -> recruit.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(furthest[0] > 0.7F, "The arm should go through the whole swing, got to " + furthest[0]);
            helper.assertTrue(!recruit.swinging && recruit.getAttackAnim(1.0F) == 0.0F, "And come back down");
            helper.succeed();
        });
    }

    /** Plain Minecraft has no quivers, so there's no slot for one. */
    @GameTest(template = TEMPLATE)
    public static void noQuiverSlotWithoutQuivers(GameTestHelper helper) {
        floor(helper);
        RecruitEntity recruit = spawnHired(helper);
        recruit.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        com.villagerarmy.menu.RecruitMenu menu = new com.villagerarmy.menu.RecruitMenu(1, helper.makeMockPlayer().getInventory(), recruit);
        helper.assertTrue(menu.getSlot(com.villagerarmy.menu.RecruitMenu.QUIVER_SLOT).isActive() == Quivers.exist(),
                "A bowman's quiver slot only shows if there are quivers");
        helper.succeed();
    }
}
