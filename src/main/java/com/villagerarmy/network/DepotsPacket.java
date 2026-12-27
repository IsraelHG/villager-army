package com.villagerarmy.network;

import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.DepotView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Server to client: all of the player's upkeep chests and armories in this dimension, for their labels. */
public record DepotsPacket(List<DepotView> depots) {

    /** Writes the packet. */
    public static void encode(DepotsPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.depots, (b, depot) -> {
            b.writeBlockPos(depot.pos());
            b.writeEnum(depot.type());
            b.writeBoolean(depot.main());
            b.writeBoolean(depot.reserved());
            b.writeVarInt(depot.soldiers());
            b.writeVarInt(depot.food());
            b.writeVarInt(depot.arrows());
        });
    }

    /** Reads a packet written by {@link #encode}. */
    public static DepotsPacket decode(FriendlyByteBuf buf) {
        return new DepotsPacket(buf.readList(b -> new DepotView(b.readBlockPos(), b.readEnum(DepotType.class), b.readBoolean(),
                b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt())));
    }

    /** Client side: updates the labels. */
    public static void handle(DepotsPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.DepotLabels.set(packet.depots())));
        ctx.setPacketHandled(true);
    }
}
