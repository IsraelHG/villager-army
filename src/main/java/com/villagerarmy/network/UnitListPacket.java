package com.villagerarmy.network;

import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server to client: the soldiers a leader could have in its unit, for the unit screen. {@code picked}
 * counts everyone picked for it, including {@code away} soldiers who aren't loaded and so aren't listed.
 */
public record UnitListPacket(int leaderId, int picked, int away, List<Entry> entries) {
    private static final int MAX_ENTRIES = 1024;
    private static final int NAME_LENGTH = 128;

    /**
     * One soldier. {@code under} is how many soldiers it brings along, {@code distance} how far it is
     * from the player in blocks (-1 in another dimension) and {@code leader} who it answers to, empty
     * if that's no one or someone far away. {@code days} is how long it has served under the leader whose
     * list this is.
     */
    public record Entry(UUID id, Rank rank, String name, int level, int unitType, int under, int distance,
                        UnitPicks.Standing standing, String leader, int days) {}

    /** The list for one of the player's leaders. */
    public static UnitListPacket of(ServerPlayer player, RecruitEntity leader) {
        List<Entry> entries = new ArrayList<>();
        int loaded = 0;
        for (UnitPicks.Candidate candidate : UnitPicks.candidates(player.server, player.getUUID(), leader)) {
            if (candidate.standing() == UnitPicks.Standing.PICKED) loaded++;
            if (entries.size() >= MAX_ENTRIES) continue;
            RecruitEntity soldier = candidate.soldier();
            ChainOfCommand.Node node = ChainOfCommand.nodeOf(soldier);
            entries.add(new Entry(soldier.getUUID(), soldier.getRank(), soldier.getBaseName(), soldier.getExperienceLevel(),
                    soldier.getUnitType().id(), node == null ? 0 : node.size() - 1,
                    soldier.level() == player.level() ? (int) soldier.distanceTo(player) : -1, candidate.standing(),
                    candidate.leader() == null ? "" : UnitPicks.title(candidate.leader()),
                    soldier.getLeaderBonds().days(leader.getUUID())));
        }
        int picked = ArmyData.get(player.server).picksOf(player.getUUID(), leader.getUUID()).size();
        return new UnitListPacket(leader.getId(), picked, Math.max(0, picked - loaded), entries);
    }

    /** The soldier's unit type. */
    public static UnitType typeOf(Entry entry) {
        UnitType type = UnitType.byId(entry.unitType);
        return type == null ? UnitType.INFANTRY : type;
    }

    /** Writes the packet. */
    public static void encode(UnitListPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.leaderId);
        buf.writeVarInt(packet.picked);
        buf.writeVarInt(packet.away);
        buf.writeVarInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buf.writeUUID(entry.id);
            buf.writeEnum(entry.rank);
            buf.writeUtf(clip(entry.name), NAME_LENGTH);
            buf.writeVarInt(entry.level);
            buf.writeVarInt(entry.unitType);
            buf.writeVarInt(entry.under);
            buf.writeVarInt(entry.distance + 1);
            buf.writeEnum(entry.standing);
            buf.writeUtf(clip(entry.leader), NAME_LENGTH);
            buf.writeVarInt(entry.days);
        }
    }

    /** Reads a packet written by {@link #encode}. */
    public static UnitListPacket decode(FriendlyByteBuf buf) {
        int leaderId = buf.readVarInt();
        int picked = buf.readVarInt();
        int away = buf.readVarInt();
        int size = Math.min(buf.readVarInt(), MAX_ENTRIES);
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(buf.readUUID(), buf.readEnum(Rank.class), buf.readUtf(NAME_LENGTH), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1, buf.readEnum(UnitPicks.Standing.class),
                    buf.readUtf(NAME_LENGTH), buf.readVarInt()));
        }
        return new UnitListPacket(leaderId, picked, away, entries);
    }

    /** A name tag can be long; the screen has no room for that anyway. */
    private static String clip(String text) {
        return text.length() > NAME_LENGTH ? text.substring(0, NAME_LENGTH) : text;
    }

    /** Client side: fills the unit screen, if it's still open. */
    public static void handle(UnitListPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.screen.UnitScreen.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
