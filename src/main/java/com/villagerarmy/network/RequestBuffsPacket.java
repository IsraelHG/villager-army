package com.villagerarmy.network;

import com.villagerarmy.army.SoldierBuffs;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Client to server: a soldier's buff screen is open and wants the list. Answered with a {@link BuffsPacket}. */
public record RequestBuffsPacket(int soldierId) {
    /** Writes the packet. */
    public static void encode(RequestBuffsPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.soldierId);
    }

    /** Reads a packet written by {@link #encode}. */
    public static RequestBuffsPacket decode(FriendlyByteBuf buf) {
        return new RequestBuffsPacket(buf.readVarInt());
    }

    /** Server side: sends the list if the player owns the soldier. */
    public static void handle(RequestBuffsPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!(player.level().getEntity(packet.soldierId) instanceof RecruitEntity soldier)) return;
            if (!soldier.isOwnedBy(player)) return;
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new BuffsPacket(soldier.getId(), SoldierBuffs.of(soldier)));
        });
        ctx.setPacketHandled(true);
    }
}
