package com.villagerarmy.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.Growth;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Trait;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.spawning.VillageRecruitSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Levels that never run out, what ranks add, and healing for soldiers with a lot of health. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class GrowthGameTests {
    private static final String TEMPLATE = "empty";

    /** A soldier with bare hands, no class and the given Vitality, from 0 to 31. Nothing else differs. */
    private static RecruitEntity soldier(GameTestHelper helper, int vitality) {
        RecruitEntity recruit = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(2, 1, 2));
        recruit.applyClass(RecruitClass.fallback());
        for (EquipmentSlot slot : EquipmentSlot.values()) recruit.setItemSlot(slot, ItemStack.EMPTY);
        recruit.getBackpack().clearContent();
        recruit.setNoAi(true);
        recruit.hire(helper.makeMockPlayer());
        recruit.setRank(Rank.PRIVATE_E1);
        recruit.setStats(RecruitStats.of(Trait.CALM, vitality, 0, 0, 0));
        recruit.setExperienceLevel(1);
        recruit.setHealth(recruit.getMaxHealth());
        return recruit;
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) < 0.02D;
    }

    @GameTest(template = TEMPLATE)
    public static void levelsNeverRunOut(GameTestHelper helper) {
        long sum = 0;
        long last = 0;
        for (int level = 1; level <= 2000; level++) {
            helper.assertTrue(Growth.xpFor(level) == sum, "The total for level " + level + " should be the sum of those before it");
            helper.assertTrue(Growth.xpNeeded(level) > last, "Every level takes more than the last");
            last = Growth.xpNeeded(level);
            sum += last;
        }
        RecruitEntity recruit = soldier(helper, 31);
        float before = recruit.getMaxHealth();
        recruit.giveExperiencePoints(3_000_000);
        int level = recruit.getExperienceLevel();
        helper.assertTrue(level > 200 && Growth.xpFor(level) <= 3_000_000 && Growth.xpFor(level + 1) > 3_000_000, "Well past 10: " + level);
        helper.assertTrue(close(recruit.getMaxHealth() - before, (level - 1) * 1.25D), "1.25 health a level: " + recruit.getMaxHealth());
        helper.assertTrue(recruit.getHealth() == recruit.getMaxHealth(), "New health comes filled in");
        helper.assertTrue(recruit.getExperienceProgress() >= 0.0F && recruit.getExperienceProgress() < 1.0F, "Part of the way to the next");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void vitalitySetsTheGrowth(GameTestHelper helper) {
        RecruitEntity best = soldier(helper, 31);
        RecruitEntity worst = soldier(helper, 0);
        for (RecruitEntity recruit : new RecruitEntity[]{best, worst}) recruit.setExperienceLevel(41);
        // CALM may favour Vitality; compare with what the stats themselves say.
        helper.assertTrue(close(best.getHealthPerLevel(), 0.75D + 0.5D * best.getStats().score(com.villagerarmy.entity.trait.Stat.VITALITY)),
                "Growth follows Vitality");
        helper.assertTrue(close(best.getMaxHealth() - best.getStats().healthBonus() - worst.getMaxHealth() + worst.getStats().healthBonus(), 20.0D),
                "Half a point a level apart over 40 levels");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aPromotionOnlyAdds(GameTestHelper helper) {
        RecruitEntity recruit = soldier(helper, 15);
        recruit.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        recruit.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        recruit.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        recruit.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        // The game only counts new armor on the soldier's next tick.
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            recruit.getAttributes().addTransientAttributeModifiers(recruit.getItemBySlot(slot).getAttributeModifiers(slot));
        }
        recruit.setRank(Rank.CORPORAL);
        recruit.setExperienceLevel(20);
        recruit.giveExperiencePoints(100);
        float progress = recruit.getExperienceProgress();
        double health = recruit.getMaxHealth();
        double damage = recruit.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double armor = recruit.getAttributeValue(Attributes.ARMOR);
        helper.assertTrue(close(armor, 15.0D * 1.16D), "Full iron on a Corporal: " + armor);
        double knockback = recruit.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        recruit.setRank(Rank.SERGEANT);
        helper.assertTrue(recruit.getExperienceLevel() == 20 && recruit.getExperienceProgress() == progress, "It keeps its level and its XP");
        helper.assertTrue(close(recruit.getAttributeValue(Attributes.ATTACK_DAMAGE) - damage, 0.25D), "A quarter point of damage");
        helper.assertTrue(close(recruit.getAttributeValue(Attributes.ARMOR), 18.0D), "Full iron on a Sergeant: "
                + recruit.getAttributeValue(Attributes.ARMOR));
        helper.assertTrue(close(recruit.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) - knockback, 0.02D), "A bit harder to push around");
        helper.assertTrue(close(recruit.getMaxHealth(), health / 1.16D * 1.20D), "4% more of everything it has");
        recruit.setRank(Rank.PRIVATE_E1);
        helper.assertTrue(recruit.getExperienceLevel() == 20, "A demotion doesn't touch the level either");
        helper.assertTrue(close(recruit.getAttributeValue(Attributes.ARMOR), 15.0D) && close(recruit.getMaxHealth(), health / 1.16D), "But the rank's share goes");
        helper.assertTrue(recruit.getHealth() <= recruit.getMaxHealth(), "Along with the health that was in it");
        for (Rank rank : Rank.values()) {
            if (rank.next() != null) helper.assertTrue(rank.next().steps() > rank.steps(), "Every promotion is a step up from " + rank);
            if (rank.canBeCommissioned()) {
                helper.assertTrue(Rank.SECOND_LIEUTENANT.steps() > rank.steps() && Rank.WARRANT_OFFICER_1.steps() > rank.steps(),
                        "Nobody is worse off for a commission or a warrant");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rankCountsForArchersToo(GameTestHelper helper) {
        double[] damage = new double[2];
        for (int i = 0; i < 2; i++) {
            RecruitEntity archer = soldier(helper, 15);
            archer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            archer.getBackpack().addItem(new ItemStack(Items.ARROW, 4));
            if (i == 1) archer.setRank(Rank.COMMAND_SERGEANT_MAJOR);
            // The bow's own damage is a little random, so take the average of a few.
            for (int shot = 0; shot < 3; shot++) archer.shootBowAt(archer.position().add(8.0D, 6.0D, 0.0D), 1.0F);
            for (AbstractArrow arrow : helper.getLevel().getEntitiesOfClass(AbstractArrow.class, new AABB(archer.blockPosition()).inflate(4.0D),
                    a -> a.getOwner() == archer)) {
                damage[i] += arrow.getBaseDamage() * arrow.getDeltaMovement().length() / 3.0D;
                arrow.discard();
            }
            archer.discard();
        }
        helper.assertTrue(damage[0] > 0.0D && damage[1] - damage[0] > 1.0D, "Arrows of a higher rank hit harder: " + damage[0] + ", " + damage[1]);
        helper.succeed();
    }

    /** A soldier of a class, at a rank, with nothing on but its weapon. */
    private static RecruitEntity ofClass(GameTestHelper helper, String name, Rank rank) {
        RecruitEntity recruit = soldier(helper, 15);
        recruit.applyClass(RecruitClassManager.get(new ResourceLocation(VillagerArmy.MODID, name)).orElseThrow());
        recruit.setRank(rank);
        return recruit;
    }

    @GameTest(template = TEMPLATE)
    public static void everyClassHasItsOwnTrade(GameTestHelper helper) {
        String lang = RecruitGameTests.langFile(helper);
        for (ClassBonus bonus : ClassBonus.values()) {
            helper.assertTrue(lang.contains("\"class_bonus.villagerarmy." + bonus.jsonName() + "\""), "No text for " + bonus);
        }
        for (RecruitClass recruitClass : RecruitClassManager.all()) {
            if (!recruitClass.id().getNamespace().equals(VillagerArmy.MODID)) continue;
            helper.assertFalse(recruitClass.rankBonuses().isEmpty(), recruitClass.id() + " should get better at something");
        }
        RecruitEntity soldier = ofClass(helper, "soldier", Rank.SERGEANT);
        RecruitEntity shieldman = ofClass(helper, "shieldman", Rank.SERGEANT);
        RecruitEntity bowman = ofClass(helper, "bowman", Rank.SERGEANT);
        RecruitEntity medic = ofClass(helper, "medic", Rank.SERGEANT);
        double pace = shieldman.getAttributeValue(Attributes.ATTACK_SPEED);
        helper.assertTrue(close(soldier.getAttributeValue(Attributes.ATTACK_SPEED), pace * 1.05D), "A Soldier swings 5% faster");
        helper.assertTrue(close(soldier.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.1D)
                && close(shieldman.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.2D), "A Shieldman stands twice as firm");
        for (RecruitEntity recruit : new RecruitEntity[]{soldier, shieldman}) {
            recruit.getAttributes().addTransientAttributeModifiers(new ItemStack(Items.DIAMOND_CHESTPLATE).getAttributeModifiers(EquipmentSlot.CHEST));
        }
        helper.assertTrue(close(soldier.getAttributeValue(Attributes.ARMOR), 8.0D * 1.2D)
                && close(shieldman.getAttributeValue(Attributes.ARMOR), 8.0D * 1.25D), "And gets more out of the same armor");
        helper.assertTrue(close(bowman.classBonus(ClassBonus.ACCURACY), 0.075D) && close(bowman.classBonus(ClassBonus.DRAW_SPEED), 0.05D), "A Bowman aims better and draws faster");
        helper.assertTrue(close(medic.getSkills().healingBonus(), 1.1D) && close(medic.getSkills().medicPower(), 1.1D)
                && soldier.getSkills().healingBonus() == 1.0F, "A Medic heals better");
        shieldman.setRank(Rank.PRIVATE_E1);
        helper.assertTrue(shieldman.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0.0D
                && close(shieldman.getAttributeValue(Attributes.ARMOR), 8.0D), "It all comes with the rank");
        shieldman.setRank(Rank.GENERAL);
        double most = shieldman.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        helper.assertTrue(most > 0.8D && most < 1.0D, "Even a General can be moved a little: " + most);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void classFilesAreChecked(GameTestHelper helper) {
        ResourceLocation id = new ResourceLocation(VillagerArmy.MODID, "test");
        RecruitClass plain = RecruitClass.fromJson(id, new JsonObject());
        helper.assertTrue(plain.rankBonuses().isEmpty(), "A class doesn't need a bonus");
        JsonObject json = new JsonObject();
        JsonObject bonus = new JsonObject();
        bonus.addProperty("accuracy", 2.5D);
        json.add("rank_bonus", bonus);
        helper.assertTrue(RecruitClass.fromJson(id, json).rankBonuses().get(ClassBonus.ACCURACY) == 2.5D, "It's read from the file");
        bonus.addProperty("acuracy", 1);
        try {
            RecruitClass.fromJson(id, json);
        } catch (JsonParseException e) {
            helper.succeed();
            return;
        }
        helper.fail("A typo should be reported");
    }

    @GameTest(template = TEMPLATE)
    public static void namesShowWhenInView(GameTestHelper helper) {
        RecruitEntity recruit = soldier(helper, 15);
        Player viewer = helper.makeMockPlayer();
        viewer.moveTo(helper.absoluteVec(new Vec3(2.5D, 1.0D, 4.5D)));
        helper.assertFalse(recruit.shouldShowName(), "Nobody has looked yet");
        recruit.updateNameInView(viewer);
        helper.assertTrue(recruit.shouldShowName(), "In plain view");
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y < 4; y++) helper.setBlock(new BlockPos(x, y, 3), Blocks.STONE);
        }
        recruit.updateNameInView(viewer);
        helper.assertTrue(recruit.shouldShowName(), "It only checks every few ticks");
        recruit.tickCount += 4;
        recruit.updateNameInView(viewer);
        helper.assertFalse(recruit.shouldShowName(), "Not through a wall");
        helper.succeed();
    }

    /** Draws and loads are timed on soldiers shooting for real, from the first tick of one to its last. */
    private static void timeTheDraw(GameTestHelper helper, String name, ItemStack weapon) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        RecruitEntity[] archers = {ofClass(helper, name, Rank.PRIVATE_E1), ofClass(helper, name, Rank.GENERAL)};
        for (int i = 0; i < 2; i++) {
            archers[i].moveTo(helper.absoluteVec(new Vec3(1.5D + 2.0D * i, 1.0D, 1.5D)));
            archers[i].setItemSlot(EquipmentSlot.MAINHAND, weapon.copy());
            archers[i].getBackpack().setItem(0, new ItemStack(Items.ARROW, 64));
            archers[i].getOrders().setStrategicFirePos(helper.absolutePos(new BlockPos(1 + 2 * i, 0, 4)));
            archers[i].setNoAi(false);
        }
        int[] drawing = new int[2];
        int[] took = new int[2];
        helper.onEachTick(() -> {
            for (int i = 0; i < 2; i++) {
                if (archers[i].isUsingItem()) drawing[i] = archers[i].getTicksUsingItem();
                else if (drawing[i] > 0 && took[i] == 0) took[i] = drawing[i];
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(took[0] > 0 && took[1] > 0, "Both should have shot by now");
            helper.assertTrue(took[1] < took[0] - 1, "The General should be quicker: " + took[1] + " ticks against " + took[0]);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void seniorBowmenDrawFaster(GameTestHelper helper) {
        timeTheDraw(helper, "bowman", new ItemStack(Items.BOW));
    }

    @GameTest(template = TEMPLATE)
    public static void seniorCrossbowmenLoadFaster(GameTestHelper helper) {
        timeTheDraw(helper, "crossbowman", new ItemStack(Items.CROSSBOW));
    }

    @GameTest(template = TEMPLATE)
    public static void healingKeepsUpWithHealth(GameTestHelper helper) {
        RecruitEntity recruit = soldier(helper, 15);
        recruit.setHealth(1.0F);
        recruit.heal(4.0F);
        helper.assertTrue(recruit.getHealth() == 5.0F, "Healing is what it was for a recruit");
        recruit.setExperienceLevel(200);
        float max = recruit.getMaxHealth();
        recruit.setHealth(1.0F);
        recruit.heal(8.0F);
        helper.assertTrue(close(recruit.getHealth() - 1.0F, max * 0.2F), "A bandage gives a veteran a fifth of its health: " + recruit.getHealth());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void levelsAreSavedAndOldOnesCarriedOver(GameTestHelper helper) {
        RecruitEntity recruit = soldier(helper, 20);
        recruit.setRank(Rank.SERGEANT);
        recruit.setExperienceLevel(33);
        recruit.giveExperiencePoints(50);
        recruit.setHealth(recruit.getMaxHealth() / 2.0F);
        CompoundTag tag = new CompoundTag();
        recruit.saveWithoutId(tag);
        RecruitEntity loaded = ModEntities.RECRUIT.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertTrue(loaded.getExperienceLevel() == 33 && loaded.getTotalExperience() == recruit.getTotalExperience(), "Level and XP are saved");
        helper.assertTrue(close(loaded.getMaxHealth(), recruit.getMaxHealth()) && close(loaded.getHealth(), recruit.getHealth()),
                "And its health: " + loaded.getHealth() + " of " + loaded.getMaxHealth());

        // A soldier from before 1.4.0: a level within its rank, and an int for the XP it ever got.
        tag.putInt("GradeLevel", 4);
        tag.putInt("XpTotal", 9_000);
        RecruitEntity veteran = ModEntities.RECRUIT.get().create(helper.getLevel());
        veteran.load(tag);
        helper.assertTrue(veteran.getExperienceLevel() == Growth.levelFor(9_000, 1) && veteran.getExperienceLevel() > 20, "Its XP is worth a level");
        tag.putInt("XpTotal", 0);
        RecruitEntity hired = ModEntities.RECRUIT.get().create(helper.getLevel());
        hired.load(tag);
        helper.assertTrue(hired.getExperienceLevel() == Rank.SERGEANT.levelRequired(), "A Sergeant hired from a village gets a Sergeant's level");
        CompoundTag again = new CompoundTag();
        hired.saveWithoutId(again);
        helper.assertFalse(again.contains("GradeLevel"), "It's only carried over once");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void levellingUpIsNotFirstAid(GameTestHelper helper) {
        RecruitEntity recruit = soldier(helper, 15);
        recruit.hurt(recruit.damageSources().generic(), recruit.getHealth() + 1.0F);
        helper.assertTrue(recruit.isDown(), "It's down");
        recruit.giveExperiencePoints(5_000);
        recruit.setRank(Rank.SERGEANT);
        helper.assertTrue(recruit.isDown() && recruit.getPose() == Pose.SLEEPING && recruit.getHealth() == 1.0F && recruit.getWounds().care() == 0.0F,
                "A level or a promotion doesn't get it back up");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void villageVeteransComeWithALevel(GameTestHelper helper) {
        Vec3 middle = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 2)));
        for (int i = 0; i < 12; i++) {
            VillageRecruitSpawner.spawnSquad(helper.getLevel(), BlockPos.containing(middle), BlockPos.containing(middle), 4);
        }
        var recruits = helper.getLevel().getEntitiesOfClass(RecruitEntity.class, new AABB(middle, middle).inflate(8.0D), r -> !r.isHired());
        helper.assertFalse(recruits.isEmpty(), "Some soldiers for hire");
        for (RecruitEntity recruit : recruits) {
            helper.assertTrue(recruit.getExperienceLevel() == recruit.getRank().levelRequired(), "A level that suits a " + recruit.getRank());
            helper.assertTrue(recruit.getHealth() == recruit.getMaxHealth(), "In full health");
            recruit.discard();
        }
        helper.succeed();
    }
}
