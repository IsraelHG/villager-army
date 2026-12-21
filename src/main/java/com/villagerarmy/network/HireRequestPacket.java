package com.villagerarmy.network;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.hiring.HiringService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client to server: the Hire button was pressed. The server checks price, distance and limits again. */
public record HireRequestPacket(int recruitId) {

    /** Writes the packet. */
    public static void encode(HireRequestPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.recruitId);
    }

    /** Reads a packet written by {@link #encode}. */
    public static HireRequestPacket decode(FriendlyByteBuf buf) {
        return new HireRequestPacket(buf.readVarInt());
    }

    /** Server side: hires the recruit if it is close enough and the player can pay. */
    public static void handle(HireRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null && player.level().getEntity(packet.recruitId) instanceof RecruitEntity recruit) {
                HiringService.tryHire(player, recruit);
            }
        });
        ctx.setPacketHandled(true);
    }
}
