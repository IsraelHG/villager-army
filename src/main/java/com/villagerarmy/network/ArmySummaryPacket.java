package com.villagerarmy.network;

import com.villagerarmy.army.ArmyData;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.Selector;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Server to client: for the command wheel, how many of the player's recruits in command range each
 * built-in {@link Selector} picks out (indexed by selector), and the player's own groups with how
 * many of each are in range.
 */
public record ArmySummaryPacket(int[] counts, List<Group> groups) {
    /** One of the commander's own groups. */
    public record Group(int id, String name, int count) {}

    /** Counts the player's soldiers nearby by selector and lists their groups. */
    public static ArmySummaryPacket of(ServerPlayer player) {
        int[] counts = new int[Selector.BUILT_IN];
        List<RecruitEntity> inRange = OrderService.recruitsInRange(player, Selector.ALL);
        for (RecruitEntity recruit : inRange) {
            for (int s = 0; s < Selector.BUILT_IN; s++) {
                if (Selector.matches(recruit, s)) counts[s]++;
            }
        }
        List<Group> groups = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : ArmyData.get(player.server).groups(player.getUUID()).entrySet()) {
            int id = entry.getKey();
            int count = (int) inRange.stream().filter(r -> r.getCustomGroup() == id).count();
            groups.add(new Group(id, entry.getValue(), count));
        }
        return new ArmySummaryPacket(counts, groups);
    }

    /** Writes the packet. */
    public static void encode(ArmySummaryPacket packet, FriendlyByteBuf buf) {
        for (int i = 0; i < Selector.BUILT_IN; i++) buf.writeVarInt(packet.counts[i]);
        buf.writeVarInt(packet.groups.size());
        for (Group group : packet.groups) {
            buf.writeVarInt(group.id);
            buf.writeUtf(group.name, 64);
            buf.writeVarInt(group.count);
        }
    }

    /** Reads a packet written by {@link #encode}. */
    public static ArmySummaryPacket decode(FriendlyByteBuf buf) {
        int[] counts = new int[Selector.BUILT_IN];
        for (int i = 0; i < Selector.BUILT_IN; i++) counts[i] = buf.readVarInt();
        int size = Math.min(buf.readVarInt(), ArmyData.MAX_GROUPS);
        List<Group> groups = new ArrayList<>(size);
        for (int i = 0; i < size; i++) groups.add(new Group(buf.readVarInt(), buf.readUtf(64), buf.readVarInt()));
        return new ArmySummaryPacket(counts, groups);
    }

    /** Client side: stores the summary for the command wheel. */
    public static void handle(ArmySummaryPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.villagerarmy.client.ClientArmyCache.update(packet.counts, packet.groups)));
        ctx.setPacketHandled(true);
    }
}
