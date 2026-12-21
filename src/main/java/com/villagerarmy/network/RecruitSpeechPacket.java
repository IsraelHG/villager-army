package com.villagerarmy.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to client: a recruit said something; show it in a bubble over its head. */
public record RecruitSpeechPacket(int entityId, Component line) {
    /** Writes the packet. */
    public static void encode(RecruitSpeechPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
        buf.writeComponent(packet.line);
    }

    /** Reads a packet written by {@link #encode}. */
    public static RecruitSpeechPacket decode(FriendlyByteBuf buf) {
        return new RecruitSpeechPacket(buf.readVarInt(), buf.readComponent());
    }

    /** Client side: shows the line in a speech bubble. */
    public static void handle(RecruitSpeechPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.SpeechBubbles.show(packet.entityId, packet.line)));
        ctx.setPacketHandled(true);
    }
}
