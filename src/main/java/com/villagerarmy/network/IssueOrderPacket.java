package com.villagerarmy.network;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/**
 * Client to server: give an order. {@code recruitId} targets one recruit (from its screen);
 * {@link #ALL_IN_RANGE} gives it to every recruit in range of one unit type, or all of them
 * ({@link UnitType#ALL}), from the command wheel.
 * With {@link com.villagerarmy.order.Selector#LEADER_UNIT}, {@code recruitId} is the soldier whose unit gets the order.
 */
public record IssueOrderPacket(OrderType order, int unit, int recruitId) {
    public static final int ALL_IN_RANGE = -1;
    private static final double SCREEN_RANGE_SQR = 8.0D * 8.0D;

    /** Writes the packet. */
    public static void encode(IssueOrderPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.order);
        buf.writeVarInt(packet.unit);
        buf.writeVarInt(packet.recruitId);
    }

    /** Reads a packet written by {@link #encode}. */
    public static IssueOrderPacket decode(FriendlyByteBuf buf) {
        return new IssueOrderPacket(buf.readEnum(OrderType.class), buf.readVarInt(), buf.readVarInt());
    }

    /** Server side: gives the order to the selected soldiers. */
    public static void handle(IssueOrderPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            int unit = com.villagerarmy.order.Selector.isValid(packet.unit) ? packet.unit : com.villagerarmy.order.Selector.ALL;
            Component result;
            if (unit == com.villagerarmy.order.Selector.LEADER_UNIT) {
                // A leader's unit: recruitId is the leader.
                if (!(player.level().getEntity(packet.recruitId) instanceof RecruitEntity leader)) return;
                result = OrderService.executeForUnit(player, packet.order, leader);
            } else if (packet.recruitId == ALL_IN_RANGE) {
                result = OrderService.execute(player, packet.order, unit);
            } else {
                if (!(player.level().getEntity(packet.recruitId) instanceof RecruitEntity recruit)
                        || !recruit.isOwnedBy(player) || player.distanceToSqr(recruit) > SCREEN_RANGE_SQR) {
                    return;
                }
                result = OrderService.execute(player, packet.order, List.of(recruit));
            }
            player.displayClientMessage(result, true);
        });
        ctx.setPacketHandled(true);
    }
}
