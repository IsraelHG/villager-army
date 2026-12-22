package com.villagerarmy.network;

import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.patrol.RouteRecorder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * A change made on the route screen of the Patrol Orders in the player's hand. The server checks
 * the orders are still there and applies it to them.
 */
public record PatrolOrdersPacket(InteractionHand hand, Action action, int value, String text) {
    /** What to change. */
    public enum Action { RENAME, NEXT_MODE, NEXT_SHIFT, STOP_SECONDS, UNDO, CLEAR }

    public static void encode(PatrolOrdersPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.hand);
        buf.writeEnum(packet.action);
        buf.writeVarInt(packet.value);
        buf.writeUtf(packet.text, PatrolRoute.MAX_NAME * 4);
    }

    public static PatrolOrdersPacket decode(FriendlyByteBuf buf) {
        return new PatrolOrdersPacket(buf.readEnum(InteractionHand.class), buf.readEnum(Action.class), buf.readVarInt(),
                buf.readUtf(PatrolRoute.MAX_NAME * 4));
    }

    public static void handle(PatrolOrdersPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            ItemStack stack = player.getItemInHand(packet.hand);
            if (!(stack.getItem() instanceof PatrolOrdersItem)) return;
            apply(stack, packet.action, packet.value, packet.text, RouteRecorder.isRecording(player));
        });
        ctx.setPacketHandled(true);
    }

    /** Applies one change to the route on {@code stack}. Points stay as they are while recording. */
    public static void apply(ItemStack stack, Action action, int value, String text, boolean recording) {
        PatrolRoute route = PatrolOrdersItem.getRoute(stack);
        switch (action) {
            case RENAME -> route.setName(text);
            case NEXT_MODE -> route.setMode(route.mode().next());
            case NEXT_SHIFT -> route.setShift(route.shift().next());
            case STOP_SECONDS -> route.setStopSeconds(value);
            case UNDO -> {
                if (!recording) route.removeLast();
            }
            case CLEAR -> {
                if (!recording) route.clear();
            }
        }
        PatrolOrdersItem.setRoute(stack, route);
    }
}
