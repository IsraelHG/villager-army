package com.villagerarmy.army;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.ServiceRecord;
import com.villagerarmy.entity.SupplyShare;
import com.villagerarmy.entity.WeaponCare;
import com.villagerarmy.item.BandageItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Puts together the army list: live numbers for every loaded soldier, and for the rest what was true when
 * they were last seen, so a soldier left behind somewhere can be found again. The last sightings are kept
 * in {@link ArmyData}.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class ArmyRoster {
    /** The gear shown for a soldier, in order. */
    public static final List<EquipmentSlot> GEAR_SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private ArmyRoster() {}

    /** The whole army of this player, loaded or not. */
    public static List<SoldierInfo> of(MinecraftServer server, Player commander) {
        UUID owner = commander.getUUID();
        ArmyData army = ArmyData.get(server);
        List<SoldierInfo> list = new ArrayList<>();
        Set<UUID> here = new HashSet<>();
        for (RecruitEntity soldier : PromotionBoard.soldiersOf(server, owner)) {
            if (!soldier.isHired()) continue;
            here.add(soldier.getUUID());
            list.add(look(soldier, commander));
        }
        army.roster(owner).forEach((id, rank) -> {
            if (here.contains(id)) return;
            SoldierInfo seen = army.lastSeen(owner, id);
            list.add(seen == null ? SoldierInfo.unknown(id, rank) : seen.away(rank));
        });
        return list;
    }

    /** Writes down how a soldier is and where, for when it's out of sight. */
    public static void remember(RecruitEntity soldier) {
        UUID owner = soldier.getOwnerUUID();
        MinecraftServer server = soldier.getServer();
        if (owner == null || server == null || !soldier.isHired() || soldier.isDeadOrDying()) return;
        ArmyData.get(server).see(owner, look(soldier, null));
    }

    /** The same for every loaded soldier of every army, before the world closes. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        for (UUID owner : ArmyData.get(server).commanders()) {
            PromotionBoard.soldiersOf(server, owner).forEach(ArmyRoster::remember);
        }
    }

    /** One of the player's loaded soldiers, in any dimension, or null. */
    @Nullable
    public static RecruitEntity find(ServerPlayer commander, UUID id) {
        RecruitEntity soldier = BattleTracker.find(commander.server, id);
        return soldier != null && soldier.isAlive() && soldier.isHired() && soldier.isOwnedBy(commander) ? soldier : null;
    }

    private static SoldierInfo look(RecruitEntity soldier, @Nullable Player commander) {
        ArmyData army = ArmyData.get(soldier.getServer());
        ServiceRecord record = soldier.getServiceRecord();
        long now = ServiceRecord.clock(soldier.level());
        Rank next = PromotionBoard.targetOf(soldier, army, now, 1.0F);
        boolean ready = next != null && PromotionRequirements.needsApproval(next)
                && PromotionBoard.check(soldier, army, now, 1.0F) == PromotionBoard.Hold.NONE;
        ChainOfCommand.Node node = ChainOfCommand.nodeOf(soldier);
        RecruitEntity leader = ChainOfCommand.leaderOf(soldier);
        boolean sameWorld = commander != null && commander.level() == soldier.level();
        SoldierInfo.State state = soldier.isDown() ? SoldierInfo.State.WOUNDED : soldier.isInFight() ? SoldierInfo.State.FIGHTING
                : soldier.isSleeping() ? SoldierInfo.State.RESTING : SoldierInfo.State.READY;

        int bandages = 0;
        int freeSlots = 0;
        for (int i = 0; i < soldier.getBackpack().getContainerSize(); i++) {
            ItemStack stack = soldier.getBackpack().getItem(i);
            if (stack.isEmpty()) freeSlots++;
            else if (stack.getItem() instanceof BandageItem) bandages += stack.getCount();
        }
        List<SoldierInfo.Gear> gear = new ArrayList<>();
        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack stack = soldier.getItemBySlot(slot);
            gear.add(new SoldierInfo.Gear(stack.getItem(), (int) Math.ceil(100.0D * WeaponCare.durabilityLeft(stack))));
        }

        return new SoldierInfo(soldier.getUUID(), sameWorld ? soldier.getId() : -1, soldier.getRank(), soldier.getBaseName(),
                soldier.getRecruitClassId() == null ? "" : soldier.getRecruitClassId().toString(), soldier.getUnitType().id(), state,
                SoldierNeed.of(soldier, ready),
                new SoldierInfo.Vitals(soldier.getExperienceLevel(), soldier.getExperienceProgress(), soldier.getHealth(), soldier.getMaxHealth(),
                        soldier.getFoodData().getFoodLevel(), value(soldier, Attributes.ARMOR), value(soldier, Attributes.ATTACK_DAMAGE),
                        value(soldier, Attributes.ATTACK_SPEED), value(soldier, Attributes.KNOCKBACK_RESISTANCE)),
                new SoldierInfo.Supplies(SupplyShare.meals(soldier), SupplyShare.arrows(soldier), bandages, freeSlots),
                new SoldierInfo.Career(record.merit(), next, record.daysInService(now), record.battles(),
                        Math.round(record.total(Achievement.KILL))),
                new SoldierInfo.Service(soldier.getMode(), soldier.getStance(), soldier.getCustomGroup(),
                        leader == null ? "" : UnitPicks.title(leader), node == null ? 0 : Math.max(0, node.size() - 1)),
                new SoldierInfo.Place(soldier.level().dimension().location().toString(), soldier.blockPosition(),
                        sameWorld ? (int) soldier.distanceTo(commander) : -1, soldier.getServer().overworld().getGameTime()),
                soldier.getStats().pack(), soldier.getTraining().packed(), gear);
    }

    private static float value(RecruitEntity soldier, Attribute attribute) {
        return (float) soldier.getAttributeValue(attribute);
    }

    /** Everything the list shows about the soldier picked in it. */
    public static SoldierDetails details(RecruitEntity soldier) {
        ArmyData army = ArmyData.get(soldier.getServer());
        UUID owner = soldier.getOwnerUUID();
        long now = ServiceRecord.clock(soldier.level());
        List<ItemStack> equipment = new ArrayList<>();
        for (EquipmentSlot slot : GEAR_SLOTS) equipment.add(soldier.getItemBySlot(slot).copy());
        equipment.add(soldier.getQuiver().copy());
        List<ItemStack> backpack = new ArrayList<>();
        for (int i = 0; i < soldier.getBackpack().getContainerSize(); i++) backpack.add(soldier.getBackpack().getItem(i).copy());
        int[] achievements = new int[Achievement.values().length];
        for (Achievement achievement : Achievement.values()) {
            achievements[achievement.ordinal()] = Math.max(0, Math.round(soldier.getServiceRecord().total(achievement)));
        }
        Rank next = PromotionBoard.targetOf(soldier, army, now, 1.0F);
        int armySize = owner == null ? 0 : army.armySize(owner);
        int freeSlots = next == null || !next.isLimited() ? -1 : owner == null ? 0 : Math.max(0, next.slots(armySize) - army.count(owner, next));
        return new SoldierDetails(soldier.getUUID(), equipment, backpack, Math.max(0, Math.round(soldier.getServiceRecord().form())),
                achievements, next, next != null && PromotionRequirements.needsApproval(next),
                next == null ? List.of() : PromotionRequirements.of(soldier, next, now, 1.0F), freeSlots, armySize);
    }
}
