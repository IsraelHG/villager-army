package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ArmyRoster;
import com.villagerarmy.army.SoldierDetails;
import com.villagerarmy.army.SoldierInfo;
import com.villagerarmy.army.SoldierNeed;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.ArmyListPacket;
import com.villagerarmy.registry.ModEntities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The army list: what it says about each soldier, and about those who are out of sight. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class ArmyListGameTests {
    private static final String TEMPLATE = "empty";

    private static RecruitEntity soldier(GameTestHelper helper, Player commander, Rank rank, int x) {
        helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
        RecruitEntity soldier = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(x, 1, 1));
        for (EquipmentSlot slot : EquipmentSlot.values()) soldier.setItemSlot(slot, ItemStack.EMPTY);
        soldier.getBackpack().clearContent();
        soldier.hire(commander);
        soldier.setRank(rank);
        return soldier;
    }

    private static SoldierInfo line(GameTestHelper helper, Player commander, Entity soldier) {
        for (SoldierInfo info : ArmyRoster.of(helper.getLevel().getServer(), commander)) {
            if (info.id().equals(soldier.getUUID())) return info;
        }
        return null;
    }

    private static boolean needs(SoldierInfo info, SoldierNeed need) {
        return SoldierNeed.in(info.needs()).contains(need);
    }

    @GameTest(template = TEMPLATE)
    public static void armyListHasEveryoneAndTheirNumbers(GameTestHelper helper) {
        Player commander = helper.makeMockPlayer();
        Player stranger = helper.makeMockPlayer();
        RecruitEntity sergeant = soldier(helper, commander, Rank.SERGEANT, 0);
        RecruitEntity recruit = soldier(helper, commander, Rank.PRIVATE_E1, 2);
        RecruitEntity other = soldier(helper, stranger, Rank.CORPORAL, 4);
        sergeant.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        ItemStack worn = new ItemStack(Items.IRON_CHESTPLATE);
        worn.setDamageValue(worn.getMaxDamage() - 5);
        sergeant.setItemSlot(EquipmentSlot.CHEST, worn);
        sergeant.getBackpack().addItem(new ItemStack(Items.BREAD, 7));
        sergeant.setHealth(5.0F);

        List<SoldierInfo> list = ArmyRoster.of(helper.getLevel().getServer(), commander);
        helper.assertTrue(list.size() == 2, "Two soldiers, got " + list.size());
        helper.assertTrue(line(helper, commander, other) == null, "Someone else's soldier isn't in it");
        SoldierInfo info = line(helper, commander, sergeant);
        helper.assertTrue(info.rank() == Rank.SERGEANT && info.entityId() == sergeant.getId(), "Its rank and entity");
        helper.assertTrue(info.vitals().health() == sergeant.getHealth(), "Its health right now");
        helper.assertTrue(info.supplies().meals() == 7, "Seven meals, got " + info.supplies().meals());
        helper.assertTrue(info.gear().get(0).item() == Items.IRON_SWORD && info.gear().get(0).durability() == 100, "A new sword in its hand");
        helper.assertTrue(info.worstDurability() < 10, "The worn chestplate shows, got " + info.worstDurability());
        helper.assertTrue(needs(info, SoldierNeed.HURT) && needs(info, SoldierNeed.WORN_GEAR) && needs(info, SoldierNeed.SKILL),
                "Hurt, worn gear and a free skill slot: " + SoldierNeed.in(info.needs()));
        helper.assertTrue(!needs(info, SoldierNeed.NO_WEAPON) && !needs(info, SoldierNeed.NO_FOOD), "It has a weapon and food");
        SoldierInfo bare = line(helper, commander, recruit);
        helper.assertTrue(needs(bare, SoldierNeed.NO_WEAPON) && needs(bare, SoldierNeed.NO_FOOD), "The other one has neither");
        helper.assertTrue(!needs(bare, SoldierNeed.SKILL), "A new Private has no skill slots yet");

        // Live: the next look has the new number.
        sergeant.setHealth(sergeant.getMaxHealth());
        helper.assertTrue(!needs(line(helper, commander, sergeant), SoldierNeed.HURT), "Healed");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armyListSurvivesTheTrip(GameTestHelper helper) {
        Player commander = helper.makeMockPlayer();
        RecruitEntity sergeant = soldier(helper, commander, Rank.SERGEANT, 0);
        soldier(helper, commander, Rank.GENERAL, 2);
        sergeant.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        sergeant.getBackpack().addItem(new ItemStack(Items.ARROW, 20));
        List<SoldierInfo> list = ArmyRoster.of(helper.getLevel().getServer(), commander);
        SoldierDetails details = ArmyRoster.details(sergeant);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ArmyListPacket.encode(new ArmyListPacket(list, details), buf);
        ArmyListPacket copy = ArmyListPacket.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0, "Everything written is read");
        helper.assertTrue(copy.soldiers().equals(list), "The same list comes out");
        helper.assertTrue(copy.details().id().equals(sergeant.getUUID()) && copy.details().next() == details.next()
                && copy.details().checks().equals(details.checks()), "The same details");
        helper.assertTrue(copy.details().equipment().get(0).is(Items.BOW), "With its items");
        helper.assertTrue(copy.details().backpack().stream().anyMatch(stack -> stack.is(Items.ARROW) && stack.getCount() == 20), "And its pack");

        ArmyListPacket.encode(new ArmyListPacket(list, null), buf);
        helper.assertTrue(ArmyListPacket.decode(buf).details() == null, "No one picked");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void armyListRemembersWhoIsAway(GameTestHelper helper) {
        Player commander = helper.makeMockPlayer();
        MinecraftServer server = helper.getLevel().getServer();
        RecruitEntity soldier = soldier(helper, commander, Rank.CORPORAL, 1);
        String name = soldier.getBaseName();
        BlockPos pos = soldier.blockPosition();
        soldier.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);

        helper.runAfterDelay(5, () -> {
            SoldierInfo away = line(helper, commander, soldier);
            helper.assertTrue(away != null && away.isAway(), "Unloaded, but still on the list");
            helper.assertTrue(away.name().equals(name) && away.rank() == Rank.CORPORAL, "By name and rank");
            helper.assertTrue(away.place().isKnown() && away.place().pos().closerThan(pos, 3.0D), "With where it was last seen");
            helper.assertTrue(away.needs() == 0, "And nothing to be done about it from here");

            // It's saved with the world.
            ArmyData copy = ArmyData.load(ArmyData.get(server).save(new CompoundTag()));
            ArmyData.get(server).discharge(commander.getUUID(), soldier.getUUID());
            helper.assertTrue(line(helper, commander, soldier) == null, "Gone once it's off the roster");
            helper.assertTrue(copy.save(new CompoundTag()).getList("LastSeen", 10).stream()
                    .anyMatch(tag -> ((CompoundTag) tag).getUUID("Recruit").equals(soldier.getUUID())), "Still in the saved copy");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void armyListForgetsTheFallen(GameTestHelper helper) {
        Player commander = helper.makeMockPlayer();
        RecruitEntity killed = soldier(helper, commander, Rank.PRIVATE_E1, 1);
        RecruitEntity dismissed = soldier(helper, commander, Rank.PRIVATE_E1, 3);
        ArmyRoster.remember(killed);
        ArmyRoster.remember(dismissed);
        dismissed.dismiss();
        killed.kill();
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(ArmyRoster.of(helper.getLevel().getServer(), commander).isEmpty(), "No one left on the list");
            helper.succeed();
        });
    }
}
