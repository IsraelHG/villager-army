package com.villagerarmy.network;

import com.villagerarmy.order.GroupService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Client to server: make, rename or delete one of the commander's groups. {@code from} is the
 * selector whose soldiers join a new group (-1 for nobody).
 */
public record GroupManagePacket(Action action, int groupId, String name, int from) {
    public enum Action { CREATE, RENAME, DELETE }

    /** Writes the packet. */
    public static void encode(GroupManagePacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.action);
        buf.writeVarInt(packet.groupId);
        buf.writeUtf(packet.name, 64);
        buf.writeVarInt(packet.from);
    }

    /** Reads a packet written by {@link #encode}. */
    public static GroupManagePacket decode(FriendlyByteBuf buf) {
        return new GroupManagePacket(buf.readEnum(Action.class), buf.readVarInt(), buf.readUtf(64), buf.readVarInt());
    }

    /** Server side: creates, renames or deletes the group and tells the player how it went. */
    public static void handle(GroupManagePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            Component result = switch (packet.action) {
                case CREATE -> GroupService.create(player, packet.name, packet.from);
                case RENAME -> GroupService.rename(player, packet.groupId, packet.name);
                case DELETE -> GroupService.delete(player, packet.groupId);
            };
            player.displayClientMessage(result, true);
            // Send the wheel the new list.
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), ArmySummaryPacket.of(player));
        });
        ctx.setPacketHandled(true);
    }
}
