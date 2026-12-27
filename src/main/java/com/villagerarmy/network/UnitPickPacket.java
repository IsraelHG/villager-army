package com.villagerarmy.network;

import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.Util;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Client to server: the unit screen of a leader wants its list, or picks or releases soldiers. The
 * server always answers with a fresh {@link UnitListPacket}. {@code soldier} only matters for
 * {@link Action#PICK} and {@link Action#RELEASE}.
 */
public record UnitPickPacket(int leaderId, Action action, UUID soldier) {

    /** What the player did. */
    public enum Action { LIST, PICK, RELEASE, KEEP_CURRENT, RELEASE_ALL }

    /** A request about the whole unit. */
    public static UnitPickPacket of(int leaderId, Action action) {
        return new UnitPickPacket(leaderId, action, Util.NIL_UUID);
    }

    /** Writes the packet. */
    public static void encode(UnitPickPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.leaderId);
        buf.writeEnum(packet.action);
        buf.writeUUID(packet.soldier);
    }

    /** Reads a packet written by {@link #encode}. */
    public static UnitPickPacket decode(FriendlyByteBuf buf) {
        return new UnitPickPacket(buf.readVarInt(), buf.readEnum(Action.class), buf.readUUID());
    }

    /** Server side: makes the change if the player owns the leader, and sends the list. */
    public static void handle(UnitPickPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!(player.level().getEntity(packet.leaderId) instanceof RecruitEntity leader)) return;
            if (!leader.isOwnedBy(player) || !leader.isHired()) return;
            UUID owner = player.getUUID();
            Component result = switch (packet.action) {
                case LIST -> null;
                case PICK -> UnitPicks.pick(player.server, owner, leader, packet.soldier);
                case RELEASE -> UnitPicks.release(player.server, owner, leader, packet.soldier);
                case KEEP_CURRENT -> UnitPicks.keepCurrent(player.server, owner, leader);
                case RELEASE_ALL -> UnitPicks.releaseAll(player.server, owner, leader);
            };
            if (result != null) player.displayClientMessage(result, true);
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), UnitListPacket.of(player, leader));
        });
        ctx.setPacketHandled(true);
    }
}
