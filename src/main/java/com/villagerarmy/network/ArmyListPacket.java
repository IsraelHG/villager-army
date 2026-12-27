package com.villagerarmy.network;

import com.villagerarmy.army.ArmyRoster;
import com.villagerarmy.army.SoldierDetails;
import com.villagerarmy.army.SoldierInfo;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Server to client: the player's whole army, and more about the soldier picked in the list (null for none, or one that's away). */
public record ArmyListPacket(List<SoldierInfo> soldiers, @Nullable SoldierDetails details) {
    private static final int MAX_SOLDIERS = 1024;

    /** The list for a player who has picked this soldier, or no one. */
    public static ArmyListPacket of(ServerPlayer player, @Nullable UUID picked) {
        List<SoldierInfo> soldiers = ArmyRoster.of(player.server, player);
        RecruitEntity soldier = picked == null ? null : ArmyRoster.find(player, picked);
        return new ArmyListPacket(soldiers.size() > MAX_SOLDIERS ? soldiers.subList(0, MAX_SOLDIERS) : soldiers,
                soldier == null ? null : ArmyRoster.details(soldier));
    }

    /** Writes the packet. */
    public static void encode(ArmyListPacket packet, FriendlyByteBuf buf) {
        buf.writeCollection(packet.soldiers, (out, soldier) -> soldier.write(out));
        buf.writeNullable(packet.details, (out, details) -> details.write(out));
    }

    /** Reads a packet written by {@link #encode}. */
    public static ArmyListPacket decode(FriendlyByteBuf buf) {
        return new ArmyListPacket(buf.readList(SoldierInfo::read), buf.readNullable(SoldierDetails::read));
    }

    /** Client side: fills the army list, if it's still open. */
    public static void handle(ArmyListPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.screen.ArmyListScreen.receive(packet)));
        ctx.setPacketHandled(true);
    }
}
