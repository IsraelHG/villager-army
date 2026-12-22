package com.villagerarmy.client;

import com.villagerarmy.client.screen.HireScreen;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.OpenHireScreenPacket;
import net.minecraft.client.Minecraft;

/** Client-only packet handling, kept apart so dedicated servers never load screen classes. */
public final class ClientPackets {
    private ClientPackets() {}

    /** Opens the route screen of the Patrol Orders in {@code hand}. */
    public static void openPatrolOrders(net.minecraft.world.InteractionHand hand) {
        Minecraft.getInstance().setScreen(new com.villagerarmy.client.screen.PatrolOrdersScreen(hand));
    }

    /** Opens the hire screen for the recruit the packet names, if it is still loaded. */
    public static void openHireScreen(OpenHireScreenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(packet.recruitId()) instanceof RecruitEntity recruit) {
            mc.setScreen(new HireScreen(recruit, packet));
        }
    }
}
