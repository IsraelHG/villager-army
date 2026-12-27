package com.villagerarmy.network;

import com.villagerarmy.army.SoldierBuffs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server to client: everything that makes a soldier stronger right now, for its buff screen. */
public record BuffsPacket(int soldierId, SoldierBuffs.Report report) {
    /** Writes the packet. */
    public static void encode(BuffsPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.soldierId);
        buf.writeCollection(packet.report.totals(), FriendlyByteBuf::writeComponent);
        buf.writeCollection(packet.report.entries(), (out, entry) -> {
            out.writeEnum(entry.section());
            out.writeComponent(entry.source());
            out.writeComponent(entry.effect());
            out.writeComponent(entry.note());
            out.writeBoolean(entry.active());
        });
    }

    /** Reads a packet written by {@link #encode}. */
    public static BuffsPacket decode(FriendlyByteBuf buf) {
        return new BuffsPacket(buf.readVarInt(), new SoldierBuffs.Report(buf.readList(FriendlyByteBuf::readComponent),
                buf.readList(in -> new SoldierBuffs.Entry(in.readEnum(SoldierBuffs.Section.class), in.readComponent(),
                        in.readComponent(), in.readComponent(), in.readBoolean()))));
    }

    /** Client side: fills the buff screen, if it's still open. */
    public static void handle(BuffsPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.screen.BuffScreen.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
