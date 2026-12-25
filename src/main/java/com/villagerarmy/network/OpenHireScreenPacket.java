package com.villagerarmy.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server to client: open the hire screen for a recruit. Carries what the client can't work out
 * itself: the price for this player, stats that include all equipment bonuses, and what each rank adds
 * to a soldier of this class.
 */
public record OpenHireScreenPacket(int recruitId, int price, int owned, int max, float attack, float armor, Component perRank) {

    /** Writes the packet. */
    public static void encode(OpenHireScreenPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.recruitId);
        buf.writeVarInt(packet.price);
        buf.writeVarInt(packet.owned);
        buf.writeVarInt(packet.max);
        buf.writeFloat(packet.attack);
        buf.writeFloat(packet.armor);
        buf.writeComponent(packet.perRank);
    }

    /** Reads a packet written by {@link #encode}. */
    public static OpenHireScreenPacket decode(FriendlyByteBuf buf) {
        return new OpenHireScreenPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readFloat(), buf.readFloat(), buf.readComponent());
    }

    /** Client side: opens the hire screen. */
    public static void handle(OpenHireScreenPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.ClientPackets.openHireScreen(packet)));
        ctx.setPacketHandled(true);
    }
}
