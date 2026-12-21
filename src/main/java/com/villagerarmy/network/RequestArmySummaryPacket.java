package com.villagerarmy.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Client to server: the command wheel opened and wants fresh unit counts. */
public record RequestArmySummaryPacket() {
    /** Writes the packet. */
    public static void encode(RequestArmySummaryPacket packet, FriendlyByteBuf buf) {
    }

    /** Reads a packet written by {@link #encode}. */
    public static RequestArmySummaryPacket decode(FriendlyByteBuf buf) {
        return new RequestArmySummaryPacket();
    }

    /** Server side: answers with an {@link ArmySummaryPacket}. */
    public static void handle(RequestArmySummaryPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), ArmySummaryPacket.of(player));
            }
        });
        ctx.setPacketHandled(true);
    }
}
