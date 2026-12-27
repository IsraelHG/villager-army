package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.RankAbilities;
import com.villagerarmy.army.SoldierBuffs;
import com.villagerarmy.entity.LeaderBonds;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.network.BuffsPacket;
import com.villagerarmy.registry.ModEntities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Bonds between soldiers and their leaders, and the list of everything that makes a soldier stronger. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class BuffGameTests {
    private static final String TEMPLATE = "empty";
    private static final long DAY = ServiceRecord.DAY_TICKS;

    private static Player commander(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(4, 0, 4))) helper.setBlock(pos, Blocks.STONE);
        return helper.makeMockPlayer();
    }

    private static RecruitEntity soldier(GameTestHelper helper, Player owner, Rank rank, int x, int z) {
        RecruitEntity soldier = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(x, 1, z));
        soldier.hire(owner);
        soldier.setTraining(Training.NONE);
        soldier.setRank(rank);
        return soldier;
    }

    private static void near(GameTestHelper helper, double actual, double wanted, String what) {
        helper.assertTrue(Math.abs(actual - wanted) < 0.0005D, what + ": wanted " + wanted + ", got " + actual);
    }

    /** The line from this source in a section, or null. */
    private static SoldierBuffs.Entry find(SoldierBuffs.Report report, SoldierBuffs.Section section, String source) {
        for (SoldierBuffs.Entry entry : report.entries()) {
            if (entry.section() == section && entry.source().getString().contains(source)) return entry;
        }
        return null;
    }

    @GameTest(template = TEMPLATE)
    public static void bondsGrowWithTime(GameTestHelper helper) {
        Player owner = commander(helper);
        RecruitEntity soldier = soldier(helper, owner, Rank.PRIVATE_E1, 1, 1);
        LeaderBonds bonds = soldier.getLeaderBonds();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        bonds.serve(first, 2 * DAY - 1);
        helper.assertTrue(bonds.steps(first) == 0 && bonds.days(first) == 1, "Not quite two days");
        bonds.serve(first, 1);
        helper.assertTrue(bonds.steps(first) == 1, "Two days, one step");
        bonds.serve(second, DAY);
        helper.assertTrue(bonds.steps(first) == 1 && bonds.steps(second) == 0, "A new leader starts over, the old one isn't forgotten");
        bonds.serve(first, 100 * DAY);
        helper.assertTrue(bonds.steps(first) == LeaderBonds.MAX_STEPS, "There's a limit");

        CompoundTag tag = new CompoundTag();
        soldier.addAdditionalSaveData(tag);
        RecruitEntity copy = ModEntities.RECRUIT.get().create(helper.getLevel());
        copy.readAdditionalSaveData(tag);
        helper.assertTrue(copy.getLeaderBonds().days(first) == 102 && copy.getLeaderBonds().days(second) == 1, "Saved with the soldier");

        for (int i = 0; i < 20; i++) bonds.serve(UUID.randomUUID(), 1);
        helper.assertTrue(bonds.days(first) == 102 && bonds.save().size() == 8, "Only the shortest are forgotten, kept " + bonds.save().size());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void bondedSoldiersFightBetterNearTheirLeader(GameTestHelper helper) {
        Player owner = commander(helper);
        RecruitEntity sergeant = soldier(helper, owner, Rank.SERGEANT, 2, 2);
        RecruitEntity soldier = soldier(helper, owner, Rank.PRIVATE_E1, 1, 1);
        List<RecruitEntity> army = List.of(sergeant, soldier);
        ChainOfCommand.recompute(owner.getUUID(), army);
        near(helper, RankAbilities.damageDealt(soldier), 1.0D, "Strangers");
        for (int i = 0; i < 6; i++) ChainOfCommand.creditBonds(army, DAY);
        near(helper, RankAbilities.damageDealt(soldier), 1.03D, "Six days together");
        near(helper, RankAbilities.damageTaken(soldier), 0.97D, "and harder to hurt");
        near(helper, RankAbilities.damageDealt(sergeant), 1.0D, "The Sergeant answers to no one");

        // Arrows get it too.
        soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        soldier.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW, 4));
        soldier.shootCrossbowAt(soldier.getEyePosition().add(0.0D, 3.0D, 0.0D));
        List<AbstractArrow> arrows = helper.getLevel().getEntitiesOfClass(AbstractArrow.class,
                soldier.getBoundingBox().inflate(4.0D), a -> a.getOwner() == soldier);
        helper.assertTrue(arrows.size() == 1, "One bolt, got " + arrows.size());
        near(helper, arrows.get(0).getBaseDamage(), 2.0D * 1.03D, "The bolt hits harder");
        arrows.get(0).discard();

        SoldierBuffs.Entry entry = find(SoldierBuffs.of(soldier), SoldierBuffs.Section.LEADERS, "Bond");
        helper.assertTrue(entry != null && entry.active() && entry.effect().getString().contains("+3%"), "It's on the list: " + entry);
        soldier.setPos(soldier.getX(), soldier.getY() + 40.0D, soldier.getZ());
        near(helper, RankAbilities.damageDealt(soldier), 1.0D, "Too far away");
        entry = find(SoldierBuffs.of(soldier), SoldierBuffs.Section.LEADERS, "Bond");
        helper.assertTrue(entry != null && !entry.active() && entry.note().getString().contains("Too far"), "The list says so: " + entry);
        soldier.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void buffListMatchesTheFight(GameTestHelper helper) {
        Player owner = commander(helper);
        RecruitEntity general = soldier(helper, owner, Rank.BRIGADIER_GENERAL, 4, 4);
        RecruitEntity major = soldier(helper, owner, Rank.COMMAND_SERGEANT_MAJOR, 0, 4);
        RecruitEntity sergeant = soldier(helper, owner, Rank.STAFF_SERGEANT, 3, 2);
        RecruitEntity corporal = soldier(helper, owner, Rank.CORPORAL, 2, 2);
        RecruitEntity soldier = soldier(helper, owner, Rank.PRIVATE_FIRST_CLASS, 1, 1);
        soldier.setTraining(Training.of(Specialty.SCOUT, null, Skill.PATHFINDER.bit()));
        List<RecruitEntity> army = List.of(general, major, sergeant, corporal, soldier);
        ChainOfCommand.recompute(owner.getUUID(), army);
        ChainOfCommand.creditBonds(army, 4 * DAY);
        soldier.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1));
        helper.assertTrue(ChainOfCommand.leaderOf(soldier) == corporal, "In the Corporal's fire team");

        SoldierBuffs.Report report = SoldierBuffs.of(soldier);
        near(helper, RankAbilities.damageDealt(soldier), 1.10D, "Corporal 5%, General 3%, bond 2%");
        near(helper, RankAbilities.damageTaken(soldier), 0.85D, "Sergeant Major 10%, General 3%, bond 2%");
        String totals = String.join("; ", report.totals().stream().map(net.minecraft.network.chat.Component::getString).toList());
        helper.assertTrue(totals.contains("+10% damage") && totals.contains("-15% damage taken") && totals.contains("+10% XP"), "Totals: " + totals);

        // What the working lines say adds up to what the fight uses.
        near(helper, sum(report, "% damage"), 10.0D, "Damage on the list");
        near(helper, sum(report, "% damage taken"), -15.0D, "Damage taken on the list");
        helper.assertTrue(find(report, SoldierBuffs.Section.SKILLS, "Pathfinder") != null, "Its skill");
        helper.assertTrue(find(report, SoldierBuffs.Section.EFFECTS, "Speed II").effect().getString().contains("+40%"), "Its potion effect");
        helper.assertTrue(find(report, SoldierBuffs.Section.ARMY, "Command Sergeant Major") != null, "Cheaper promotions");
        helper.assertTrue(find(report, SoldierBuffs.Section.GROWTH, "Private First Class") != null, "Its rank");

        // Every soldier's list has text for everything on it, and arrives whole.
        for (RecruitEntity one : army) {
            SoldierBuffs.Report list = SoldierBuffs.of(one);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            BuffsPacket.encode(new BuffsPacket(one.getId(), list), buf);
            SoldierBuffs.Report received = BuffsPacket.decode(buf).report();
            helper.assertTrue(buf.readableBytes() == 0 && received.entries().size() == list.entries().size()
                    && received.totals().size() == list.totals().size(), "Arrives whole");
            for (int i = 0; i < list.entries().size(); i++) {
                SoldierBuffs.Entry entry = list.entries().get(i);
                String text = entry.source().getString() + entry.effect().getString() + entry.note().getString();
                helper.assertTrue(!text.contains("villagerarmy"), "Missing text: " + text);
                helper.assertTrue(received.entries().get(i).effect().getString().equals(entry.effect().getString()), "Same text");
            }
        }

        // Far from everyone, only the General's bonus is left.
        soldier.setPos(soldier.getX(), soldier.getY() + 60.0D, soldier.getZ());
        report = SoldierBuffs.of(soldier);
        near(helper, sum(report, "% damage"), 3.0D, "Alone");
        near(helper, sum(report, "% damage taken"), -3.0D, "Alone");
        near(helper, RankAbilities.damageDealt(soldier), 1.03D, "Alone");
        soldier.discard();
        helper.succeed();
    }

    /** Adds up every "+5% damage" on the lines that work, for one kind of number. */
    private static double sum(SoldierBuffs.Report report, String kind) {
        double sum = 0.0D;
        for (SoldierBuffs.Entry entry : report.entries()) {
            if (!entry.active()) continue;
            for (String part : entry.effect().getString().split(", ")) {
                if (part.endsWith(kind) && part.matches("[+-][0-9.]+%.*")) sum += Double.parseDouble(part.substring(0, part.indexOf('%')));
            }
        }
        return sum;
    }
}
