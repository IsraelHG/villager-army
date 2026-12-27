package com.villagerarmy.gametest;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.UnitListPacket;
import com.villagerarmy.registry.ModEntities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Units the commander puts together by hand. */
@GameTestHolder(VillagerArmy.MODID)
@PrefixGameTestTemplate(false)
public class UnitGameTests {
    private static final String TEMPLATE = "empty";

    /** One commander's army on a stone floor. */
    private static final class Army {
        final GameTestHelper helper;
        final MinecraftServer server;
        final Player commander;
        final UUID owner;
        final List<RecruitEntity> soldiers = new ArrayList<>();

        Army(GameTestHelper helper) {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.commander = helper.makeMockPlayer();
            this.owner = commander.getUUID();
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(4, 0, 4))) {
                helper.setBlock(pos, Blocks.STONE);
            }
        }

        RecruitEntity add(Rank rank, int x, int z) {
            RecruitEntity soldier = helper.spawn(ModEntities.RECRUIT.get(), new BlockPos(x, 1, z));
            soldier.hire(commander);
            soldier.setRank(rank);
            soldiers.add(soldier);
            return soldier;
        }

        List<RecruitEntity> privates(int count, int z) {
            List<RecruitEntity> privates = new ArrayList<>();
            for (int i = 0; i < count; i++) privates.add(add(Rank.PRIVATE_E2, i % 5, z));
            return privates;
        }

        String pick(RecruitEntity leader, RecruitEntity soldier) {
            return UnitPicks.pick(server, owner, leader, soldier.getUUID()).toString();
        }

        void refresh() {
            ChainOfCommand.refresh(server, owner);
        }

        ArmyData data() {
            return ArmyData.get(server);
        }

        void check(RecruitEntity soldier, RecruitEntity leader, String message) {
            RecruitEntity actual = ChainOfCommand.leaderOf(soldier);
            helper.assertTrue(actual == leader, message + ", got " + (actual == null ? "no one" : UnitPicks.title(actual)));
        }
    }

    @GameTest(template = TEMPLATE)
    public static void pickedSoldiersStayWithTheirLeader(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity near = army.add(Rank.SERGEANT, 0, 1);
        RecruitEntity far = army.add(Rank.SERGEANT, 4, 4);
        List<RecruitEntity> privates = army.privates(4, 0);
        army.refresh();
        army.check(privates.get(0), near, "On its own it joins the nearest");

        army.pick(far, privates.get(0));
        for (int i = 0; i < 3; i++) army.refresh();
        army.check(privates.get(0), far, "Picked for the other Sergeant");
        for (int i = 1; i < 4; i++) army.check(privates.get(i), near, "Everyone else joins the Sergeant that's open");
        helper.assertTrue(ChainOfCommand.nodeOf(far).children().size() == 1 && ChainOfCommand.nodeOf(far).isHandPicked(),
                "No one but the pick is added");
        helper.assertTrue(far.getUnitInfo().contains(ChainOfCommand.HAND_PICKED), "Its screen knows");

        // Another leader can take it over, and letting it go puts things back.
        army.pick(near, privates.get(0));
        army.check(privates.get(0), near, "Moved to the other unit");
        helper.assertTrue(army.data().picksOf(army.owner, far.getUUID()).isEmpty(), "It can't be in two units");
        UnitPicks.release(army.server, army.owner, near, privates.get(0).getUUID());
        helper.assertTrue(army.data().picks(army.owner).isEmpty(), "Released");
        helper.assertTrue(!ChainOfCommand.nodeOf(near).isHandPicked(), "The unit fills up on its own again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void currentSoldiersCanBeKept(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity sergeant = army.add(Rank.SERGEANT, 2, 2);
        RecruitEntity corporal = army.add(Rank.CORPORAL, 2, 1);
        List<RecruitEntity> privates = army.privates(4, 0);
        army.refresh();
        int direct = ChainOfCommand.nodeOf(sergeant).children().size();
        UnitPicks.keepCurrent(army.server, army.owner, sergeant);
        List<UUID> kept = army.data().picksOf(army.owner, sergeant.getUUID());
        helper.assertTrue(direct == 2 && kept.size() == 2 && kept.contains(corporal.getUUID()),
                "The Corporal and the one Private directly under it, got " + kept.size() + "/" + direct);
        helper.assertTrue(ChainOfCommand.nodeOf(sergeant).size() == 6, "The Corporal's team still comes along");

        RecruitEntity late = army.add(Rank.PRIVATE_E1, 4, 4);
        army.refresh();
        army.check(late, null, "A newcomer isn't added to a picked unit, and the fire team is full");
        UnitPicks.releaseAll(army.server, army.owner, sergeant);
        army.check(late, sergeant, "Automatic again");
        helper.assertTrue(privates.stream().allMatch(p -> ChainOfCommand.leaderOf(p) != null), "Everyone has a leader");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ranksLimitWhoCanBePicked(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity corporal = army.add(Rank.CORPORAL, 2, 2);
        RecruitEntity sergeant = army.add(Rank.SERGEANT, 3, 2);
        List<RecruitEntity> privates = army.privates(5, 0);
        helper.assertTrue(army.pick(privates.get(0), privates.get(1)).contains("unit.cannot"), "Privates lead no one");
        helper.assertTrue(army.pick(corporal, sergeant).contains("unit.cannot"), "Nor a Corporal its Sergeant");
        helper.assertTrue(army.pick(corporal, corporal).contains("unit.cannot"), "Nor anyone themselves");
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(army.pick(corporal, privates.get(i)).contains("unit.picked"), "Room for four");
        }
        helper.assertTrue(army.pick(corporal, privates.get(4)).contains("unit.full"), "Not for a fifth");
        helper.assertTrue(army.data().picksOf(army.owner, corporal.getUUID()).size() == 4, "Four picked");

        // Someone else's soldier can't be picked.
        Army other = new Army(helper);
        RecruitEntity stranger = other.add(Rank.PRIVATE_E1, 4, 4);
        helper.assertTrue(army.pick(sergeant, stranger).contains("unit.away"), "Not one of yours");

        // No two ranks can lead each other, however the units are nested.
        for (Rank a : Rank.values()) {
            for (Rank b : Rank.values()) {
                helper.assertTrue(!ChainOfCommand.canLead(a, b) || !ChainOfCommand.canLead(b, a), a + " and " + b);
                for (Rank c : Rank.values()) {
                    helper.assertTrue(!ChainOfCommand.canLead(a, b) || !ChainOfCommand.canLead(b, c) || ChainOfCommand.canLead(a, c),
                            a + " over " + b + " over " + c);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void seniorLeadersCommandWhoYouPick(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity captain = army.add(Rank.CAPTAIN, 2, 2);
        RecruitEntity sergeantMajor = army.add(Rank.SERGEANT_MAJOR, 3, 3);
        RecruitEntity first = army.add(Rank.SERGEANT, 0, 2);
        RecruitEntity second = army.add(Rank.SERGEANT, 1, 2);
        List<RecruitEntity> privates = army.privates(5, 0);
        for (int i = 0; i < 3; i++) army.pick(first, privates.get(i));
        army.pick(captain, first);
        army.pick(sergeantMajor, second);
        army.pick(sergeantMajor, privates.get(3));

        List<RecruitEntity> company = ChainOfCommand.subtree(captain);
        helper.assertTrue(company.size() == 5 && company.containsAll(privates.subList(0, 3)) && company.contains(first),
                "The Captain has the Sergeant and the Sergeant's three, got " + company.size());
        army.check(second, sergeantMajor, "The Sergeant Major has its own Sergeant");
        army.check(privates.get(3), sergeantMajor, "and its own Private");
        helper.assertTrue(ChainOfCommand.nodeOf(sergeantMajor).role() == ChainOfCommand.Role.LEADER, "It leads them itself");

        // A First Sergeant with its own picked soldiers leads them, instead of serving beside the Captain.
        RecruitEntity firstSergeant = army.add(Rank.FIRST_SERGEANT, 4, 4);
        army.pick(captain, firstSergeant);
        helper.assertTrue(ChainOfCommand.nodeOf(firstSergeant).role() == ChainOfCommand.Role.STAFF, "Beside the Captain");
        army.pick(firstSergeant, privates.get(4));
        helper.assertTrue(ChainOfCommand.nodeOf(firstSergeant).role() == ChainOfCommand.Role.LEADER, "Now it leads");
        army.check(privates.get(4), firstSergeant, "The Private is with it");
        helper.assertTrue(ChainOfCommand.subtree(captain).contains(privates.get(4)), "and still in the company");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void picksWaitForSoldiersWhoAreAway(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity sergeant = army.add(Rank.SERGEANT, 4, 4);
        RecruitEntity other = army.add(Rank.SERGEANT, 0, 1);
        RecruitEntity soldier = army.add(Rank.PRIVATE_E2, 0, 0);
        army.pick(sergeant, soldier);

        ChainOfCommand.recompute(army.owner, List.of(other, soldier));
        army.check(soldier, other, "Its own Sergeant is away, so it helps out elsewhere");
        ChainOfCommand.recompute(army.owner, List.of(other, soldier, sergeant));
        army.check(soldier, sergeant, "Back with its Sergeant");

        ArmyData loaded = ArmyData.load(army.data().save(new CompoundTag()));
        helper.assertTrue(sergeant.getUUID().equals(loaded.pickedLeader(army.owner, soldier.getUUID())), "Saved with the world");

        // Demoted below leading anyone: the pick is dropped.
        sergeant.setRank(Rank.PRIVATE_FIRST_CLASS);
        army.refresh();
        helper.assertTrue(army.data().picks(army.owner).isEmpty(), "A Private First Class leads no one");
        army.check(soldier, other, "Free to join the other Sergeant");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void nextInLineInheritsTheUnit(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity lieutenant = army.add(Rank.SECOND_LIEUTENANT, 4, 4);
        RecruitEntity sergeant = army.add(Rank.SERGEANT, 2, 2);
        RecruitEntity corporal = army.add(Rank.CORPORAL, 2, 1);
        List<RecruitEntity> privates = army.privates(5, 0);
        privates.get(4).setRank(Rank.PRIVATE_FIRST_CLASS);
        army.pick(lieutenant, sergeant);
        army.pick(sergeant, corporal);
        for (RecruitEntity soldier : privates) army.pick(sergeant, soldier);

        sergeant.kill();
        List<UUID> inherited = army.data().picksOf(army.owner, corporal.getUUID());
        helper.assertTrue(inherited.size() == 4 && inherited.contains(privates.get(4).getUUID()),
                "The Corporal takes the four most senior, got " + inherited.size());
        army.check(corporal, lieutenant, "and the Sergeant's place under the Lieutenant");
        helper.assertTrue(army.data().picksOf(army.owner, sergeant.getUUID()).isEmpty(), "Nobody waits for the fallen");

        // Nobody left who can lead: they sort themselves again.
        corporal.dismiss();
        army.refresh();
        helper.assertTrue(army.data().picks(army.owner).isEmpty(), "No picks left, got " + army.data().picks(army.owner).size());
        army.check(privates.get(0), lieutenant, "Under the Lieutenant");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void unitListShowsWhoIsWhere(GameTestHelper helper) {
        Army army = new Army(helper);
        RecruitEntity sergeant = army.add(Rank.SERGEANT, 0, 1);
        RecruitEntity other = army.add(Rank.SERGEANT, 4, 4);
        army.add(Rank.CAPTAIN, 4, 3);
        List<RecruitEntity> privates = army.privates(3, 0);
        army.pick(sergeant, privates.get(2));
        army.pick(other, privates.get(1));

        List<UnitPicks.Candidate> list = UnitPicks.candidates(army.server, army.owner, sergeant);
        helper.assertTrue(list.size() == 3, "Only the Privates: no Captain, no equal, not itself, got " + list.size());
        helper.assertTrue(list.get(0).soldier() == privates.get(2) && list.get(0).standing() == UnitPicks.Standing.PICKED, "Picked first");
        for (UnitPicks.Candidate candidate : list) {
            if (candidate.soldier() == privates.get(1)) {
                helper.assertTrue(candidate.standing() == UnitPicks.Standing.PICKED_ELSEWHERE && candidate.leader() == other, "The other Sergeant's");
            }
        }

        UnitListPacket.Entry entry = new UnitListPacket.Entry(UUID.randomUUID(), Rank.CORPORAL, "Beatrix", 12, 2, 3, -1,
                UnitPicks.Standing.ELSEWHERE, "SGT Harold", 4);
        UnitListPacket packet = new UnitListPacket(7, 5, 2, List.of(entry));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        UnitListPacket.encode(packet, buf);
        helper.assertTrue(UnitListPacket.decode(buf).equals(packet) && buf.readableBytes() == 0, "The list arrives as it was sent");
        helper.succeed();
    }
}
