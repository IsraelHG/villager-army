package com.villagerarmy.network;

import com.villagerarmy.army.ArmyRoster;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/** Client to server: the army list wants fresh numbers, or one of its buttons was pressed. */
public record ArmyListActionPacket(Action action, @Nullable UUID soldier) {
    /** How near a soldier has to be to go through its things. */
    public static final double REACH = 8.0D;
    private static final int GLOW_TICKS = 300;

    /**
     * {@code LIST} asks for an {@link ArmyListPacket} with this soldier picked, {@code OPEN} opens the soldier's own
     * screen, and {@code FIND} makes it glow for a while.
     */
    public enum Action { LIST, OPEN, FIND }

    /** Writes the packet. */
    public static void encode(ArmyListActionPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.action);
        buf.writeNullable(packet.soldier, FriendlyByteBuf::writeUUID);
    }

    /** Reads a packet written by {@link #encode}. */
    public static ArmyListActionPacket decode(FriendlyByteBuf buf) {
        return new ArmyListActionPacket(buf.readEnum(Action.class), buf.readNullable(FriendlyByteBuf::readUUID));
    }

    /** Server side: does it, for the player's own soldiers only. */
    public static void handle(ArmyListActionPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (packet.action == Action.LIST) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), ArmyListPacket.of(player, packet.soldier));
                return;
            }
            RecruitEntity soldier = packet.soldier == null ? null : ArmyRoster.find(player, packet.soldier);
            if (soldier == null || soldier.level() != player.level()) return;
            switch (packet.action) {
                case OPEN -> {
                    if (!soldier.isDown() && player.distanceToSqr(soldier) <= REACH * REACH) soldier.openInventory(player);
                }
                case FIND -> {
                    soldier.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false));
                    player.displayClientMessage(whereabouts(player, soldier), true);
                }
                default -> { }
            }
        });
        ctx.setPacketHandled(true);
    }

    /** "SGT Harold is 43 blocks north". */
    private static Component whereabouts(ServerPlayer player, RecruitEntity soldier) {
        Direction direction = Direction.getNearest(soldier.getX() - player.getX(), 0.0D, soldier.getZ() - player.getZ());
        return Component.translatable("message.villagerarmy.army.found", UnitPicks.title(soldier), (int) soldier.distanceTo(player),
                Component.translatable("message.villagerarmy.army.direction." + direction.getName()));
    }
}
