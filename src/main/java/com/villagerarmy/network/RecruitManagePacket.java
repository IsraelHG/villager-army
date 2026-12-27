package com.villagerarmy.network;

import com.villagerarmy.army.PromotionBoard;
import com.villagerarmy.army.TrainingService;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client to server: a button on a recruit's own screens that isn't an order: dismiss, promote,
 * demote, choose its group, or change its training.
 */
public record RecruitManagePacket(int recruitId, Action action, int value) {
    private static final double SCREEN_RANGE_SQR = 8.0D * 8.0D;

    /** What the button does; {@code value} is the group, specialty or skill id where one is needed (-1 for none). */
    public enum Action { DISMISS, PROMOTE, DEMOTE, SET_GROUP, SET_SPECIALTY, SET_SECOND_SPECIALTY, LEARN_SKILL, FORGET_SKILL }

    /** Writes the packet. */
    public static void encode(RecruitManagePacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.recruitId);
        buf.writeEnum(packet.action);
        buf.writeVarInt(packet.value);
    }

    /** Reads a packet written by {@link #encode}. */
    public static RecruitManagePacket decode(FriendlyByteBuf buf) {
        return new RecruitManagePacket(buf.readVarInt(), buf.readEnum(Action.class), buf.readVarInt());
    }

    /** Server side: applies a change made on the recruit screen, if the player owns the recruit. */
    public static void handle(RecruitManagePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            if (!(player.level().getEntity(packet.recruitId) instanceof RecruitEntity recruit)) return;
            if (!recruit.isOwnedBy(player)) return;
            // The army list can train and promote soldiers across the field. Dismissing one takes a visit.
            if (packet.action == Action.DISMISS && player.distanceToSqr(recruit) > SCREEN_RANGE_SQR) return;
            switch (packet.action) {
                case DISMISS -> {
                    player.closeContainer();
                    recruit.dismiss();
                }
                case PROMOTE -> PromotionBoard.commanderPromote(player, recruit);
                case DEMOTE -> PromotionBoard.commanderDemote(player, recruit);
                case SET_GROUP -> player.displayClientMessage(com.villagerarmy.order.GroupService.assign(player, recruit, packet.value), true);
                case SET_SPECIALTY -> {
                    Specialty specialty = Specialty.byId(packet.value);
                    if (specialty != null) player.displayClientMessage(TrainingService.setPrimary(player, recruit, specialty), true);
                }
                case SET_SECOND_SPECIALTY -> player.displayClientMessage(
                        TrainingService.setSecond(player, recruit, Specialty.byId(packet.value)), true);
                case LEARN_SKILL -> {
                    Skill skill = Skill.byId(packet.value);
                    if (skill != null) player.displayClientMessage(TrainingService.learn(player, recruit, skill), true);
                }
                case FORGET_SKILL -> {
                    Skill skill = Skill.byId(packet.value);
                    if (skill != null) player.displayClientMessage(TrainingService.forget(player, recruit, skill), true);
                }
            }
        });
        ctx.setPacketHandled(true);
    }
}
